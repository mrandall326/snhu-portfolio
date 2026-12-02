/*
 * File:        SessionPolicy.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Decides when a signed-in session has lasted too long and must end.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.Duration;

/**
 * The rule for how long a sign-in lasts.
 *
 * In the original app, the session was only the user's ID saved on the phone, with no time
 * attached, so a session never ended and anyone who picked up the unlocked phone weeks later was
 * still signed in. SessionManager now saves the time of each sign-in, and this class decides when
 * that sign-in has expired. It has no Android code in it, so the rule is unit tested on the
 * computer in SessionPolicyTest.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class SessionPolicy {

    /**
     * How long a sign-in lasts. Twelve hours covers a day's use, including a morning weigh-in and
     * an evening check, while still ending sessions on a phone that was left signed in.
     */
    public static final Duration SESSION_LENGTH = Duration.ofHours(12);

    /** Stored in place of a sign-in time when none was saved, as with sessions from version 1. */
    public static final long NO_SIGN_IN_TIME = 0L;

    private SessionPolicy() {
        // Utility class; not meant to be created.
    }

    /**
     * Checks whether a session has expired.
     *
     * A missing sign-in time counts as expired, so anyone still signed in from before this
     * version is asked to sign in once more. A sign-in time later than now can only come from the
     * phone's clock being moved back, and it counts as expired too, rather than letting a changed
     * clock stretch a session out.
     *
     * @param signedInAtMillis when the user signed in, in epoch milliseconds, or NO_SIGN_IN_TIME
     * @param nowMillis        the current time in epoch milliseconds
     * @return true if the user must sign in again
     */
    public static boolean isExpired(long signedInAtMillis, long nowMillis) {
        if (signedInAtMillis <= NO_SIGN_IN_TIME || signedInAtMillis > nowMillis) {
            return true;
        }
        return nowMillis - signedInAtMillis >= SESSION_LENGTH.toMillis();
    }
}
