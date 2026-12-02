/*
 * File:        LookupBenchmarkTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: Times the original linear lookups against WeightHistory on a large weigh-in data
 *              set, and checks that both return the same entries.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Measures how long one lookup takes before and after Enhancement Two, at several history sizes.
 *
 * The data comes from weigh_ins_ten_years.csv, ten years of one user's daily weigh-ins made by
 * tools/generate_weigh_ins.py (3,296 entries, with missed days, vacations, and some entries typed
 * in late). The smaller sizes use the newest part of that history. The largest size repeats the
 * ten years ten times, moved forward in time, as a stress test well past what one person would
 * log.
 *
 * At each size the test times four kinds of lookup, the ones WeightLogViewModel makes when the
 * user saves:
 * <ul>
 *   <li>Find by ID, for the entry being edited.</li>
 *   <li>Find by date where the day already has a weigh-in, which triggers the replace prompt.</li>
 *   <li>Find by date where the day is empty, the normal case when adding today's weigh-in. The
 *       old loop had to read the whole list to be sure.</li>
 *   <li>Building the WeightHistory itself, which the new code does once per reload. This is the
 *       up-front cost paid for the faster lookups, so it is reported alongside them.</li>
 * </ul>
 *
 * Each timing runs a batch of random lookups several times and keeps the median, after a few
 * warm-up rounds so the JVM has compiled the code first. The whole set of sizes also runs once
 * untimed before the timed pass. The numbers come from the computer's
 * JVM rather than a phone, so the exact nanoseconds differ on a device. What matters is how each
 * column grows as the history grows. The results are printed and also written to
 * build/reports/lookup-benchmark/results.md.
 *
 * Before any timing, the test checks every query against both implementations and fails if
 * they ever return different entries.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class LookupBenchmarkTest {

    private static final String DATA_FILE = "weigh_ins_ten_years.csv";
    private static final int[] SIZES = {100, 365, 1_000, 3_296, 32_960};
    private static final int QUERIES = 500;
    private static final int WARM_UP_ROUNDS = 5;
    private static final int TIMED_ROUNDS = 9;

    /** The ten-year history, newest first, as the repository returns it. */
    private static List<WeightEntry> tenYears;

    /** Keeps the JIT from discarding lookups whose results are never used. */
    private static long sink;

    @BeforeClass
    public static void loadData() throws IOException {
        tenYears = readCsv();
        tenYears.sort(Comparator.comparing(WeightEntry::getDate).reversed());
    }

    @Test
    public void dataSetLoadsWithOneEntryPerDay() {
        assertEquals(3_296, tenYears.size());
        assertEquals(tenYears.size(), WeightHistory.of(tenYears).size());
    }

    @Test
    public void bothImplementationsAgreeAndTimingsAreRecorded() throws IOException {
        List<String> table = new ArrayList<>();
        table.add("| Weigh-ins | Old find by ID | New find by ID | Old find by date (day has entry)"
                + " | New find by date (day has entry) | Old find by date (empty day)"
                + " | New find by date (empty day) | Build WeightHistory |");
        table.add("|---:|---:|---:|---:|---:|---:|---:|---:|");

        // The first pass only warms up the JVM, so the smallest size isn't timed while the code
        // is still being compiled. Only the second pass goes into the table.
        for (int size : SIZES) {
            measure(size);
        }
        for (int size : SIZES) {
            table.add(measure(size));
        }

        System.out.println("Lookup timings, median of " + TIMED_ROUNDS + " rounds of " + QUERIES
                + " lookups (sink " + (sink % 10) + ")");
        table.forEach(System.out::println);
        writeReport(table);
    }

    /**
     * Checks both implementations against each other at one history size, then times them.
     *
     * @param size how many weigh-ins to test with
     * @return one row of the results table
     */
    private static String measure(int size) {
        List<WeightEntry> entries = historyOfSize(size);
        LinearWeightLookup before = new LinearWeightLookup(entries);
        WeightHistory after = WeightHistory.of(entries);

        Random random = new Random(size);
        long[] ids = new long[QUERIES];
        LocalDate[] loggedDays = new LocalDate[QUERIES];
        LocalDate[] emptyDays = new LocalDate[QUERIES];
        LocalDate newest = entries.get(0).getDate();
        for (int i = 0; i < QUERIES; i++) {
            ids[i] = entries.get(random.nextInt(size)).getId();
            loggedDays[i] = entries.get(random.nextInt(size)).getDate();
            // Days after the newest weigh-in, like today's entry that hasn't been added yet.
            emptyDays[i] = newest.plusDays(1 + random.nextInt(30));
        }

        for (int i = 0; i < QUERIES; i++) {
            assertSame(before.findById(ids[i]), after.findById(ids[i]));
            assertSame(before.findByDate(loggedDays[i]), after.findByDate(loggedDays[i]));
            assertSame(before.findByDate(emptyDays[i]), after.findByDate(emptyDays[i]));
        }

        double oldById = time(() -> {
            for (long id : ids) sink += hash(before.findById(id));
        });
        double newById = time(() -> {
            for (long id : ids) sink += hash(after.findById(id));
        });
        double oldLogged = time(() -> {
            for (LocalDate day : loggedDays) sink += hash(before.findByDate(day));
        });
        double newLogged = time(() -> {
            for (LocalDate day : loggedDays) sink += hash(after.findByDate(day));
        });
        double oldEmpty = time(() -> {
            for (LocalDate day : emptyDays) sink += hash(before.findByDate(day));
        });
        double newEmpty = time(() -> {
            for (LocalDate day : emptyDays) sink += hash(after.findByDate(day));
        });
        double build = timeOnce(() -> sink += WeightHistory.of(entries).size());

        return String.format(Locale.US, "| %,d | %s | %s | %s | %s | %s | %s | %s |",
                size, perLookup(oldById), perLookup(newById), perLookup(oldLogged),
                perLookup(newLogged), perLookup(oldEmpty), perLookup(newEmpty), total(build));
    }

    // ---------------------------------------------------------------------------------------
    // Data
    // ---------------------------------------------------------------------------------------

    private static List<WeightEntry> readCsv() throws IOException {
        InputStream in = LookupBenchmarkTest.class.getClassLoader().getResourceAsStream(DATA_FILE);
        if (in == null) {
            throw new IOException(DATA_FILE + " is missing from src/test/resources");
        }
        List<WeightEntry> entries = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            reader.readLine(); // header: id,entry_date,weight
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",");
                entries.add(new WeightEntry(Long.parseLong(parts[0]), LocalDate.parse(parts[1]),
                        Float.parseFloat(parts[2])));
            }
        }
        return entries;
    }

    /**
     * @param size how many weigh-ins to return
     * @return that many weigh-ins, newest first: the newest part of the ten years, or the ten
     *         years repeated and moved forward in time for sizes past one copy
     */
    private static List<WeightEntry> historyOfSize(int size) {
        if (size <= tenYears.size()) {
            return new ArrayList<>(tenYears.subList(0, size));
        }
        LocalDate first = tenYears.get(tenYears.size() - 1).getDate();
        LocalDate last = tenYears.get(0).getDate();
        long span = last.toEpochDay() - first.toEpochDay() + 1;
        long maxId = tenYears.stream().mapToLong(WeightEntry::getId).max().orElse(0);

        List<WeightEntry> all = new ArrayList<>(size);
        for (int copy = 0; all.size() < size; copy++) {
            for (WeightEntry e : tenYears) {
                all.add(new WeightEntry(e.getId() + copy * maxId,
                        e.getDate().plusDays(copy * span), e.getWeight()));
            }
        }
        all.sort(Comparator.comparing(WeightEntry::getDate).reversed());
        return all.subList(0, size);
    }

    // ---------------------------------------------------------------------------------------
    // Timing
    // ---------------------------------------------------------------------------------------

    private static long hash(WeightEntry entry) {
        return entry == null ? 0 : entry.getId();
    }

    /** @return the median nanoseconds per lookup for a batch of QUERIES lookups */
    private static double time(Runnable batch) {
        for (int i = 0; i < WARM_UP_ROUNDS; i++) {
            batch.run();
        }
        long[] rounds = new long[TIMED_ROUNDS];
        for (int i = 0; i < TIMED_ROUNDS; i++) {
            long start = System.nanoTime();
            batch.run();
            rounds[i] = System.nanoTime() - start;
        }
        Arrays.sort(rounds);
        return rounds[TIMED_ROUNDS / 2] / (double) QUERIES;
    }

    /** @return the median nanoseconds for one run of the work */
    private static double timeOnce(Runnable work) {
        for (int i = 0; i < WARM_UP_ROUNDS; i++) {
            work.run();
        }
        long[] rounds = new long[TIMED_ROUNDS];
        for (int i = 0; i < TIMED_ROUNDS; i++) {
            long start = System.nanoTime();
            work.run();
            rounds[i] = System.nanoTime() - start;
        }
        Arrays.sort(rounds);
        return rounds[TIMED_ROUNDS / 2];
    }

    private static String perLookup(double nanos) {
        return nanos >= 1_000
                ? String.format(Locale.US, "%,.1f µs", nanos / 1_000)
                : String.format(Locale.US, "%,.0f ns", nanos);
    }

    private static String total(double nanos) {
        return String.format(Locale.US, "%,.2f ms", nanos / 1_000_000);
    }

    private static void writeReport(List<String> table) throws IOException {
        File folder = new File("build/reports/lookup-benchmark");
        if (!folder.isDirectory() && !folder.mkdirs()) {
            return;
        }
        try (PrintWriter out = new PrintWriter(new File(folder, "results.md"), "UTF-8")) {
            out.println("# Lookup benchmark");
            out.println();
            out.println("Time per lookup, median of " + TIMED_ROUNDS + " rounds of " + QUERIES
                    + " random lookups. \"Old\" is the linear scan from Enhancement One; \"New\""
                    + " is WeightHistory. Build WeightHistory is the total time to index the"
                    + " whole history once.");
            out.println();
            table.forEach(out::println);
        }
    }
}
