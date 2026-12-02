/*
 * File:        SessionAndSummaryTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Unit tests for SessionPolicy (session expiry) and GoalSummary (the summary card).
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tests the session expiry rule and every state of the goal summary card. Neither class has
 * Android code in it, so these run on the computer.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SessionAndSummaryTest {

    private static final long NOW = 1_800_000_000_000L;

    // ---------------------------------------------------------------------------------------
    // SessionPolicy
    // ---------------------------------------------------------------------------------------

    @Test
    public void recentSignInIsStillValid() {
        assertFalse(SessionPolicy.isExpired(NOW - 1_000L, NOW));
    }

    @Test
    public void sessionExpiresAtTheSessionLength() {
        long length = SessionPolicy.SESSION_LENGTH.toMillis();
        assertFalse(SessionPolicy.isExpired(NOW - length + 1L, NOW));
        assertTrue(SessionPolicy.isExpired(NOW - length, NOW));
    }

    @Test
    public void sessionWithoutASignInTimeHasExpired() {
        // Sessions saved by version 1 of the app have no sign-in time.
        assertTrue(SessionPolicy.isExpired(SessionPolicy.NO_SIGN_IN_TIME, NOW));
    }

    @Test
    public void signInTimeInTheFutureCountsAsExpired() {
        // Only possible if the phone's clock was moved back, which shouldn't extend a session.
        assertTrue(SessionPolicy.isExpired(NOW + 60_000L, NOW));
    }

    // ---------------------------------------------------------------------------------------
    // GoalSummary
    // ---------------------------------------------------------------------------------------

    @Test
    public void noGoalAndNoEntries() {
        assertEquals(GoalSummary.State.NO_GOAL, GoalSummary.of(null, 190f).getState());
        GoalWeight goal = GoalWeight.startingFrom(185f, 200f);
        assertEquals(GoalSummary.State.NO_ENTRIES, GoalSummary.of(goal, null).getState());
    }

    @Test
    public void goalWithoutAStartingWeighInWaitsForEntries() {
        GoalWeight goal = GoalWeight.startingFrom(185f, 0f);
        assertEquals(GoalSummary.State.NO_ENTRIES, GoalSummary.of(goal, 190f).getState());
    }

    @Test
    public void inProgressReportsDistanceAndPercent() {
        GoalSummary summary = GoalSummary.of(GoalWeight.startingFrom(180f, 200f), 190f);
        assertEquals(GoalSummary.State.IN_PROGRESS, summary.getState());
        assertEquals(10f, summary.getDistance(), 0.001f);
        assertEquals(50, summary.getPercent());
        assertFalse(summary.isReached());
    }

    @Test
    public void landingOnTheGoalAndPassingItAreDifferent() {
        GoalWeight goal = GoalWeight.startingFrom(180f, 200f);
        assertEquals(GoalSummary.State.REACHED, GoalSummary.of(goal, 180f).getState());

        GoalSummary passed = GoalSummary.of(goal, 178.5f);
        assertEquals(GoalSummary.State.PASSED, passed.getState());
        assertEquals(1.5f, passed.getDistance(), 0.001f);
        assertEquals(100, passed.getPercent());
        assertTrue(passed.isReached());
    }

    @Test
    public void workingUpIsHandledTheSameWay() {
        GoalWeight goal = GoalWeight.startingFrom(150f, 135f);
        assertEquals(GoalSummary.State.IN_PROGRESS, GoalSummary.of(goal, 140f).getState());
        assertEquals(GoalSummary.State.PASSED, GoalSummary.of(goal, 151f).getState());
    }
}
