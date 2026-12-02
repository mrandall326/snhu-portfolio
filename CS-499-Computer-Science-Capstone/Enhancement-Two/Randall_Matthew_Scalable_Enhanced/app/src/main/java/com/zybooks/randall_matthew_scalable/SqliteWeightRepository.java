/*
 * File:        SqliteWeightRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Reads and writes weigh-ins through WeightDao on the background database thread.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The real WeightRepository, backed by WeightDao.
 *
 * Each method runs its DAO call through SqliteRepository.run, so it happens on the database
 * thread. A save also checks the weight and date with InputValidator one more time before
 * writing, so a value can't reach the database without passing the app's rules, even if a
 * future screen forgets to check it.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SqliteWeightRepository extends SqliteRepository implements WeightRepository {

    private final WeightDao weightDao;

    /** @param weightDao the daily_weight table */
    public SqliteWeightRepository(WeightDao weightDao) {
        super();
        this.weightDao = weightDao;
    }

    /**
     * @param weightDao the daily_weight table
     * @param executor  where the work runs; the instrumented tests run it in place
     */
    SqliteWeightRepository(WeightDao weightDao, Executor executor) {
        super(executor);
        this.weightDao = weightDao;
    }

    @Override
    public void loadEntries(long userId, RepositoryCallback<List<WeightEntry>> callback) {
        run(() -> weightDao.getEntries(userId), callback);
    }

    @Override
    public void saveEntry(long userId, long entryId, long replacedId, LocalDate date, float weight,
                          RepositoryCallback<Boolean> callback) {
        run(() -> {
            if (InputValidator.checkWeight(weight) != InputValidator.Result.VALID
                    || InputValidator.checkEntryDate(date, LocalDate.now()) != InputValidator.Result.VALID) {
                throw new IllegalArgumentException("Weigh-in breaks the input rules");
            }
            return weightDao.saveEntry(userId, entryId, replacedId, date,
                    InputValidator.roundWeight(weight));
        }, callback);
    }

    @Override
    public void deleteEntry(long userId, long entryId, RepositoryCallback<Boolean> callback) {
        run(() -> weightDao.deleteEntry(userId, entryId), callback);
    }

    @Override
    public void restoreEntry(long userId, WeightEntry entry, RepositoryCallback<Boolean> callback) {
        run(() -> weightDao.restoreEntry(userId, entry), callback);
    }
}
