/*
 * File:        WeightLogViewModel.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Updated:     November 19, 2026 (Enhancement Two: algorithms and data structures)
 * Version:     2.0
 *
 * Description: Holds the weigh-in screen's state and does its work: loading weigh-ins and the
 *              goal, saving and deleting entries, saving the goal, and noticing when the goal
 *              is reached.
 */
package com.zybooks.randall_matthew_scalable;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.util.List;

/**
 * The ViewModel behind WeightLogFragment, the home screen.
 *
 * WeightLogFragment used to be 535 lines that handled the grid, the database, the goal rules,
 * the summary card, and the goal text all at once. That work is now split up:
 * <ul>
 *   <li>The repositories read and write the database on the background thread.</li>
 *   <li>This class decides what to do with each add, edit, delete, and goal change, and keeps
 *       the current weigh-ins and goal.</li>
 *   <li>GoalSummary works out what the summary card should say.</li>
 *   <li>The fragment only draws what this class publishes and passes the user's taps back.</li>
 * </ul>
 *
 * The screen watches five things:
 * <ul>
 *   <li>{@link #getEntries()}: the weigh-ins, newest first, for the grid.</li>
 *   <li>{@link #getSummary()}: the summary card.</li>
 *   <li>{@link #getTrend()}: the 7-day average, weekly rate, and goal date on the card.</li>
 *   <li>{@link #getNotice()}: one-time messages for a snackbar, such as "Weigh-in saved."</li>
 *   <li>{@link #getReplaceRequest()} and {@link #getGoalReached()}: moments where the screen has
 *       to ask the user something or send the goal text.</li>
 * </ul>
 *
 * Repository results arrive on the background thread, so this class updates its LiveData with
 * postValue, which hands the change to the main thread safely.
 *
 * The loaded weigh-ins are kept in a {@link WeightHistory}, which indexes them by date and by ID.
 * Each save looks up the entry being edited and checks whether the chosen day already has a
 * weigh-in. Those lookups used to walk the whole list, and now cost O(1) and O(log n). The same
 * history feeds {@link WeightTrend}, which reads the last 7 and 28 days as date ranges.
 *
 * @author Matthew Randall
 * @version 2.0
 */
public class WeightLogViewModel extends ViewModel {

    /** A one-time message for the snackbar. */
    public static final class Notice {

        /** Which message to show. */
        public enum Type {
            /** A new weigh-in was saved. */
            ADDED,
            /** An existing weigh-in was changed. */
            UPDATED,
            /** A save, delete, or goal change didn't work, or broke the input rules. */
            SAVE_FAILED,
            /** A weigh-in was deleted; the snackbar offers Undo. */
            DELETED,
            /** A new goal was saved. */
            GOAL_SAVED,
            /** The weigh-ins or goal couldn't be read from the database. */
            LOAD_FAILED
        }

        private final Type type;
        private final WeightEntry deletedEntry;

        /**
         * @param type         which message to show
         * @param deletedEntry the entry that was deleted, for Undo, or null
         */
        Notice(Type type, WeightEntry deletedEntry) {
            this.type = type;
            this.deletedEntry = deletedEntry;
        }

        /** @return which message to show */
        public Type getType() {
            return type;
        }

        /** @return the entry that was deleted, for the Undo button, or null */
        public WeightEntry getDeletedEntry() {
            return deletedEntry;
        }
    }

    /** A save that would replace a different weigh-in on the same day, waiting for the user's OK. */
    public static final class ReplaceRequest {
        private final WeightEntry existing;
        private final WeightEntry sameDay;
        private final LocalDate date;
        private final float weight;

        /**
         * @param existing the entry being edited, or null for a new one
         * @param sameDay  the weigh-in already recorded for that day
         * @param date     the date chosen in the dialog
         * @param weight   the weight typed in the dialog
         */
        ReplaceRequest(WeightEntry existing, WeightEntry sameDay, LocalDate date, float weight) {
            this.existing = existing;
            this.sameDay = sameDay;
            this.date = date;
            this.weight = weight;
        }

        /** @return the weigh-in already recorded for that day */
        public WeightEntry getSameDay() {
            return sameDay;
        }

        /** @return the date chosen in the dialog */
        public LocalDate getDate() {
            return date;
        }

        /** @return the weight typed in the dialog */
        public float getWeight() {
            return weight;
        }
    }

    /** The save that reached the goal, with what the screen needs to send the goal text. */
    public static final class GoalReached {
        private final float goal;
        private final SettingsRepository.SmsSettings smsSettings;

        /**
         * @param goal        the goal weight that was reached
         * @param smsSettings the user's text settings
         */
        GoalReached(float goal, SettingsRepository.SmsSettings smsSettings) {
            this.goal = goal;
            this.smsSettings = smsSettings;
        }

        /** @return the goal weight that was reached */
        public float getGoal() {
            return goal;
        }

        /** @return the user's text settings, so the screen can decide whether to send a text */
        public SettingsRepository.SmsSettings getSmsSettings() {
            return smsSettings;
        }
    }

    private final WeightRepository weightRepository;
    private final GoalRepository goalRepository;
    private final SettingsRepository settingsRepository;

    // These two start without a value, so the screen draws nothing until the first load
    // finishes, rather than flashing "No weigh-ins yet" for a moment on every launch.
    private final MutableLiveData<List<WeightEntry>> entries = new MutableLiveData<>();
    private final MutableLiveData<GoalSummary> summary = new MutableLiveData<>();
    private final MutableLiveData<WeightTrend> trend = new MutableLiveData<>();
    private final MutableLiveData<Event<Notice>> notice = new MutableLiveData<>();
    private final MutableLiveData<Event<ReplaceRequest>> replaceRequest = new MutableLiveData<>();
    private final MutableLiveData<Event<GoalReached>> goalReached = new MutableLiveData<>();

    /** The signed-in user. Set once by start(). */
    private long userId = UserDao.NO_USER;

    /**
     * The latest weigh-ins and goal from the database. They are written on the background thread
     * and read on the main thread, and volatile makes sure each thread sees the other's writes.
     * A WeightHistory never changes once built, so a reload swaps in a new one instead of
     * editing the one the main thread might be reading.
     */
    private volatile WeightHistory history = WeightHistory.EMPTY;
    private volatile GoalWeight currentGoal;

    /**
     * @param weightRepository   weigh-ins
     * @param goalRepository     goals
     * @param settingsRepository text settings, read when the goal is reached
     */
    public WeightLogViewModel(WeightRepository weightRepository, GoalRepository goalRepository,
                              SettingsRepository settingsRepository) {
        this.weightRepository = weightRepository;
        this.goalRepository = goalRepository;
        this.settingsRepository = settingsRepository;
    }

    /** @return the weigh-ins, newest first */
    public LiveData<List<WeightEntry>> getEntries() {
        return entries;
    }

    /** @return what the summary card should show */
    public LiveData<GoalSummary> getSummary() {
        return summary;
    }

    /** @return the 7-day average, weekly rate, and projected goal date */
    public LiveData<WeightTrend> getTrend() {
        return trend;
    }

    /** @return one-time snackbar messages */
    public LiveData<Event<Notice>> getNotice() {
        return notice;
    }

    /** @return saves waiting for the user to agree to replace a day's weigh-in */
    public LiveData<Event<ReplaceRequest>> getReplaceRequest() {
        return replaceRequest;
    }

    /** @return the save that reached the goal */
    public LiveData<Event<GoalReached>> getGoalReached() {
        return goalReached;
    }

    /**
     * Loads the signed-in user's data the first time the screen opens. Later calls with the same
     * user do nothing, so rotating the phone doesn't reload everything.
     *
     * @param userId the signed-in user
     */
    public void start(long userId) {
        if (this.userId == userId) {
            return;
        }
        this.userId = userId;
        reload(null);
    }

    // ---------------------------------------------------------------------------------------
    // Add, edit, delete
    // ---------------------------------------------------------------------------------------

    /**
     * Handles what the add/edit dialog sent back: delete the entry, ask before replacing a day
     * that already has a weigh-in, or save it straight away.
     *
     * @param entryId the entry being edited, or WeightRepository.NO_ENTRY for a new one
     * @param deleted true if the user tapped Delete in the dialog
     * @param date    the chosen date (ignored for a delete)
     * @param weight  the typed weight (ignored for a delete)
     */
    public void onEntryResult(long entryId, boolean deleted, LocalDate date, float weight) {
        // Read the history once, so both lookups below use the same snapshot even if a reload
        // finishes on the background thread in between.
        WeightHistory current = history;
        WeightEntry existing = current.findById(entryId);
        if (deleted) {
            if (existing != null) {
                delete(existing);
            }
            return;
        }

        // The dialog already checked these, but the rules are checked again here, since this
        // is where the decision to save is made.
        if (InputValidator.checkWeight(weight) != InputValidator.Result.VALID
                || InputValidator.checkEntryDate(date, LocalDate.now()) != InputValidator.Result.VALID) {
            notice.setValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
            return;
        }

        // Scalable keeps one weigh-in per day. If a different entry already has this date, the
        // user is asked first, so an earlier weight is never overwritten without them seeing it.
        // Editing an entry without changing its date skips this check.
        WeightEntry sameDay = current.findByDate(date);
        long existingId = existing != null ? existing.getId() : WeightRepository.NO_ENTRY;
        if (sameDay != null && sameDay.getId() != existingId) {
            replaceRequest.setValue(new Event<>(new ReplaceRequest(existing, sameDay, date, weight)));
        } else {
            save(existing, null, date, weight);
        }
    }

    /**
     * The user agreed to replace the day's weigh-in.
     *
     * @param request the save that was waiting
     */
    public void confirmReplace(ReplaceRequest request) {
        save(request.existing, request.sameDay, request.date, request.weight);
    }

    /**
     * Deletes a weigh-in. The snackbar that follows offers Undo.
     *
     * @param entry the weigh-in to delete
     */
    public void delete(WeightEntry entry) {
        weightRepository.deleteEntry(userId, entry.getId(), new RepositoryCallback<Boolean>() {
            @Override
            public void onSuccess(Boolean removed) {
                reload(() -> notice.postValue(new Event<>(new Notice(Notice.Type.DELETED, entry))));
            }

            @Override
            public void onError(Exception error) {
                RepositoryCallback.super.onError(error);
                notice.postValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
            }
        });
    }

    /**
     * Puts back a weigh-in the user just deleted.
     *
     * @param entry the deleted weigh-in
     */
    public void undoDelete(WeightEntry entry) {
        weightRepository.restoreEntry(userId, entry, new RepositoryCallback<Boolean>() {
            @Override
            public void onSuccess(Boolean restored) {
                reload(null);
            }

            @Override
            public void onError(Exception error) {
                RepositoryCallback.super.onError(error);
                notice.postValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
            }
        });
    }

    /**
     * Saves a new goal, using the latest weigh-in as its starting point and to decide whether
     * the user is working down or up to it (see GoalWeight).
     *
     * @param goalValue the goal weight in pounds
     */
    public void saveGoal(float goalValue) {
        if (InputValidator.checkWeight(goalValue) != InputValidator.Result.VALID) {
            notice.setValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
            return;
        }
        Float latest = latestWeight();
        GoalWeight goal = GoalWeight.startingFrom(InputValidator.roundWeight(goalValue),
                latest != null ? latest : 0f);
        goalRepository.saveGoal(userId, goal, new RepositoryCallback<Boolean>() {
            @Override
            public void onSuccess(Boolean saved) {
                reload(() -> notice.postValue(new Event<>(new Notice(Notice.Type.GOAL_SAVED, null))));
            }

            @Override
            public void onError(Exception error) {
                RepositoryCallback.super.onError(error);
                notice.postValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
            }
        });
    }

    // ---------------------------------------------------------------------------------------
    // Values other screens need
    // ---------------------------------------------------------------------------------------

    /** @return the newest weigh-in, or null if there are none */
    public WeightEntry getLatestEntry() {
        return history.latest();
    }

    /** @return the goal in pounds, or 0 if none is set */
    public float getGoalValue() {
        GoalWeight goal = currentGoal;
        return goal != null ? goal.getGoal() : 0f;
    }

    // ---------------------------------------------------------------------------------------
    // Saving and loading
    // ---------------------------------------------------------------------------------------

    /**
     * Saves a weigh-in, reloads, and then checks whether this save is the one that reached the
     * goal.
     */
    private void save(WeightEntry existing, WeightEntry replaced, LocalDate date, float weight) {
        // Remember whether the goal was already reached, so the goal message and text only go
        // out on the save that reaches it, not again on every save after that.
        boolean wasReached = isGoalReached();
        boolean editing = existing != null;
        long entryId = editing ? existing.getId() : WeightRepository.NO_ENTRY;
        long replacedId = replaced != null ? replaced.getId() : WeightRepository.NO_ENTRY;

        weightRepository.saveEntry(userId, entryId, replacedId, date, weight,
                new RepositoryCallback<Boolean>() {
                    @Override
                    public void onSuccess(Boolean saved) {
                        reload(() -> afterSave(Boolean.TRUE.equals(saved), editing, wasReached));
                    }

                    @Override
                    public void onError(Exception error) {
                        RepositoryCallback.super.onError(error);
                        notice.postValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
                    }
                });
    }

    /** Runs after a save and the reload that follows it. Runs on the background thread. */
    private void afterSave(boolean saved, boolean editing, boolean wasReached) {
        // A goal saved before any weigh-ins existed gets its starting point and direction from
        // the first weigh-in added after it.
        GoalWeight goal = currentGoal;
        Float latest = latestWeight();
        if (goal != null && !goal.hasStart() && latest != null) {
            goal = GoalWeight.startingFrom(goal.getGoal(), latest);
            currentGoal = goal;
            goalRepository.saveGoal(userId, goal, null);
            publish();
        }

        if (!saved) {
            notice.postValue(new Event<>(new Notice(Notice.Type.SAVE_FAILED, null)));
            return;
        }
        if (isGoalReached() && !wasReached) {
            float reachedGoal = goal.getGoal();
            // The text settings are read only now, at the moment they are needed.
            settingsRepository.loadSmsSettings(userId,
                    new RepositoryCallback<SettingsRepository.SmsSettings>() {
                        @Override
                        public void onSuccess(SettingsRepository.SmsSettings settings) {
                            goalReached.postValue(new Event<>(new GoalReached(reachedGoal, settings)));
                        }

                        @Override
                        public void onError(Exception error) {
                            RepositoryCallback.super.onError(error);
                            // Without the settings, no text is sent, but the in-app message
                            // still appears.
                            goalReached.postValue(new Event<>(new GoalReached(reachedGoal,
                                    SettingsRepository.SmsSettings.OFF)));
                        }
                    });
        } else {
            notice.postValue(new Event<>(new Notice(
                    editing ? Notice.Type.UPDATED : Notice.Type.ADDED, null)));
        }
    }

    /**
     * Reads the weigh-ins and goal again and publishes them, so the screen always shows what is
     * actually saved.
     *
     * @param then work to do once the new values are published, or null
     */
    private void reload(Runnable then) {
        weightRepository.loadEntries(userId, new RepositoryCallback<List<WeightEntry>>() {
            @Override
            public void onSuccess(List<WeightEntry> loaded) {
                // Indexing costs O(n log n) once per reload, which pays for itself the first
                // time the user saves, since every save makes two lookups.
                history = WeightHistory.of(loaded);
                goalRepository.loadGoal(userId, new RepositoryCallback<GoalWeight>() {
                    @Override
                    public void onSuccess(GoalWeight goal) {
                        currentGoal = goal;
                        publish();
                        if (then != null) {
                            then.run();
                        }
                    }

                    @Override
                    public void onError(Exception error) {
                        RepositoryCallback.super.onError(error);
                        notice.postValue(new Event<>(new Notice(Notice.Type.LOAD_FAILED, null)));
                    }
                });
            }

            @Override
            public void onError(Exception error) {
                RepositoryCallback.super.onError(error);
                notice.postValue(new Event<>(new Notice(Notice.Type.LOAD_FAILED, null)));
            }
        });
    }

    /** Sends the current weigh-ins, summary, and trend to the screen. */
    private void publish() {
        WeightHistory current = history;
        entries.postValue(current.newestFirst());
        summary.postValue(GoalSummary.of(currentGoal, latestWeight()));
        trend.postValue(WeightTrend.of(current, currentGoal));
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    /** @return the newest weight, or null if there are no weigh-ins */
    private Float latestWeight() {
        WeightEntry latest = getLatestEntry();
        return latest != null ? latest.getWeight() : null;
    }

    /**
     * True when the newest weigh-in has reached or passed the goal in the direction the user was
     * heading when they set it.
     */
    private boolean isGoalReached() {
        GoalWeight goal = currentGoal;
        Float latest = latestWeight();
        return goal != null && latest != null && goal.isReachedBy(latest);
    }
}
