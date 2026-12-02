/*
 * File:        GoalRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: What the screens can ask of the goal weight data. SqliteGoalRepository is the
 *              version backed by the real database.
 */
package com.zybooks.randall_matthew_scalable;

/**
 * Goal weight operations.
 *
 * The app uses {@link SqliteGoalRepository}, and the unit tests use a fake that keeps the goal in
 * a field, so the goal logic can be tested without a database.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public interface GoalRepository {

    /**
     * Loads a user's goal.
     *
     * @param userId   the signed-in user
     * @param callback receives the goal, or null if the user hasn't set one
     */
    void loadGoal(long userId, RepositoryCallback<GoalWeight> callback);

    /**
     * Saves a user's goal, replacing any goal they had before.
     *
     * @param userId   the signed-in user
     * @param goal     the new goal
     * @param callback receives true once it is saved
     */
    void saveGoal(long userId, GoalWeight goal, RepositoryCallback<Boolean> callback);
}
