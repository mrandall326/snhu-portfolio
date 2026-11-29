/*
 * File:        ScalableDatabaseMigrationTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Checks on a device or emulator that upgrading the database from version 1 to
 *              version 2 keeps every account, weigh-in, and goal.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.List;

/**
 * Builds a database exactly as version 1 of the app left it, with an account, two weigh-ins, and
 * a goal, then opens it with the current ScalableDatabase so the version 2 upgrade runs, and
 * checks that nothing was lost and the new login throttling columns start clear.
 *
 * The test uses its own database file, migration_test.db, so it never touches the real
 * scalable.db on the test phone.
 *
 * @author Matthew Randall
 * @version 1.0
 */
@RunWith(AndroidJUnit4.class)
public class ScalableDatabaseMigrationTest {

    private static final String TEST_DB = "migration_test.db";

    private Context context;
    private ScalableDatabase database;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(TEST_DB);
    }

    @After
    public void tearDown() {
        if (database != null) {
            database.close();
        }
        context.deleteDatabase(TEST_DB);
    }

    /**
     * Writes a version 1 database with the same tables the CS 360 version of the app created.
     *
     * @param passwordHash the stored hash for the test account
     */
    private void createVersionOneDatabase(String passwordHash) {
        try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(
                context.getDatabasePath(TEST_DB), null)) {
            db.execSQL("CREATE TABLE users (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "username TEXT NOT NULL UNIQUE COLLATE NOCASE, "
                    + "password_hash TEXT NOT NULL, "
                    + "sms_enabled INTEGER NOT NULL DEFAULT 0, "
                    + "sms_phone TEXT NOT NULL DEFAULT '')");
            db.execSQL("CREATE TABLE daily_weight (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "user_id INTEGER NOT NULL REFERENCES users(_id) ON DELETE CASCADE, "
                    + "entry_date INTEGER NOT NULL, weight REAL NOT NULL, "
                    + "UNIQUE (user_id, entry_date))");
            db.execSQL("CREATE TABLE goal_weight (user_id INTEGER PRIMARY KEY "
                    + "REFERENCES users(_id) ON DELETE CASCADE, goal_weight REAL NOT NULL, "
                    + "start_weight REAL NOT NULL DEFAULT 0, "
                    + "working_down INTEGER NOT NULL DEFAULT 1)");

            db.execSQL("INSERT INTO users (_id, username, password_hash, sms_enabled, sms_phone) "
                    + "VALUES (1, 'matt', ?, 1, '5551234567')", new Object[]{passwordHash});
            db.execSQL("INSERT INTO daily_weight (user_id, entry_date, weight) VALUES (1, ?, 203.0)",
                    new Object[]{LocalDate.of(2026, 10, 1).toEpochDay()});
            db.execSQL("INSERT INTO daily_weight (user_id, entry_date, weight) VALUES (1, ?, 201.4)",
                    new Object[]{LocalDate.of(2026, 10, 2).toEpochDay()});
            db.execSQL("INSERT INTO goal_weight (user_id, goal_weight, start_weight, working_down) "
                    + "VALUES (1, 185.0, 203.0, 1)");
            db.setVersion(1);
        }
    }

    @Test
    public void upgradeKeepsAccountsWeighInsAndGoals() {
        String hash = PasswordHasher.hash("correct horse".toCharArray());
        createVersionOneDatabase(hash);

        // Opening it with the current helper runs onUpgrade from version 1 to version 2.
        database = new ScalableDatabase(context, TEST_DB);
        assertEquals(2, database.getReadableDatabase().getVersion());

        UserDao userDao = new UserDao(database);
        UserDao.LoginRecord record = userDao.findLoginRecord("matt");
        assertNotNull("The account should survive the upgrade", record);
        assertEquals(1L, record.getUserId());
        assertEquals(hash, record.getPasswordHash());
        assertTrue(userDao.isSmsEnabled(1L));
        assertEquals("5551234567", userDao.getSmsPhone(1L));

        List<WeightEntry> entries = new WeightDao(database).getEntries(1L);
        assertEquals(2, entries.size());
        assertEquals(201.4f, entries.get(0).getWeight(), 0.001f);

        GoalWeight goal = new GoalDao(database).getGoal(1L);
        assertNotNull("The goal should survive the upgrade", goal);
        assertEquals(185f, goal.getGoal(), 0.001f);
    }

    @Test
    public void upgradedAccountsStartWithACleanThrottlingState() {
        createVersionOneDatabase(PasswordHasher.hash("correct horse".toCharArray()));
        database = new ScalableDatabase(context, TEST_DB);

        LoginThrottle.State state = new UserDao(database).findLoginRecord("matt").getThrottleState();
        assertEquals(0, state.getFailedAttempts());
        assertEquals(0, state.getLockoutCount());
        assertEquals(0L, state.getLockedUntilMillis());
    }

    @Test
    public void throttlingStateCanBeSavedAfterTheUpgrade() {
        createVersionOneDatabase(PasswordHasher.hash("correct horse".toCharArray()));
        database = new ScalableDatabase(context, TEST_DB);
        UserDao userDao = new UserDao(database);

        userDao.saveLoginState(1L, new LoginThrottle.State(3, 1, 1_800_000_000_000L));
        LoginThrottle.State state = userDao.findLoginRecord("matt").getThrottleState();
        assertEquals(3, state.getFailedAttempts());
        assertEquals(1, state.getLockoutCount());
        assertEquals(1_800_000_000_000L, state.getLockedUntilMillis());
    }

    @Test
    public void freshInstallGetsTheVersionTwoColumns() {
        database = new ScalableDatabase(context, TEST_DB);
        UserDao userDao = new UserDao(database);
        long id = userDao.createAccount("newuser", "correct horse".toCharArray());

        LoginThrottle.State state = userDao.findLoginRecord("newuser").getThrottleState();
        assertTrue(id != UserDao.NO_USER);
        assertEquals(0, state.getFailedAttempts());
    }
}
