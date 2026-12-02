/*
 * File:        WeightTrend.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: Works out the 7-day average, the weekly rate of change from a 28-day trend line,
 *              and the date the user is on pace to reach their goal.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;
import java.util.List;

/**
 * The trend shown on the summary card, built from a user's weigh-ins and goal.
 *
 * A single weigh-in says very little, because body weight moves a pound or two from day to day
 * with water and food. The summary card used to compare the goal against the latest weigh-in
 * only, so one heavy morning could make it look like a week of progress was lost. This class
 * gives the card three steadier numbers:
 * <ul>
 *   <li><b>7-day average.</b> The mean of the weigh-ins from the last seven days. It needs at
 *       least three, so a week with one weigh-in doesn't pass a single reading off as an
 *       average.</li>
 *   <li><b>Weekly rate.</b> The slope of a least-squares line fitted through the last 28 days,
 *       multiplied by seven. Least squares picks the straight line that keeps the total of the
 *       squared distances from each weigh-in to the line as small as possible, so one unusual
 *       day pulls the line far less than it would move a simple first-to-last comparison. It
 *       needs at least 14 weigh-ins in those 28 days, so the line rests on enough points to mean
 *       something.</li>
 *   <li><b>Projected goal date.</b> Where that line crosses the goal weight, if it is heading
 *       toward the goal at all, and if that day is within two years.</li>
 * </ul>
 *
 * The line is fitted against the real date of each weigh-in, not its position in the list. A
 * user who skips a few days still gets the right slope, since a gap of three days counts as
 * three days rather than one.
 *
 * Both windows end on the newest weigh-in rather than on today, so a user who hasn't logged in a
 * few days still sees the trend from their last four weeks of data instead of nothing.
 *
 * The windows are read with {@link WeightHistory#between}, which finds the start of the range in
 * the date tree in O(log n) time and then reads only the entries inside it. Working out the trend
 * therefore costs O(log n + k), where k is at most 28, so it takes about the same time for a
 * user with five years of weigh-ins as for one with five weeks.
 *
 * A WeightTrend never changes after it is built, the same as WeightHistory and GoalSummary.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class WeightTrend {

    /** Days in the moving average, counting the newest weigh-in's day. */
    static final int AVERAGE_DAYS = 7;
    /** Fewest weigh-ins in the last seven days needed to show an average. */
    static final int MIN_AVERAGE_ENTRIES = 3;
    /** Days in the trend line, counting the newest weigh-in's day. */
    static final int TREND_DAYS = 28;
    /** Fewest weigh-ins in the last 28 days needed to fit a trend line. */
    static final int MIN_TREND_ENTRIES = 14;
    /** A rate smaller than this, in pounds a week, counts as holding steady. */
    static final float STEADY_POUNDS_PER_WEEK = 0.1f;
    /** Projections further out than this many days are reported as too far to estimate. */
    static final int MAX_PROJECTION_DAYS = 730;

    /** What the card can say about reaching the goal. */
    public enum Projection {
        /** Fewer than 14 weigh-ins in the last 28 days, so there is no trend line yet. */
        NOT_ENOUGH_DATA,
        /** There is a trend, but no goal to project toward. */
        NO_GOAL,
        /** The newest weigh-in has already reached the goal. */
        REACHED,
        /** The trend is heading toward the goal and gives a date. */
        ON_PACE,
        /** The trend is heading away from the goal. */
        HEADING_AWAY,
        /** The trend is too flat to say when the goal would be reached. */
        STEADY,
        /** The trend is heading toward the goal, but more than two years out. */
        TOO_FAR
    }

    /** A trend with nothing to show, used before the first load finishes. */
    public static final WeightTrend NONE =
            new WeightTrend(null, null, Projection.NOT_ENOUGH_DATA, null, MIN_TREND_ENTRIES);

    private final Float sevenDayAverage;
    private final Float weeklyRate;
    private final Projection projection;
    private final LocalDate projectedDate;
    private final int entriesNeeded;

    /** Use of() instead of calling this directly. */
    private WeightTrend(Float sevenDayAverage, Float weeklyRate, Projection projection,
                        LocalDate projectedDate, int entriesNeeded) {
        this.sevenDayAverage = sevenDayAverage;
        this.weeklyRate = weeklyRate;
        this.projection = projection;
        this.projectedDate = projectedDate;
        this.entriesNeeded = entriesNeeded;
    }

    /**
     * Works out the trend from a user's weigh-ins and goal.
     *
     * @param history the user's weigh-ins
     * @param goal    the user's goal, or null if none is set
     * @return the trend, which may have nothing to show if there are too few weigh-ins
     */
    public static WeightTrend of(WeightHistory history, GoalWeight goal) {
        WeightEntry latest = history.latest();
        if (latest == null) {
            return NONE;
        }
        LocalDate newestDay = latest.getDate();

        List<WeightEntry> week = history.between(newestDay.minusDays(AVERAGE_DAYS - 1), newestDay);
        Float average = week.size() >= MIN_AVERAGE_ENTRIES
                ? InputValidator.roundWeight((float) mean(week)) : null;

        List<WeightEntry> month = history.between(newestDay.minusDays(TREND_DAYS - 1), newestDay);
        if (month.size() < MIN_TREND_ENTRIES) {
            return new WeightTrend(average, null, Projection.NOT_ENOUGH_DATA, null,
                    MIN_TREND_ENTRIES - month.size());
        }

        Line line = Line.fit(month);
        float weeklyRate = (float) (line.slope * 7);

        if (goal == null) {
            return new WeightTrend(average, weeklyRate, Projection.NO_GOAL, null, 0);
        }
        if (goal.hasStart() && goal.isReachedBy(latest.getWeight())) {
            return new WeightTrend(average, weeklyRate, Projection.REACHED, null, 0);
        }
        if (Math.abs(weeklyRate) < STEADY_POUNDS_PER_WEEK) {
            return new WeightTrend(average, weeklyRate, Projection.STEADY, null, 0);
        }

        // The goal says which way the user wants to go. A goal saved before any weigh-ins has
        // no direction yet, so it is worked out from where the goal sits against the newest
        // weigh-in.
        boolean wantsDown = goal.hasStart()
                ? goal.isWorkingDown() : goal.getGoal() < latest.getWeight();
        if (wantsDown != (line.slope < 0)) {
            return new WeightTrend(average, weeklyRate, Projection.HEADING_AWAY, null, 0);
        }

        // Where the line says the user is now, and how many days until it meets the goal. The
        // line is used rather than the newest weigh-in so one unusual morning doesn't move the
        // date. The result is below zero when the line has already crossed the goal but the
        // newest weigh-in hasn't, which is handled below.
        double daysToGoal = (goal.getGoal() - line.valueAt(newestDay)) / line.slope;
        if (daysToGoal > MAX_PROJECTION_DAYS) {
            return new WeightTrend(average, weeklyRate, Projection.TOO_FAR, null, 0);
        }
        // Rounded to the nearest day, since the weights are only recorded to a tenth of a pound.
        // The newest weigh-in hasn't reached the goal yet, so the earliest date shown is the day
        // after it, even when the line has already crossed the goal.
        long days = Math.max(1, Math.round(daysToGoal));
        return new WeightTrend(average, weeklyRate, Projection.ON_PACE,
                newestDay.plusDays(days), 0);
    }

    /** @return the mean weight of the given weigh-ins */
    private static double mean(List<WeightEntry> entries) {
        double total = 0;
        for (WeightEntry entry : entries) {
            total += entry.getWeight();
        }
        return total / entries.size();
    }

    /** A straight line through weigh-ins, weight = slope × day + intercept. */
    static final class Line {
        /** Pounds per day. */
        final double slope;
        /** The average day of the points, as an epoch day. */
        private final double meanDay;
        /** The average weight of the points, which the line always passes through. */
        private final double meanWeight;

        private Line(double slope, double meanDay, double meanWeight) {
            this.slope = slope;
            this.meanDay = meanDay;
            this.meanWeight = meanWeight;
        }

        /**
         * Fits the least-squares line through the weigh-ins in one pass to find the averages and
         * a second pass to add up the products, so it costs O(k) for k weigh-ins.
         *
         * The slope is the sum of (day − average day) × (weight − average weight), divided by the
         * sum of (day − average day)². Measuring each day from the average day, instead of using
         * the raw epoch day, keeps the numbers small, so no precision is lost to rounding when
         * squaring values in the tens of thousands.
         *
         * @param entries at least two weigh-ins on different days
         * @return the fitted line
         */
        static Line fit(List<WeightEntry> entries) {
            double meanDay = 0;
            double meanWeight = 0;
            for (WeightEntry entry : entries) {
                meanDay += entry.getDate().toEpochDay();
                meanWeight += entry.getWeight();
            }
            meanDay /= entries.size();
            meanWeight /= entries.size();

            double sumProducts = 0;
            double sumSquares = 0;
            for (WeightEntry entry : entries) {
                double dayOffset = entry.getDate().toEpochDay() - meanDay;
                sumProducts += dayOffset * (entry.getWeight() - meanWeight);
                sumSquares += dayOffset * dayOffset;
            }
            // WeightHistory holds one weigh-in per day, so two or more entries always span at
            // least two days and sumSquares is above zero. The check is only a safeguard.
            double slope = sumSquares == 0 ? 0 : sumProducts / sumSquares;
            return new Line(slope, meanDay, meanWeight);
        }

        /**
         * @param day a date
         * @return the weight the line gives for that date
         */
        double valueAt(LocalDate day) {
            return meanWeight + slope * (day.toEpochDay() - meanDay);
        }
    }

    /** @return the average of the last seven days, or null if there are fewer than three weigh-ins */
    public Float getSevenDayAverage() {
        return sevenDayAverage;
    }

    /**
     * @return pounds per week from the 28-day trend line, negative when losing, or null if there
     *         are fewer than 14 weigh-ins in that window
     */
    public Float getWeeklyRate() {
        return weeklyRate;
    }

    /** @return what the card can say about reaching the goal */
    public Projection getProjection() {
        return projection;
    }

    /** @return the date the trend reaches the goal, or null unless the projection is ON_PACE */
    public LocalDate getProjectedDate() {
        return projectedDate;
    }

    /** @return how many more weigh-ins in the last 28 days are needed before a trend appears */
    public int getEntriesNeeded() {
        return entriesNeeded;
    }
}
