/*
 * File:        LoginThrottleTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 9, 2026
 * Version:     1.0
 *
 * Description: Unit tests for LoginThrottle, run against a test clock so lockouts can be
 *              checked without waiting for them.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.time.Duration;

/**
 * Tests LoginThrottle. It has no Android code in it, and the clock is passed in, so these tests
 * run on the computer and can move time forward instantly.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class LoginThrottleTest {

    private MutableClock clock;
    private LoginThrottle throttle;

    @Before
    public void setUp() {
        clock = new MutableClock();
        throttle = new LoginThrottle(clock);
    }

    /** Records the given number of wrong passwords in a row, starting from the given state. */
    private LoginThrottle.State failTimes(LoginThrottle.State state, int times) {
        for (int i = 0; i < times; i++) {
            state = throttle.recordFailure(state);
        }
        return state;
    }

    @Test
    public void newAccountIsNotLocked() {
        assertFalse(throttle.isLocked(LoginThrottle.State.CLEAR));
        assertEquals(Duration.ZERO, throttle.remaining(LoginThrottle.State.CLEAR));
    }

    @Test
    public void failuresBelowTheLimitAreCountedButDoNotLock() {
        LoginThrottle.State state = failTimes(LoginThrottle.State.CLEAR, LoginThrottle.MAX_ATTEMPTS - 1);
        assertEquals(LoginThrottle.MAX_ATTEMPTS - 1, state.getFailedAttempts());
        assertFalse(throttle.isLocked(state));
    }

    @Test
    public void reachingTheLimitLocksForTheBaseLockout() {
        LoginThrottle.State state = failTimes(LoginThrottle.State.CLEAR, LoginThrottle.MAX_ATTEMPTS);
        assertTrue(throttle.isLocked(state));
        assertEquals(1, state.getLockoutCount());
        assertEquals(0, state.getFailedAttempts());
        assertEquals(LoginThrottle.BASE_LOCKOUT, throttle.remaining(state));
    }

    @Test
    public void lockoutEndsOnceItsTimeHasPassed() {
        LoginThrottle.State state = failTimes(LoginThrottle.State.CLEAR, LoginThrottle.MAX_ATTEMPTS);

        clock.advance(LoginThrottle.BASE_LOCKOUT.minusSeconds(1));
        assertTrue(throttle.isLocked(state));
        assertEquals(Duration.ofSeconds(1), throttle.remaining(state));

        clock.advance(Duration.ofSeconds(1));
        assertFalse(throttle.isLocked(state));
        assertEquals(Duration.ZERO, throttle.remaining(state));
    }

    @Test
    public void eachLaterLockoutLastsTwiceAsLong() {
        LoginThrottle.State state = failTimes(LoginThrottle.State.CLEAR, LoginThrottle.MAX_ATTEMPTS);
        assertEquals(Duration.ofMinutes(1), throttle.remaining(state));

        clock.advance(Duration.ofMinutes(1));
        state = failTimes(state, LoginThrottle.MAX_ATTEMPTS);
        assertEquals(2, state.getLockoutCount());
        assertEquals(Duration.ofMinutes(2), throttle.remaining(state));

        clock.advance(Duration.ofMinutes(2));
        state = failTimes(state, LoginThrottle.MAX_ATTEMPTS);
        assertEquals(Duration.ofMinutes(4), throttle.remaining(state));
    }

    @Test
    public void lockoutLengthStopsAtTheMaximum() {
        assertEquals(Duration.ofMinutes(1), LoginThrottle.lockoutLength(1));
        assertEquals(Duration.ofMinutes(32), LoginThrottle.lockoutLength(6));
        assertEquals(LoginThrottle.MAX_LOCKOUT, LoginThrottle.lockoutLength(7));
        // A very large lockout count must not overflow into a negative or tiny duration.
        assertEquals(LoginThrottle.MAX_LOCKOUT, LoginThrottle.lockoutLength(1_000));
    }

    @Test
    public void correctPasswordClearsFailuresAndLockoutHistory() {
        LoginThrottle.State state = failTimes(LoginThrottle.State.CLEAR, LoginThrottle.MAX_ATTEMPTS + 2);
        state = throttle.recordSuccess();
        assertEquals(0, state.getFailedAttempts());
        assertEquals(0, state.getLockoutCount());
        assertFalse(throttle.isLocked(state));

        // After a success, the next lockout is back to the base length.
        state = failTimes(state, LoginThrottle.MAX_ATTEMPTS);
        assertEquals(LoginThrottle.BASE_LOCKOUT, throttle.remaining(state));
    }

    @Test
    public void damagedStoredValuesAreTreatedAsZero() {
        // Negative values could only come from a damaged database row. They are clamped so they
        // can't be used to get extra attempts.
        LoginThrottle.State state = new LoginThrottle.State(-10, -1, -500L);
        assertEquals(0, state.getFailedAttempts());
        assertEquals(0, state.getLockoutCount());
        assertEquals(0L, state.getLockedUntilMillis());
    }
}
