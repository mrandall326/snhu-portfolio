/*
 * File:        SessionManager.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 360 Mobile Architecture and Programming
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     October 14, 2026
 * Updated:     November 12, 2026 (CS 499 Computer Science Capstone)
 * Version:     2.0
 *
 * Description: Remembers which user is signed in and when they signed in, so the app opens
 *              straight to their weigh-ins until they sign out or the session expires.
 */
package com.zybooks.randall_matthew_scalable;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Keeps track of the signed-in user between launches.
 *
 * The user's ID and the time they signed in are saved in a private preferences file that other
 * apps can't read. No username or password is kept here. Every screen asks this class whose data
 * to use.
 *
 * A session ends when the user signs out or when SessionPolicy says it has lasted too long. An
 * expired session is cleared the moment it is noticed, so every later check sees the user as
 * signed out. MainActivity checks whenever the app comes back to the screen and sends the user to
 * the login screen if their session ran out while they were away.
 *
 * The preferences file is left out of backups (see data_extraction_rules.xml), so a session
 * can't be restored onto another phone.
 *
 * @author Matthew Randall
 * @version 2.0
 */
public final class SessionManager {

    /** The preferences file name. Backup rules refer to it as scalable_session.xml. */
    private static final String PREFS = "scalable_session";
    private static final String KEY_USER_ID = "signed_in_user_id";
    private static final String KEY_SIGNED_IN_AT = "signed_in_at";

    private SessionManager() {
        // Utility class; not meant to be created.
    }

    /**
     * @param context any context in the app
     * @return the signed-in user's ID, or UserDao.NO_USER if nobody is signed in or the session
     *         has expired
     */
    public static long getUserId(Context context) {
        SharedPreferences prefs = prefs(context);
        long userId = prefs.getLong(KEY_USER_ID, UserDao.NO_USER);
        if (userId == UserDao.NO_USER) {
            return UserDao.NO_USER;
        }
        long signedInAt = prefs.getLong(KEY_SIGNED_IN_AT, SessionPolicy.NO_SIGN_IN_TIME);
        if (SessionPolicy.isExpired(signedInAt, System.currentTimeMillis())) {
            signOut(context);
            return UserDao.NO_USER;
        }
        return userId;
    }

    /**
     * @param context any context in the app
     * @return true if someone is signed in and their session hasn't expired
     */
    public static boolean isSignedIn(Context context) {
        return getUserId(context) != UserDao.NO_USER;
    }

    /**
     * Starts a session for the user and records when it started.
     *
     * @param context any context in the app
     * @param userId  the user who just signed in
     */
    public static void signIn(Context context, long userId) {
        prefs(context).edit()
                .putLong(KEY_USER_ID, userId)
                .putLong(KEY_SIGNED_IN_AT, System.currentTimeMillis())
                .apply();
    }

    /**
     * Ends the session.
     *
     * @param context any context in the app
     */
    public static void signOut(Context context) {
        prefs(context).edit()
                .remove(KEY_USER_ID)
                .remove(KEY_SIGNED_IN_AT)
                .apply();
    }

    /**
     * @param context any context in the app
     * @return the private preferences file that holds the session
     */
    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
