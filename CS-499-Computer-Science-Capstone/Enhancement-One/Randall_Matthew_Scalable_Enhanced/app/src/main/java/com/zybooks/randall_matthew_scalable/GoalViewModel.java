/*
 * File:        GoalViewModel.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Holds the goal screen's state: whether Save is enabled, which direction the typed
 *              goal represents, and whether the goal passes the input rules.
 */
package com.zybooks.randall_matthew_scalable;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/**
 * The ViewModel behind GoalFragment.
 *
 * As the user types, the fragment passes the text here, and {@link #getForm()} reports whether
 * Save should be enabled and which sentence goes under the field. When the user saves, the goal
 * is checked with InputValidator, and either {@link #getAccepted()} carries the rounded goal back
 * to the fragment, which hands it to the weigh-in screen to save, or {@link #getInvalid()} asks
 * the fragment to show the range error.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class GoalViewModel extends ViewModel {

    /** Which way the typed goal lies from the latest weigh-in. */
    public enum Direction {
        /** Nothing usable typed yet, or no weigh-in to compare against. */
        HINT,
        /** The goal is below the latest weigh-in. */
        DOWN,
        /** The goal is above the latest weigh-in. */
        UP,
        /** The goal matches the latest weigh-in. */
        SAME
    }

    /** What the screen shows for the current text. */
    public static final class Form {
        private final boolean saveEnabled;
        private final Direction direction;
        private final float amount;

        /**
         * @param saveEnabled true if Save should be enabled
         * @param direction   which sentence goes under the field
         * @param amount      pounds between the goal and the latest weigh-in
         */
        Form(boolean saveEnabled, Direction direction, float amount) {
            this.saveEnabled = saveEnabled;
            this.direction = direction;
            this.amount = amount;
        }

        /** @return true if Save should be enabled */
        public boolean isSaveEnabled() {
            return saveEnabled;
        }

        /** @return which sentence goes under the field */
        public Direction getDirection() {
            return direction;
        }

        /** @return pounds between the goal and the latest weigh-in, for DOWN and UP */
        public float getAmount() {
            return amount;
        }
    }

    private final MutableLiveData<Form> form =
            new MutableLiveData<>(new Form(false, Direction.HINT, 0f));
    private final MutableLiveData<Event<Float>> accepted = new MutableLiveData<>();
    private final MutableLiveData<Event<InputValidator.Result>> invalid = new MutableLiveData<>();

    /** The latest weigh-in in pounds, or 0 if there are none. */
    private float latestWeight;

    /**
     * Creates the ViewModel. The goal screen needs no repository, since the accepted goal is
     * handed to the weigh-in screen, which saves it.
     */
    public GoalViewModel() {
        // Nothing to set up until the screen passes in the latest weigh-in.
    }

    /** @return Save's state and the direction sentence for the current text */
    public LiveData<Form> getForm() {
        return form;
    }

    /** @return a goal that passed the rules and should be saved */
    public LiveData<Event<Float>> getAccepted() {
        return accepted;
    }

    /** @return the reason a goal was refused */
    public LiveData<Event<InputValidator.Result>> getInvalid() {
        return invalid;
    }

    /** @param latestWeight the latest weigh-in in pounds, or 0 if there are none */
    public void setLatestWeight(float latestWeight) {
        this.latestWeight = latestWeight;
    }

    /**
     * Updates Save and the direction sentence for newly typed text.
     *
     * @param text the goal field's text
     */
    public void onGoalTextChanged(String text) {
        Float goal = InputValidator.parseWeight(text);
        boolean usable = goal != null && goal > 0f;
        if (!usable || latestWeight <= 0f) {
            form.setValue(new Form(usable, Direction.HINT, 0f));
            return;
        }
        float difference = InputValidator.roundWeight(latestWeight - goal);
        Direction direction = difference == 0f ? Direction.SAME
                : difference > 0f ? Direction.DOWN : Direction.UP;
        form.setValue(new Form(true, direction, Math.abs(difference)));
    }

    /**
     * Checks the goal and either accepts it or reports why not.
     *
     * @param text the goal field's text
     */
    public void save(String text) {
        InputValidator.Result result = InputValidator.checkWeight(text);
        if (result != InputValidator.Result.VALID) {
            invalid.setValue(new Event<>(result));
            return;
        }
        accepted.setValue(new Event<>(InputValidator.roundWeight(InputValidator.parseWeight(text))));
    }
}
