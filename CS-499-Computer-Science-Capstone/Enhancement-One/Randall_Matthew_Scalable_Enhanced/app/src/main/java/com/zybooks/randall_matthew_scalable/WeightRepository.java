/*
 * File:        WeightRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: What the weigh-in screen can ask of the weigh-in data. SqliteWeightRepository is
 *              the version backed by the real database.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;
import java.util.List;

/**
 * Weigh-in operations for the weigh-in screen.
 *
 * Every method returns right away and reports through its callback once the work is done. The
 * app uses {@link SqliteWeightRepository}, and the unit tests use a fake that keeps entries in a
 * list, so the screen's logic can be tested without a database.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public interface WeightRepository {

    /** Marks an entry ID as "none," for a new weigh-in or when nothing is being replaced. */
    long NO_ENTRY = -1L;

    /**
     * Loads all of a user's weigh-ins.
     *
     * @param userId   the signed-in user
     * @param callback receives the entries, newest first; empty if there are none
     */
    void loadEntries(long userId, RepositoryCallback<List<WeightEntry>> callback);

    /**
     * Adds a weigh-in or changes an existing one, optionally replacing another entry that
     * already has the chosen date. All of it happens together or not at all.
     *
     * @param userId     the signed-in user
     * @param entryId    the entry being edited, or NO_ENTRY for a new weigh-in
     * @param replacedId an entry on the same date to remove, or NO_ENTRY
     * @param date       the weigh-in date
     * @param weight     the weight in pounds
     * @param callback   receives true if the save worked
     */
    void saveEntry(long userId, long entryId, long replacedId, LocalDate date, float weight,
                   RepositoryCallback<Boolean> callback);

    /**
     * Removes a weigh-in.
     *
     * @param userId   the signed-in user
     * @param entryId  the weigh-in to remove
     * @param callback receives true if it was removed
     */
    void deleteEntry(long userId, long entryId, RepositoryCallback<Boolean> callback);

    /**
     * Puts back a weigh-in that was just deleted, with its original ID, for the Undo button.
     *
     * @param userId   the signed-in user
     * @param entry    the deleted weigh-in
     * @param callback receives true if it was put back, false if its date was taken meanwhile
     */
    void restoreEntry(long userId, WeightEntry entry, RepositoryCallback<Boolean> callback);
}
