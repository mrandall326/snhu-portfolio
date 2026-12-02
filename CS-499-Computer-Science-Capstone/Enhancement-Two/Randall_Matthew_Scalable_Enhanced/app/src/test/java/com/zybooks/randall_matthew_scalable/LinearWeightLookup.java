/*
 * File:        LinearWeightLookup.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: The original list-scanning lookups from WeightLogViewModel, kept here so the
 *              benchmark can time them against WeightHistory.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;
import java.util.List;

/**
 * The two lookups WeightLogViewModel used before WeightHistory replaced them.
 *
 * The loops below are copied from the version of WeightLogViewModel submitted for Enhancement
 * One. The ViewModel kept its weigh-ins as a list sorted newest first, and both methods walk
 * that list from the front until they find a match. When there is no match, which is the usual
 * case when the user adds a weigh-in for a new day, the loop reads every entry before giving up.
 *
 * The class exists only so LookupBenchmarkTest has the old behavior to measure against. The app
 * itself no longer uses it.
 *
 * @author Matthew Randall
 * @version 1.0
 */
final class LinearWeightLookup {

    private final List<WeightEntry> currentEntries;

    /** @param newestFirst the weigh-ins in the order the ViewModel used to hold them */
    LinearWeightLookup(List<WeightEntry> newestFirst) {
        this.currentEntries = newestFirst;
    }

    /**
     * @param id an entry ID
     * @return the loaded weigh-in with that ID, or null
     */
    WeightEntry findById(long id) {
        for (WeightEntry entry : currentEntries) {
            if (entry.getId() == id) {
                return entry;
            }
        }
        return null;
    }

    /**
     * @param date a weigh-in date
     * @return the loaded weigh-in on that date, or null
     */
    WeightEntry findByDate(LocalDate date) {
        for (WeightEntry entry : currentEntries) {
            if (entry.getDate().equals(date)) {
                return entry;
            }
        }
        return null;
    }
}
