/*
 * File:        SqliteGoalRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Reads and writes goal weights through GoalDao on the background database thread.
 */
package com.zybooks.randall_matthew_scalable;

import java.util.concurrent.Executor;

/**
 * The real GoalRepository, backed by GoalDao. Like the other repositories, it checks the goal
 * against InputValidator once more before writing it.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SqliteGoalRepository extends SqliteRepository implements GoalRepository {

    private final GoalDao goalDao;

    /** @param goalDao the goal_weight table */
    public SqliteGoalRepository(GoalDao goalDao) {
        super();
        this.goalDao = goalDao;
    }

    /**
     * @param goalDao  the goal_weight table
     * @param executor where the work runs; the instrumented tests run it in place
     */
    SqliteGoalRepository(GoalDao goalDao, Executor executor) {
        super(executor);
        this.goalDao = goalDao;
    }

    @Override
    public void loadGoal(long userId, RepositoryCallback<GoalWeight> callback) {
        run(() -> goalDao.getGoal(userId), callback);
    }

    @Override
    public void saveGoal(long userId, GoalWeight goal, RepositoryCallback<Boolean> callback) {
        run(() -> {
            if (InputValidator.checkWeight(goal.getGoal()) != InputValidator.Result.VALID) {
                throw new IllegalArgumentException("Goal breaks the input rules");
            }
            goalDao.saveGoal(userId, goal);
            return true;
        }, callback);
    }
}
