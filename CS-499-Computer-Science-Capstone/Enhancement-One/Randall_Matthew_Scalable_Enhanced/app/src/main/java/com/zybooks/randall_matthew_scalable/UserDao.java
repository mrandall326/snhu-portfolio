/*
 * File:        UserDao.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 360 Mobile Architecture and Programming
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     October 14, 2026
 * Updated:     November 12, 2026 (CS 499 Computer Science Capstone)
 * Version:     2.0
 *
 * Description: Reads and writes the users table: creating accounts, checking logins, and
 *              storing each user's text notification setting and phone number, and saving
 *              each account's login throttling state.
 */
package com.zybooks.randall_matthew_scalable;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;

import com.zybooks.randall_matthew_scalable.ScalableDatabase.UserTable;

/**
 * Data access for the users table.
 *
 * createAccount hashes the password, which is deliberately slow, so it must be called off the
 * main thread. Sign-in no longer happens here: findLoginRecord hands SqliteAuthRepository the
 * stored hash and the account's login throttling state, and the repository decides the result.
 * All of these methods are called from the repositories on the background database thread.
 *
 * The SMS setting and phone number live here, one pair per user, rather than in a settings file
 * shared by the whole phone. That way two people who share a phone each choose for themselves
 * whether to get texts, and each goal text goes to the right person's number.
 *
 * @author Matthew Randall
 * @version 2.0
 */
public class UserDao {

    /** Returned in place of a user ID when there is no matching user. */
    public static final long NO_USER = -1L;

    private final ScalableDatabase database;

    /**
     * @param context any context in the app
     */
    public UserDao(Context context) {
        this(ScalableDatabase.getInstance(context));
    }

    /**
     * Creates a DAO over a specific database. The repositories and the migration test use this.
     *
     * @param database the open database helper
     */
    UserDao(ScalableDatabase database) {
        this.database = database;
    }

    /**
     * What sign-in needs to know about one account: its ID, its stored password hash, and its
     * current login throttling state. Objects of this class never change.
     */
    public static final class LoginRecord {
        private final long userId;
        private final String passwordHash;
        private final LoginThrottle.State throttleState;

        /**
         * @param userId        the account's ID
         * @param passwordHash  the stored value from PasswordHasher
         * @param throttleState the account's login throttling state
         */
        LoginRecord(long userId, String passwordHash, LoginThrottle.State throttleState) {
            this.userId = userId;
            this.passwordHash = passwordHash;
            this.throttleState = throttleState;
        }

        /** @return the account's ID */
        public long getUserId() {
            return userId;
        }

        /** @return the stored value from PasswordHasher, in the form iterations:salt:hash */
        public String getPasswordHash() {
            return passwordHash;
        }

        /** @return the account's failures, lockout count, and lockout end time */
        public LoginThrottle.State getThrottleState() {
            return throttleState;
        }
    }

    /**
     * Creates a new account if the username is free. Run this off the main thread.
     *
     * @param username the username, already trimmed
     * @param password the password as typed; the caller clears the array afterward
     * @return the new user's ID, or NO_USER if that username is already taken
     */
    public long createAccount(String username, char[] password) {
        // Checking first skips the slow hash when the name is taken.
        if (usernameExists(username)) {
            return NO_USER;
        }
        ContentValues values = new ContentValues();
        values.put(UserTable.COL_USERNAME, username);
        values.put(UserTable.COL_PASSWORD_HASH, PasswordHasher.hash(password));

        // The username column is also UNIQUE, so the database itself refuses a duplicate if
        // one slipped past the check above. insert() reports that refusal by returning -1.
        long id = database.getWritableDatabase().insert(UserTable.TABLE, null, values);
        return id == -1L ? NO_USER : id;
    }

    /**
     * @param username the username to look for; capitalization doesn't matter
     * @return true if an account already uses that username
     */
    public boolean usernameExists(String username) {
        try (Cursor cursor = database.getReadableDatabase().query(UserTable.TABLE,
                new String[]{UserTable.COL_ID}, UserTable.COL_USERNAME + " = ?",
                new String[]{username}, null, null, null)) {
            return cursor.moveToFirst();
        }
    }

    /**
     * Looks up an account for sign-in, including its login throttling state. This does not
     * check the password, so the caller can refuse a locked account before spending any time on
     * the slow hash.
     *
     * @param username the username as typed, matched without regard to capitalization
     * @return the account's record, or null if no account has that username
     */
    public LoginRecord findLoginRecord(String username) {
        // The username is passed as a selection argument (the ?), never pasted into the SQL.
        try (Cursor cursor = database.getReadableDatabase().query(UserTable.TABLE,
                new String[]{UserTable.COL_ID, UserTable.COL_PASSWORD_HASH,
                        UserTable.COL_FAILED_ATTEMPTS, UserTable.COL_LOCKOUT_COUNT,
                        UserTable.COL_LOCKED_UNTIL},
                UserTable.COL_USERNAME + " = ?", new String[]{username},
                null, null, null)) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            LoginThrottle.State state = new LoginThrottle.State(
                    cursor.getInt(2), cursor.getInt(3), cursor.getLong(4));
            return new LoginRecord(cursor.getLong(0), cursor.getString(1), state);
        }
    }

    /**
     * Saves an account's login throttling state after a sign-in attempt.
     *
     * @param userId the account's ID
     * @param state  the state LoginThrottle returned for this attempt
     */
    public void saveLoginState(long userId, LoginThrottle.State state) {
        ContentValues values = new ContentValues();
        values.put(UserTable.COL_FAILED_ATTEMPTS, state.getFailedAttempts());
        values.put(UserTable.COL_LOCKOUT_COUNT, state.getLockoutCount());
        values.put(UserTable.COL_LOCKED_UNTIL, state.getLockedUntilMillis());
        updateUser(userId, values);
    }

    /**
     * @param userId the signed-in user
     * @return true if that user turned on goal texts
     */
    public boolean isSmsEnabled(long userId) {
        try (Cursor cursor = queryUser(userId, UserTable.COL_SMS_ENABLED)) {
            return cursor.moveToFirst() && cursor.getInt(0) == 1;
        }
    }

    /**
     * @param userId  the signed-in user
     * @param enabled true to turn goal texts on, false to turn them off
     */
    public void setSmsEnabled(long userId, boolean enabled) {
        ContentValues values = new ContentValues();
        values.put(UserTable.COL_SMS_ENABLED, enabled ? 1 : 0);
        updateUser(userId, values);
    }

    /**
     * @param userId the signed-in user
     * @return that user's 10-digit phone number for goal texts, or an empty string if none
     */
    public String getSmsPhone(long userId) {
        try (Cursor cursor = queryUser(userId, UserTable.COL_SMS_PHONE)) {
            return cursor.moveToFirst() ? cursor.getString(0) : "";
        }
    }

    /**
     * @param userId the signed-in user
     * @param phone  a complete 10-digit number, or an empty string to clear it
     */
    public void setSmsPhone(long userId, String phone) {
        ContentValues values = new ContentValues();
        values.put(UserTable.COL_SMS_PHONE, phone);
        updateUser(userId, values);
    }

    /** Reads one column from one user's row. The caller closes the cursor. */
    private Cursor queryUser(long userId, String column) {
        return database.getReadableDatabase().query(UserTable.TABLE, new String[]{column},
                UserTable.COL_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, null);
    }

    /** Writes the given columns to one user's row. */
    private void updateUser(long userId, ContentValues values) {
        database.getWritableDatabase().update(UserTable.TABLE, values,
                UserTable.COL_ID + " = ?", new String[]{String.valueOf(userId)});
    }
}
