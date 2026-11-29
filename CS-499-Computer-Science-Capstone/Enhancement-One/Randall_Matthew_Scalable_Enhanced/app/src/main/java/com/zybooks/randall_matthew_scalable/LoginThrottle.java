/*
 * File:        LoginThrottle.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 9, 2026
 * Version:     1.0
 *
 * Description: Limits how many wrong passwords can be tried against an account. After a set
 *              number of failures in a row, the account is locked for a while, and each later
 *              lockout lasts longer than the one before.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.Clock;
import java.time.Duration;

/**
 * Login throttling for Scalable's accounts.
 *
 * Without a limit, anyone holding the phone could keep guessing a password as fast as they could
 * type. This class decides when that has to stop. After {@link #MAX_ATTEMPTS} wrong passwords in
 * a row, the account is locked for {@link #BASE_LOCKOUT}. If the guessing starts again after the
 * lockout ends, the next lockout is twice as long, then twice that, up to {@link #MAX_LOCKOUT}.
 * A correct password clears everything.
 *
 * The class only does the math. It takes the account's current {@link State} and returns the new
 * one, and the caller saves that state in the users table, so a lockout survives the app being
 * closed or the phone being restarted.
 *
 * The time comes from a {@link Clock} passed into the constructor rather than from the system
 * directly. The app passes the real clock, and the unit tests in LoginThrottleTest pass one they
 * can move forward by hand, so a ten-minute lockout can be tested in a few milliseconds.
 *
 * One known limit: the lockout uses the phone's wall clock, so someone who changes the phone's
 * date can shorten a lockout. Android's elapsed-time counter can't be used instead because it
 * resets when the phone restarts, which would end every lockout on a reboot.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class LoginThrottle {

    /** Wrong passwords in a row allowed before the account locks. */
    public static final int MAX_ATTEMPTS = 5;

    /** Length of the first lockout. Each later lockout doubles it. */
    public static final Duration BASE_LOCKOUT = Duration.ofMinutes(1);

    /** The longest a single lockout can last, however many came before it. */
    public static final Duration MAX_LOCKOUT = Duration.ofHours(1);

    /**
     * The throttling state for one account: wrong passwords since the last lockout or success,
     * how many lockouts have happened, and when the current lockout ends. Objects of this class
     * never change, so a state read from the database can't be altered by accident.
     */
    public static final class State {

        /** The state of an account with no recent failures. */
        public static final State CLEAR = new State(0, 0, 0L);

        private final int failedAttempts;
        private final int lockoutCount;
        private final long lockedUntilMillis;

        /**
         * @param failedAttempts    wrong passwords since the last lockout or success
         * @param lockoutCount      lockouts since the last successful sign-in
         * @param lockedUntilMillis when the current lockout ends, in epoch milliseconds, or 0
         */
        public State(int failedAttempts, int lockoutCount, long lockedUntilMillis) {
            this.failedAttempts = Math.max(0, failedAttempts);
            this.lockoutCount = Math.max(0, lockoutCount);
            this.lockedUntilMillis = Math.max(0L, lockedUntilMillis);
        }

        /** @return wrong passwords since the last lockout or success */
        public int getFailedAttempts() {
            return failedAttempts;
        }

        /** @return lockouts since the last successful sign-in */
        public int getLockoutCount() {
            return lockoutCount;
        }

        /** @return when the current lockout ends, in epoch milliseconds, or 0 if never locked */
        public long getLockedUntilMillis() {
            return lockedUntilMillis;
        }
    }

    private final Clock clock;

    /**
     * @param clock where the current time comes from; the app passes Clock.systemUTC()
     */
    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    /**
     * @param state the account's current state
     * @return true if the account is locked right now, so the password shouldn't even be checked
     */
    public boolean isLocked(State state) {
        return clock.millis() < state.getLockedUntilMillis();
    }

    /**
     * @param state the account's current state
     * @return how long until the lockout ends, or zero if the account isn't locked
     */
    public Duration remaining(State state) {
        long millis = state.getLockedUntilMillis() - clock.millis();
        return millis > 0 ? Duration.ofMillis(millis) : Duration.ZERO;
    }

    /**
     * Records a wrong password. On the attempt that reaches the limit, the account locks and the
     * failure count starts over, so the next round of guesses after the lockout gets the same
     * number of tries but leads to a longer lockout.
     *
     * @param state the account's state before this attempt
     * @return the state to save after this attempt
     */
    public State recordFailure(State state) {
        int failed = state.getFailedAttempts() + 1;
        if (failed < MAX_ATTEMPTS) {
            return new State(failed, state.getLockoutCount(), state.getLockedUntilMillis());
        }
        int lockouts = state.getLockoutCount() + 1;
        long until = clock.millis() + lockoutLength(lockouts).toMillis();
        return new State(0, lockouts, until);
    }

    /**
     * Records a correct password, which clears the failures and the lockout history.
     *
     * @return the state to save after a successful sign-in
     */
    public State recordSuccess() {
        return State.CLEAR;
    }

    /**
     * Works out how long a lockout lasts: BASE_LOCKOUT for the first, doubling for each one
     * after, and never more than MAX_LOCKOUT. With the current settings that is 1, 2, 4, 8, 16,
     * 32, and then 60 minutes for every lockout after that.
     *
     * @param lockoutNumber which lockout this is, starting at 1
     * @return the length of that lockout
     */
    static Duration lockoutLength(int lockoutNumber) {
        int doublings = Math.max(0, lockoutNumber - 1);
        // Once the doubled length reaches the cap, there is no need to keep doubling. Stopping
        // early also keeps the number from overflowing after a very large number of lockouts.
        long maxMinutes = MAX_LOCKOUT.toMinutes();
        long minutes = BASE_LOCKOUT.toMinutes();
        for (int i = 0; i < doublings && minutes < maxMinutes; i++) {
            minutes *= 2;
        }
        return Duration.ofMinutes(Math.min(minutes, maxMinutes));
    }
}
