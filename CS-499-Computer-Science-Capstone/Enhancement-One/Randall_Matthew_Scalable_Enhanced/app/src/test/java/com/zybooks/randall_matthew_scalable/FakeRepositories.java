/*
 * File:        FakeRepositories.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: In-memory stand-ins for the repositories, used by the ViewModel unit tests.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fake repositories for the ViewModel tests.
 *
 * Each fake keeps its data in memory and answers right away, on the calling thread, so a test
 * can call a ViewModel method and check the result on the next line. They follow the same rules
 * as the real database where it matters, such as one weigh-in per day. Setting failNext makes the
 * next call report an error, so the tests can check how a ViewModel handles a database failure.
 *
 * @author Matthew Randall
 * @version 1.0
 */
final class FakeRepositories {

    private FakeRepositories() {
        // Holder for the fake classes below.
    }

    /** Weigh-ins kept in a list, with the same one-per-day rule as the daily_weight table. */
    static final class Weights implements WeightRepository {
        final List<WeightEntry> stored = new ArrayList<>();
        boolean failNext;
        private long nextId = 1L;

        /** Adds a weigh-in directly, as if it were already saved before the test. */
        WeightEntry add(LocalDate date, float weight) {
            WeightEntry entry = new WeightEntry(nextId++, date, weight);
            stored.add(entry);
            return entry;
        }

        private boolean failed(RepositoryCallback<?> callback) {
            if (!failNext) {
                return false;
            }
            failNext = false;
            callback.onError(new IllegalStateException("Simulated database failure"));
            return true;
        }

        @Override
        public void loadEntries(long userId, RepositoryCallback<List<WeightEntry>> callback) {
            if (failed(callback)) {
                return;
            }
            List<WeightEntry> copy = new ArrayList<>(stored);
            copy.sort(Comparator.comparing(WeightEntry::getDate).reversed());
            callback.onSuccess(copy);
        }

        @Override
        public void saveEntry(long userId, long entryId, long replacedId, LocalDate date,
                              float weight, RepositoryCallback<Boolean> callback) {
            if (failed(callback)) {
                return;
            }
            stored.removeIf(e -> e.getId() == replacedId);
            for (WeightEntry e : stored) {
                if (e.getDate().equals(date) && e.getId() != entryId) {
                    callback.onSuccess(false);
                    return;
                }
            }
            if (entryId == NO_ENTRY) {
                stored.add(new WeightEntry(nextId++, date, weight));
            } else {
                stored.removeIf(e -> e.getId() == entryId);
                stored.add(new WeightEntry(entryId, date, weight));
            }
            callback.onSuccess(true);
        }

        @Override
        public void deleteEntry(long userId, long entryId, RepositoryCallback<Boolean> callback) {
            if (failed(callback)) {
                return;
            }
            callback.onSuccess(stored.removeIf(e -> e.getId() == entryId));
        }

        @Override
        public void restoreEntry(long userId, WeightEntry entry, RepositoryCallback<Boolean> callback) {
            if (failed(callback)) {
                return;
            }
            for (WeightEntry e : stored) {
                if (e.getDate().equals(entry.getDate())) {
                    callback.onSuccess(false);
                    return;
                }
            }
            stored.add(entry);
            callback.onSuccess(true);
        }
    }

    /** One goal per user, kept in a map. */
    static final class Goals implements GoalRepository {
        final Map<Long, GoalWeight> stored = new HashMap<>();

        @Override
        public void loadGoal(long userId, RepositoryCallback<GoalWeight> callback) {
            callback.onSuccess(stored.get(userId));
        }

        @Override
        public void saveGoal(long userId, GoalWeight goal, RepositoryCallback<Boolean> callback) {
            stored.put(userId, goal);
            if (callback != null) {
                callback.onSuccess(true);
            }
        }
    }

    /** Text settings for a single user. */
    static final class Settings implements SettingsRepository {
        SmsSettings stored = SmsSettings.OFF;
        int saves;

        @Override
        public void loadSmsSettings(long userId, RepositoryCallback<SmsSettings> callback) {
            callback.onSuccess(stored);
        }

        @Override
        public void setSmsEnabled(long userId, boolean enabled, RepositoryCallback<Boolean> callback) {
            stored = new SmsSettings(enabled, stored.getPhone());
            saves++;
        }

        @Override
        public void setSmsPhone(long userId, String typed, RepositoryCallback<Boolean> callback) {
            stored = new SmsSettings(stored.isEnabled(), InputValidator.toValidPhone(typed));
            saves++;
        }
    }

    /** Answers every sign-in with whatever result the test sets up. */
    static final class Auth implements AuthRepository {
        SignInResult nextSignIn = SignInResult.invalid();
        long nextAccountId = 1L;
        boolean failNext;
        int calls;
        char[] lastPassword;

        @Override
        public void signIn(String username, char[] password, RepositoryCallback<SignInResult> callback) {
            calls++;
            lastPassword = password;
            Arrays.fill(password, '\0');
            if (failNext) {
                failNext = false;
                callback.onError(new IllegalStateException("Simulated database failure"));
                return;
            }
            callback.onSuccess(nextSignIn);
        }

        @Override
        public void createAccount(String username, char[] password, RepositoryCallback<Long> callback) {
            calls++;
            lastPassword = password;
            Arrays.fill(password, '\0');
            callback.onSuccess(nextAccountId);
        }
    }
}
