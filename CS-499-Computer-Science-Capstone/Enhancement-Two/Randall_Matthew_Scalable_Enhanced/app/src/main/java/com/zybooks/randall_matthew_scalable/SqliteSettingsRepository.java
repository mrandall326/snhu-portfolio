/*
 * File:        SqliteSettingsRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Reads and writes text notification settings through UserDao on the background
 *              database thread.
 */
package com.zybooks.randall_matthew_scalable;

import java.util.concurrent.Executor;

/**
 * The real SettingsRepository, backed by the SMS columns of the users table.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SqliteSettingsRepository extends SqliteRepository implements SettingsRepository {

    private final UserDao userDao;

    /** @param userDao the users table */
    public SqliteSettingsRepository(UserDao userDao) {
        super();
        this.userDao = userDao;
    }

    /**
     * @param userDao  the users table
     * @param executor where the work runs; the instrumented tests run it in place
     */
    SqliteSettingsRepository(UserDao userDao, Executor executor) {
        super(executor);
        this.userDao = userDao;
    }

    @Override
    public void loadSmsSettings(long userId, RepositoryCallback<SmsSettings> callback) {
        run(() -> new SmsSettings(userDao.isSmsEnabled(userId),
                // A stored number is checked again on the way out, so anything that isn't a
                // complete number is treated as no number at all.
                InputValidator.toValidPhone(userDao.getSmsPhone(userId))), callback);
    }

    @Override
    public void setSmsEnabled(long userId, boolean enabled, RepositoryCallback<Boolean> callback) {
        run(() -> {
            userDao.setSmsEnabled(userId, enabled);
            return true;
        }, callback);
    }

    @Override
    public void setSmsPhone(long userId, String typed, RepositoryCallback<Boolean> callback) {
        run(() -> {
            userDao.setSmsPhone(userId, InputValidator.toValidPhone(typed));
            return true;
        }, callback);
    }
}
