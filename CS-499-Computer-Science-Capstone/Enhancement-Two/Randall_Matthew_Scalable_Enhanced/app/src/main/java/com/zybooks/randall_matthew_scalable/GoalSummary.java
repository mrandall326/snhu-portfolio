/*
 * File:        GoalSummary.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Works out what the goal summary card on the weigh-in screen should say, from the
 *              goal and the latest weigh-in.
 */
package com.zybooks.randall_matthew_scalable;

/**
 * What the summary card at the top of the weigh-in screen should show.
 *
 * These decisions used to sit inside WeightLogFragment's updateSummary method, mixed in with the
 * code that sets text on the views, so they could only be checked by running the app. Here they
 * are plain Java: the ViewModel builds a GoalSummary, and the screen only turns it into text and
 * colors. GoalSummaryTest checks every case.
 *
 * The wording never assumes the user is losing weight. The card reports the distance to the goal
 * in whichever direction it lies, and the progress bar measures the trip from the weight the user
 * was at when they set the goal.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class GoalSummary {

    /** Which message the card shows. */
    public enum State {
        /** No goal has been set. */
        NO_GOAL,
        /** A goal is set, but there are no weigh-ins, or none from when the goal was set. */
        NO_ENTRIES,
        /** On the way to the goal. */
        IN_PROGRESS,
        /** The latest weigh-in landed on the goal. */
        REACHED,
        /** The latest weigh-in went past the goal. */
        PASSED
    }

    private final State state;
    private final GoalWeight goal;
    private final Float latestWeight;
    private final int percent;
    private final float distance;

    /** Use of() instead of calling this directly. */
    private GoalSummary(State state, GoalWeight goal, Float latestWeight, int percent, float distance) {
        this.state = state;
        this.goal = goal;
        this.latestWeight = latestWeight;
        this.percent = percent;
        this.distance = distance;
    }

    /**
     * Builds the summary.
     *
     * @param goal         the user's goal, or null if none is set
     * @param latestWeight the newest weigh-in in pounds, or null if there are none
     * @return what the card should show
     */
    public static GoalSummary of(GoalWeight goal, Float latestWeight) {
        if (goal == null) {
            return new GoalSummary(State.NO_GOAL, null, latestWeight, 0, 0f);
        }
        if (latestWeight == null || !goal.hasStart()) {
            return new GoalSummary(State.NO_ENTRIES, goal, latestWeight, 0, 0f);
        }
        // Distances are rounded to the tenth of a pound shown on screen, so a weigh-in that
        // displays the same as the goal counts as landing on it.
        float distance = InputValidator.roundWeight(Math.abs(latestWeight - goal.getGoal()));
        if (goal.isReachedBy(latestWeight)) {
            State state = distance == 0f ? State.REACHED : State.PASSED;
            return new GoalSummary(state, goal, latestWeight, 100, distance);
        }
        return new GoalSummary(State.IN_PROGRESS, goal, latestWeight,
                goal.percentComplete(latestWeight), distance);
    }

    /** @return which message the card shows */
    public State getState() {
        return state;
    }

    /** @return the goal, or null if none is set */
    public GoalWeight getGoal() {
        return goal;
    }

    /** @return the newest weigh-in, or null if there are none */
    public Float getLatestWeight() {
        return latestWeight;
    }

    /** @return how far along the progress bar is, from 0 to 100 */
    public int getPercent() {
        return percent;
    }

    /** @return pounds left to the goal, or pounds past it once reached */
    public float getDistance() {
        return distance;
    }

    /** @return true once the goal has been reached or passed */
    public boolean isReached() {
        return state == State.REACHED || state == State.PASSED;
    }
}
