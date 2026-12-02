/*
 * File:        WeightTrendTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: Unit tests for WeightTrend: the 7-day average, the 28-day trend line, and the
 *              projected goal date.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.zybooks.randall_matthew_scalable.WeightTrend.Projection;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests WeightTrend against weigh-ins whose answers can be worked out by hand: straight lines
 * with a known slope, gaps of missed days, and goals in both directions. The last test runs it
 * over the ten-year data set to check it gives a sensible answer on realistic, noisy data.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class WeightTrendTest {

    private static final LocalDate LAST_DAY = LocalDate.of(2026, 11, 18);

    /**
     * Builds weigh-ins on a straight line ending on LAST_DAY.
     *
     * @param days         how many days the line covers, counting LAST_DAY as day 0; with every
     *                     above 1 the newest weigh-in can fall a day or more before LAST_DAY
     * @param endWeight    the weight on LAST_DAY
     * @param poundsPerDay the change per day, negative when losing
     * @param every        log one weigh-in every this many days
     */
    private static List<WeightEntry> line(int days, float endWeight, float poundsPerDay, int every) {
        List<WeightEntry> entries = new ArrayList<>();
        long id = 1;
        for (int back = days - 1; back >= 0; back -= every) {
            entries.add(new WeightEntry(id++, LAST_DAY.minusDays(back),
                    endWeight - back * poundsPerDay));
        }
        return entries;
    }

    private static WeightTrend trend(List<WeightEntry> entries, GoalWeight goal) {
        return WeightTrend.of(WeightHistory.of(entries), goal);
    }

    /** A goal set when the user weighed startWeight. */
    private static GoalWeight goal(float goal, float startWeight) {
        return GoalWeight.startingFrom(goal, startWeight);
    }

    @Test
    public void noWeighInsHasNothingToShow() {
        assertSame(WeightTrend.NONE, trend(new ArrayList<>(), null));
        assertNull(WeightTrend.NONE.getSevenDayAverage());
        assertNull(WeightTrend.NONE.getWeeklyRate());
    }

    @Test
    public void averageUsesOnlyTheLastSevenDays() {
        List<WeightEntry> entries = new ArrayList<>();
        entries.add(new WeightEntry(1, LAST_DAY.minusDays(7), 250f)); // one day too old
        entries.add(new WeightEntry(2, LAST_DAY.minusDays(6), 200f));
        entries.add(new WeightEntry(3, LAST_DAY.minusDays(3), 201f));
        entries.add(new WeightEntry(4, LAST_DAY, 202f));
        assertEquals(201f, trend(entries, null).getSevenDayAverage(), 0.001f);
    }

    @Test
    public void averageNeedsThreeWeighIns() {
        List<WeightEntry> entries = new ArrayList<>();
        entries.add(new WeightEntry(1, LAST_DAY.minusDays(1), 200f));
        entries.add(new WeightEntry(2, LAST_DAY, 201f));
        assertNull(trend(entries, null).getSevenDayAverage());
    }

    @Test
    public void trendNeedsFourteenWeighInsAndSaysHowManyMore() {
        // Every other day for 26 days is 13 weigh-ins, one short.
        WeightTrend t = trend(line(26, 200f, -0.2f, 2), goal(190f, 203f));
        assertEquals(Projection.NOT_ENOUGH_DATA, t.getProjection());
        assertNull(t.getWeeklyRate());
        assertEquals(1, t.getEntriesNeeded());
        assertNotNull(t.getSevenDayAverage());
    }

    @Test
    public void straightLineGivesItsExactRateAndGoalDate() {
        // Losing 0.2 lb a day for 28 days, ending at 200.0. At that pace 190.0 is 50 days out.
        WeightTrend t = trend(line(28, 200f, -0.2f, 1), goal(190f, 205.4f));
        assertEquals(-1.4f, t.getWeeklyRate(), 0.001f);
        assertEquals(Projection.ON_PACE, t.getProjection());
        assertEquals(LAST_DAY.plusDays(50), t.getProjectedDate());
    }

    @Test
    public void missedDaysCountAsTimeNotAsSteps() {
        // The same line logged only every second day: 14 weigh-ins, two days apart. Fitting by
        // position in the list would double the slope; fitting by date keeps it at 0.2 lb a day.
        List<WeightEntry> everyOtherDay = line(28, 200f, -0.2f, 2);
        assertEquals(14, everyOtherDay.size());
        assertEquals(-1.4f, trend(everyOtherDay, null).getWeeklyRate(), 0.001f);
    }

    @Test
    public void onlyTheLastTwentyEightDaysShapeTheLine() {
        // Gaining hard two months ago, then losing 0.1 lb a day for the last 28 days.
        List<WeightEntry> entries = new ArrayList<>();
        long id = 100;
        for (int back = 60; back >= 28; back--) {
            entries.add(new WeightEntry(id++, LAST_DAY.minusDays(back), 150f + (60 - back)));
        }
        entries.addAll(line(28, 200f, -0.1f, 1));
        assertEquals(-0.7f, trend(entries, null).getWeeklyRate(), 0.001f);
    }

    @Test
    public void gainingTowardAHigherGoalIsOnPace() {
        // Gaining 0.1 lb a day toward 160.0 from 150.0: 100 days out.
        WeightTrend t = trend(line(28, 150f, 0.1f, 1), goal(160f, 147.3f));
        assertEquals(0.7f, t.getWeeklyRate(), 0.001f);
        assertEquals(Projection.ON_PACE, t.getProjection());
        assertEquals(LAST_DAY.plusDays(100), t.getProjectedDate());
    }

    @Test
    public void movingTheWrongWayHasNoDate() {
        WeightTrend t = trend(line(28, 200f, 0.2f, 1), goal(190f, 195f));
        assertEquals(Projection.HEADING_AWAY, t.getProjection());
        assertNull(t.getProjectedDate());
    }

    @Test
    public void aFlatTrendIsSteady() {
        WeightTrend t = trend(line(28, 200f, 0f, 1), goal(190f, 200f));
        assertEquals(Projection.STEADY, t.getProjection());
        assertEquals(0f, t.getWeeklyRate(), 0.001f);
    }

    @Test
    public void aGoalYearsAwayIsNotGivenADate() {
        // 0.02 lb a day is 0.14 lb a week; 40 lb at that pace is about 5½ years.
        WeightTrend t = trend(line(28, 200f, -0.02f, 1), goal(160f, 201f));
        assertEquals(Projection.TOO_FAR, t.getProjection());
        assertNull(t.getProjectedDate());
    }

    @Test
    public void aReachedGoalIsReportedAsReached() {
        WeightTrend t = trend(line(28, 189f, -0.2f, 1), goal(190f, 195f));
        assertEquals(Projection.REACHED, t.getProjection());
    }

    @Test
    public void noGoalStillShowsTheRate() {
        WeightTrend t = trend(line(28, 200f, -0.2f, 1), null);
        assertEquals(Projection.NO_GOAL, t.getProjection());
        assertEquals(-1.4f, t.getWeeklyRate(), 0.001f);
    }

    @Test
    public void aLineAlreadyPastTheGoalProjectsTheNextDay() {
        // The line ends at 189.5, under the 190.0 goal, but the last weigh-in was a heavy 190.6.
        List<WeightEntry> entries = line(27, 189.5f + 0.2f, -0.2f, 1);
        List<WeightEntry> shifted = new ArrayList<>();
        for (WeightEntry e : entries) {
            shifted.add(new WeightEntry(e.getId(), e.getDate().minusDays(1), e.getWeight()));
        }
        shifted.add(new WeightEntry(99, LAST_DAY, 190.6f));
        WeightTrend t = trend(shifted, goal(190f, 196f));
        assertEquals(Projection.ON_PACE, t.getProjection());
        assertEquals(LAST_DAY.plusDays(1), t.getProjectedDate());
    }

    @Test
    public void tenYearDataSetGivesASensibleTrend() throws Exception {
        List<WeightEntry> entries = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getClass().getClassLoader().getResourceAsStream("weigh_ins_ten_years.csv"),
                StandardCharsets.UTF_8))) {
            reader.readLine();
            String row;
            while ((row = reader.readLine()) != null) {
                String[] p = row.split(",");
                entries.add(new WeightEntry(Long.parseLong(p[0]), LocalDate.parse(p[1]),
                        Float.parseFloat(p[2])));
            }
        }
        WeightTrend t = trend(entries, goal(185f, 238f));
        // Real weigh-ins bounce around, so this checks the answer is in a believable range
        // rather than an exact value.
        assertNotNull(t.getSevenDayAverage());
        assertTrue(Math.abs(t.getSevenDayAverage() - 193.5f) < 3f);
        assertNotNull(t.getWeeklyRate());
        assertTrue(Math.abs(t.getWeeklyRate()) < 3f);
    }
}
