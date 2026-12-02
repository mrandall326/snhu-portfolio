/*
 * File:        WeightHistoryTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 18, 2026
 * Version:     1.0
 *
 * Description: Unit tests for WeightHistory, the date and ID indexes over a user's weigh-ins.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Tests that WeightHistory finds entries by ID and by date, keeps them in date order, reads
 * ranges of days correctly, and keeps its two indexes in agreement.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class WeightHistoryTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 1);

    private static WeightEntry entry(long id, int dayOffset, float weight) {
        return new WeightEntry(id, DAY.plusDays(dayOffset), weight);
    }

    @Test
    public void emptyHistoryHasNothingToFind() {
        WeightHistory history = WeightHistory.of(Collections.emptyList());
        assertTrue(history.isEmpty());
        assertEquals(0, history.size());
        assertNull(history.latest());
        assertNull(history.findById(1L));
        assertNull(history.findByDate(DAY));
        assertTrue(history.newestFirst().isEmpty());
    }

    @Test
    public void nullListGivesEmptyHistory() {
        assertSame(WeightHistory.EMPTY, WeightHistory.of(null));
    }

    @Test
    public void findsEntriesByIdAndByDate() {
        WeightEntry a = entry(10L, 0, 200f);
        WeightEntry b = entry(11L, 1, 199.4f);
        WeightEntry c = entry(12L, 2, 198.8f);
        WeightHistory history = WeightHistory.of(Arrays.asList(a, b, c));

        assertSame(b, history.findById(11L));
        assertSame(c, history.findByDate(DAY.plusDays(2)));
        assertNull(history.findById(99L));
        assertNull(history.findByDate(DAY.plusDays(5)));
        assertNull(history.findByDate(null));
    }

    @Test
    public void ordersNewestFirstNoMatterHowTheListArrives() {
        WeightEntry oldest = entry(1L, 0, 200f);
        WeightEntry middle = entry(2L, 3, 199f);
        WeightEntry newest = entry(3L, 7, 198f);
        WeightHistory history = WeightHistory.of(Arrays.asList(middle, newest, oldest));

        assertEquals(Arrays.asList(newest, middle, oldest), history.newestFirst());
        assertSame(newest, history.latest());
    }

    @Test
    public void betweenIncludesBothEndsOldestFirst() {
        List<WeightEntry> entries = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            entries.add(entry(i + 1, i, 200f - i));
        }
        WeightHistory history = WeightHistory.of(entries);

        List<WeightEntry> week = history.between(DAY.plusDays(2), DAY.plusDays(8));
        assertEquals(7, week.size());
        assertEquals(DAY.plusDays(2), week.get(0).getDate());
        assertEquals(DAY.plusDays(8), week.get(6).getDate());
    }

    @Test
    public void betweenSkipsMissingDays() {
        WeightHistory history = WeightHistory.of(Arrays.asList(
                entry(1L, 0, 200f), entry(2L, 4, 199f), entry(3L, 9, 198f)));
        assertEquals(1, history.between(DAY.plusDays(1), DAY.plusDays(8)).size());
    }

    @Test
    public void betweenWithBackwardRangeIsEmpty() {
        WeightHistory history = WeightHistory.of(Arrays.asList(entry(1L, 0, 200f), entry(2L, 1, 199f)));
        assertTrue(history.between(DAY.plusDays(1), DAY).isEmpty());
        assertTrue(history.between(null, DAY).isEmpty());
    }

    @Test
    public void sameDayKeepsTheNewerSaveInBothIndexes() {
        WeightEntry older = entry(5L, 0, 201f);
        WeightEntry newer = entry(8L, 0, 200.2f);

        // Try both orders, since the database can hand them back either way.
        for (List<WeightEntry> list : Arrays.asList(Arrays.asList(older, newer),
                Arrays.asList(newer, older))) {
            WeightHistory history = WeightHistory.of(list);
            assertEquals(1, history.size());
            assertSame(newer, history.findByDate(DAY));
            assertSame(newer, history.findById(8L));
            assertNull(history.findById(5L));
        }
    }

    @Test
    public void returnedListsCannotChangeTheHistory() {
        WeightHistory history = WeightHistory.of(Arrays.asList(entry(1L, 0, 200f)));
        try {
            history.newestFirst().clear();
        } catch (UnsupportedOperationException expected) {
            // The grid's list is read-only, which is what this test expects.
        }
        history.between(DAY, DAY).clear();
        assertEquals(1, history.size());
        assertEquals(1, history.newestFirst().size());
    }

    @Test
    public void indexesAgreeOnALargeShuffledHistory() {
        // Five years of daily weigh-ins, loaded in random order.
        int days = 5 * 365;
        List<WeightEntry> entries = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            entries.add(entry(1000L + i, i, 150f + (i % 40)));
        }
        Collections.shuffle(entries, new Random(499));
        WeightHistory history = WeightHistory.of(entries);

        assertEquals(days, history.size());
        assertEquals(DAY.plusDays(days - 1), history.latest().getDate());
        for (WeightEntry e : entries) {
            assertSame(e, history.findById(e.getId()));
            assertSame(e, history.findByDate(e.getDate()));
        }
        List<WeightEntry> ordered = history.newestFirst();
        for (int i = 1; i < ordered.size(); i++) {
            assertTrue(ordered.get(i - 1).getDate().isAfter(ordered.get(i).getDate()));
        }
        assertFalse(history.isEmpty());
    }
}
