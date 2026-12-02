/*
 * File:        DemoAccountLoader.java (debug builds only)
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: Creates a "demo" account filled with ten years of weigh-ins and a goal, so the
 *              enhancements can be seen and demonstrated with a realistic amount of data.
 */
package com.zybooks.randall_matthew_scalable;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import com.zybooks.randall_matthew_scalable.ScalableDatabase.WeightTable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Adds a demo account to debug builds: username {@value #USERNAME}, password
 * {@value #PASSWORD}.
 *
 * The account gets the same ten years of weigh-ins the unit tests use (3,296 entries from
 * weigh_ins_ten_years.csv, made by tools/generate_weigh_ins.py) and a goal of 185 lb set from the
 * first weigh-in. The dates are moved forward so the newest weigh-in falls on yesterday, which
 * leaves today open for adding a weigh-in during a demonstration, and keeps the 7-day average,
 * the 28-day trend, and the goal date current whenever the account is created.
 *
 * The loader does nothing if the account already exists. To start over with fresh dates, clear
 * the app's storage in the phone's settings, or uninstall and reinstall the debug build.
 *
 * Everything is written in one database transaction: the account, all the weigh-ins, and the
 * goal. Signing in during the second or two it takes therefore finds either no demo account or
 * a complete one, never a half-filled history. One transaction is also far faster than saving
 * each weigh-in on its own, since SQLite then writes to storage once instead of 3,296 times.
 *
 * The account is created through UserDao and the goal through GoalDao, so the password is
 * hashed and stored exactly as it is for an account made on the login screen. Only the
 * weigh-ins are inserted directly, in bulk.
 *
 * @author Matthew Randall
 * @version 1.0
 */
final class DemoAccountLoader {

    /** The demo account's username. */
    static final String USERNAME = "demo";
    /** The demo account's password. */
    static final String PASSWORD = "demo1234";
    /** The demo account's goal weight in pounds. */
    static final float GOAL = 185f;

    private static final String TAG = "DemoAccountLoader";
    private static final String DATA_FILE = "weigh_ins_ten_years.csv";

    private DemoAccountLoader() {
    }

    /**
     * Creates the demo account if it doesn't exist yet. Run this off the main thread.
     *
     * @param context the application context
     */
    static void loadIfMissing(Context context) {
        try {
            UserDao users = new UserDao(context);
            if (users.usernameExists(USERNAME)) {
                return;
            }
            List<WeightEntry> history = readHistory(context);
            if (history.isEmpty()) {
                return;
            }

            ScalableDatabase database = ScalableDatabase.getInstance(context);
            SQLiteDatabase db = database.getWritableDatabase();
            db.beginTransaction();
            try {
                char[] password = PASSWORD.toCharArray();
                long userId = users.createAccount(USERNAME, password);
                Arrays.fill(password, '\0');
                if (userId == UserDao.NO_USER) {
                    return;
                }

                ContentValues row = new ContentValues();
                for (WeightEntry entry : history) {
                    row.clear();
                    row.put(WeightTable.COL_USER_ID, userId);
                    row.put(WeightTable.COL_DATE, entry.getDate().toEpochDay());
                    row.put(WeightTable.COL_WEIGHT, entry.getWeight());
                    db.insert(WeightTable.TABLE, null, row);
                }

                float firstWeight = history.get(0).getWeight();
                new GoalDao(context).saveGoal(userId, GoalWeight.startingFrom(GOAL, firstWeight));

                db.setTransactionSuccessful();
                Log.i(TAG, "Created the demo account with " + history.size() + " weigh-ins");
            } finally {
                db.endTransaction();
            }
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Couldn't create the demo account", e);
        }
    }

    /**
     * Reads the weigh-ins from the debug assets in the order they were logged, which is ID
     * order, and moves every date forward by the same number of days so the newest one is
     * yesterday.
     *
     * @return the weigh-ins, with the oldest by ID first
     */
    private static List<WeightEntry> readHistory(Context context) throws IOException {
        List<WeightEntry> entries = new ArrayList<>();
        LocalDate newest = null;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open(DATA_FILE), StandardCharsets.UTF_8))) {
            reader.readLine(); // header: id,entry_date,weight
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",");
                LocalDate date = LocalDate.parse(parts[1]);
                entries.add(new WeightEntry(Long.parseLong(parts[0]), date,
                        Float.parseFloat(parts[2])));
                if (newest == null || date.isAfter(newest)) {
                    newest = date;
                }
            }
        }
        if (newest == null) {
            return entries;
        }

        long shift = ChronoUnit.DAYS.between(newest, LocalDate.now().minusDays(1));
        List<WeightEntry> moved = new ArrayList<>(entries.size());
        for (WeightEntry e : entries) {
            moved.add(new WeightEntry(e.getId(), e.getDate().plusDays(shift), e.getWeight()));
        }
        return moved;
    }
}
