/*
 * File:        WeightHistory.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 18, 2026
 * Version:     1.0
 *
 * Description: Holds one user's weigh-ins indexed two ways, by date and by ID, so the app can
 *              look an entry up without scanning the whole list.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * A user's weigh-ins, kept in two indexes that always hold the same entries.
 *
 * Before this class, WeightLogViewModel kept the weigh-ins as a plain list and found an entry by
 * walking that list from the start until it hit a match. That happened every time the user saved
 * or edited a weigh-in, once to find the entry being edited and again to check whether the chosen
 * day already had one. Each search costs O(n), so the work grows with every day the user logs.
 *
 * This class keeps the same entries in two structures, each picked for the question it answers:
 * <ul>
 *   <li>A {@link TreeMap} keyed by date. It is a red-black tree, so finding a date costs
 *       O(log n), and because it keeps its keys in order, the newest entry and any range of days
 *       can be read without sorting. The moving average and trend line use those ranges.</li>
 *   <li>A {@link HashMap} keyed by ID. The edit dialog only knows an entry's ID, and a hash table
 *       finds it in O(1) time on average.</li>
 * </ul>
 *
 * Holding every entry twice costs extra memory, but the maps store references to the same
 * WeightEntry objects rather than copies, so the extra cost is two small map nodes per entry.
 * For a user with years of daily weigh-ins, that is still only a few thousand entries.
 *
 * A WeightHistory never changes after it is built. The ViewModel builds a new one each time it
 * reloads from the database, which matches how WeightEntry already works and means the background
 * thread and the main thread can share one safely without locking.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class WeightHistory {

    /** A history with no weigh-ins, used before the first load finishes. */
    public static final WeightHistory EMPTY = new WeightHistory(new TreeMap<>(), new HashMap<>());

    private final NavigableMap<LocalDate, WeightEntry> byDate;
    private final Map<Long, WeightEntry> byId;

    /**
     * The entries newest first, built once here so the grid can be handed the same list every
     * time without building it again.
     */
    private final List<WeightEntry> newestFirst;

    /** Use of() instead of calling this directly. */
    private WeightHistory(NavigableMap<LocalDate, WeightEntry> byDate, Map<Long, WeightEntry> byId) {
        this.byDate = Collections.unmodifiableNavigableMap(byDate);
        this.byId = Collections.unmodifiableMap(byId);
        this.newestFirst = Collections.unmodifiableList(new ArrayList<>(byDate.descendingMap().values()));
    }

    /**
     * Builds a history from the weigh-ins loaded from the database. The list can be in any order.
     * Building costs O(n log n), and it happens once per reload rather than once per lookup.
     *
     * Scalable keeps one weigh-in per day, and the database enforces that when it saves. If two
     * entries for the same day still reach this method, the one with the higher ID is kept, since
     * it is the one saved most recently, and the other is left out of both indexes so they stay
     * in agreement.
     *
     * @param entries the weigh-ins to index, or null for none
     * @return a history holding those entries
     */
    public static WeightHistory of(List<WeightEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return EMPTY;
        }
        NavigableMap<LocalDate, WeightEntry> byDate = new TreeMap<>();
        Map<Long, WeightEntry> byId = new HashMap<>(entries.size() * 2);
        for (WeightEntry entry : entries) {
            WeightEntry sameDay = byDate.get(entry.getDate());
            if (sameDay != null) {
                if (sameDay.getId() > entry.getId()) {
                    continue;
                }
                byId.remove(sameDay.getId());
            }
            byDate.put(entry.getDate(), entry);
            byId.put(entry.getId(), entry);
        }
        return new WeightHistory(byDate, byId);
    }

    /**
     * Finds a weigh-in by its ID in O(1) time on average.
     *
     * @param id an entry ID
     * @return the weigh-in with that ID, or null if there isn't one
     */
    public WeightEntry findById(long id) {
        return byId.get(id);
    }

    /**
     * Finds the weigh-in recorded on a given day in O(log n) time.
     *
     * @param date a weigh-in date
     * @return the weigh-in on that date, or null if there isn't one
     */
    public WeightEntry findByDate(LocalDate date) {
        return date == null ? null : byDate.get(date);
    }

    /** @return the newest weigh-in, or null if there are none */
    public WeightEntry latest() {
        Map.Entry<LocalDate, WeightEntry> last = byDate.lastEntry();
        return last != null ? last.getValue() : null;
    }

    /** @return the weigh-ins newest first, the order the grid shows them in */
    public List<WeightEntry> newestFirst() {
        return newestFirst;
    }

    /**
     * Returns the weigh-ins from one day through another, oldest first. The tree finds the start
     * of the range in O(log n) time and then reads only the entries inside it, so a 28-day window
     * costs the same whether the user has one month of history or five years.
     *
     * @param from the first day to include
     * @param to   the last day to include
     * @return the weigh-ins in that range, oldest first, or an empty list if from is after to
     */
    public List<WeightEntry> between(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            return Collections.emptyList();
        }
        return new ArrayList<>(byDate.subMap(from, true, to, true).values());
    }

    /** @return how many weigh-ins there are */
    public int size() {
        return byDate.size();
    }

    /** @return true if there are no weigh-ins */
    public boolean isEmpty() {
        return byDate.isEmpty();
    }
}
