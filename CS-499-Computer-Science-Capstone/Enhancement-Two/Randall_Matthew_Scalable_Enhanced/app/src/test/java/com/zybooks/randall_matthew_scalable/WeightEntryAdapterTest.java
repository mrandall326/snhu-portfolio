/*
 * File:        WeightEntryAdapterTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: Unit tests for the grid's rows and the DiffUtil rules that decide which rows
 *              are redrawn.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListUpdateCallback;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Tests WeightEntryAdapter's Row list and its DiffUtil callback.
 *
 * Each test runs DiffUtil on an old and a new list, the same way ListAdapter does, and counts
 * what it reports. That shows exactly which rows the grid would redraw for an add, an edit, and
 * a delete, where notifyDataSetChanged used to redraw all of them.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class WeightEntryAdapterTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 1);

    /** Counts the updates DiffUtil reports. */
    private static final class Counts implements ListUpdateCallback {
        int inserted;
        int removed;
        int moved;
        final List<Integer> changedPositions = new ArrayList<>();

        @Override
        public void onInserted(int position, int count) {
            inserted += count;
        }

        @Override
        public void onRemoved(int position, int count) {
            removed += count;
        }

        @Override
        public void onMoved(int fromPosition, int toPosition) {
            moved++;
        }

        @Override
        public void onChanged(int position, int count, @Nullable Object payload) {
            for (int i = 0; i < count; i++) {
                changedPositions.add(position + i);
            }
        }
    }

    private static WeightEntry entry(long id, int dayOffset, float weight) {
        return new WeightEntry(id, DAY.plusDays(dayOffset), weight);
    }

    /** Runs DiffUtil the way ListAdapter does and returns what it reported. */
    private static Counts diff(List<WeightEntry> before, List<WeightEntry> after) {
        List<WeightEntryAdapter.Row> oldRows = WeightEntryAdapter.toRows(before);
        List<WeightEntryAdapter.Row> newRows = WeightEntryAdapter.toRows(after);
        DiffUtil.DiffResult result = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldRows.size();
            }

            @Override
            public int getNewListSize() {
                return newRows.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return WeightEntryAdapter.DIFF.areItemsTheSame(
                        oldRows.get(oldPosition), newRows.get(newPosition));
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return WeightEntryAdapter.DIFF.areContentsTheSame(
                        oldRows.get(oldPosition), newRows.get(newPosition));
            }
        });
        Counts counts = new Counts();
        result.dispatchUpdatesTo(counts);
        // DiffUtil reports from the bottom of the list up, so put the positions in order.
        Collections.sort(counts.changedPositions);
        return counts;
    }

    // Four weigh-ins, newest first, as the ViewModel publishes them.
    private final WeightEntry d3 = entry(4, 3, 197f);
    private final WeightEntry d2 = entry(3, 2, 198f);
    private final WeightEntry d1 = entry(2, 1, 199f);
    private final WeightEntry d0 = entry(1, 0, 200f);
    private final List<WeightEntry> fourDays = Arrays.asList(d3, d2, d1, d0);

    @Test
    public void eachRowCarriesTheWeightBeforeIt() {
        List<WeightEntryAdapter.Row> rows = WeightEntryAdapter.toRows(fourDays);
        assertEquals(4, rows.size());
        assertSame(d3, rows.get(0).getEntry());
        assertEquals(198f, rows.get(0).getPreviousWeight(), 0.001f);
        assertEquals(200f, rows.get(2).getPreviousWeight(), 0.001f);
        assertNull(rows.get(3).getPreviousWeight());
    }

    @Test
    public void theSameListRedrawsNothing() {
        Counts counts = diff(fourDays, new ArrayList<>(fourDays));
        assertEquals(0, counts.inserted + counts.removed + counts.moved);
        assertEquals(0, counts.changedPositions.size());
    }

    @Test
    public void addingTodayInsertsOneRowAndRedrawsNoOthers() {
        WeightEntry today = entry(5, 4, 196f);
        Counts counts = diff(fourDays, Arrays.asList(today, d3, d2, d1, d0));
        assertEquals(1, counts.inserted);
        assertEquals(0, counts.changedPositions.size());
    }

    @Test
    public void editingAWeightRedrawsThatRowAndTheOneAboveIt() {
        // Changing day 1 changes its own row and the change arrow on day 2's row.
        WeightEntry edited = entry(2, 1, 201f);
        Counts counts = diff(fourDays, Arrays.asList(d3, d2, edited, d0));
        assertEquals(0, counts.inserted + counts.removed + counts.moved);
        assertEquals(Arrays.asList(1, 2), counts.changedPositions);
    }

    @Test
    public void deletingARowRemovesItAndRedrawsTheOneAboveIt() {
        // With day 1 gone, day 2's change is now measured against day 0.
        Counts counts = diff(fourDays, Arrays.asList(d3, d2, d0));
        assertEquals(1, counts.removed);
        assertEquals(Arrays.asList(1), counts.changedPositions);
    }

    @Test
    public void addingAnOlderDayOnlyTouchesItsNeighbor() {
        // A weigh-in typed in late, older than every other one, so it gets the highest ID but
        // goes at the bottom of the grid.
        WeightEntry forgotten = new WeightEntry(9, DAY.minusDays(1), 201f);
        Counts counts = diff(fourDays, Arrays.asList(d3, d2, d1, d0, forgotten));
        assertEquals(1, counts.inserted);
        // Day 0 used to be the first weigh-in and is now measured against the new one.
        assertEquals(Arrays.asList(3), counts.changedPositions);
    }
}
