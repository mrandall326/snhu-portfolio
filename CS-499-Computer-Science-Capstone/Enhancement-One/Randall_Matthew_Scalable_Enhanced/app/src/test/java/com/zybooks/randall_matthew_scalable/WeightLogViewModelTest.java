/*
 * File:        WeightLogViewModelTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Unit tests for WeightLogViewModel, run against fake repositories.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.zybooks.randall_matthew_scalable.WeightLogViewModel.Notice;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

/**
 * Tests the weigh-in screen's logic: adding, editing, replacing a day, deleting with Undo,
 * saving goals, and announcing the goal exactly once.
 *
 * Before the MVVM restructure, this logic lived in WeightLogFragment and could only be checked
 * by tapping through the app. The ViewModel takes its repositories in its constructor, so these
 * tests hand it in-memory fakes, and InstantTaskExecutorRule makes LiveData update right away
 * instead of waiting for Android's main thread.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class WeightLogViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTasks = new InstantTaskExecutorRule();

    private static final long USER = 1L;
    private static final LocalDate TODAY = LocalDate.now();

    private FakeRepositories.Weights weights;
    private FakeRepositories.Goals goals;
    private FakeRepositories.Settings settings;
    private WeightLogViewModel viewModel;

    @Before
    public void setUp() {
        weights = new FakeRepositories.Weights();
        goals = new FakeRepositories.Goals();
        settings = new FakeRepositories.Settings();
        viewModel = new WeightLogViewModel(weights, goals, settings);
    }

    private List<WeightEntry> shown() {
        return viewModel.getEntries().getValue();
    }

    private Notice.Type lastNotice() {
        return viewModel.getNotice().getValue().peek().getType();
    }

    private void add(LocalDate date, float weight) {
        viewModel.onEntryResult(WeightRepository.NO_ENTRY, false, date, weight);
    }

    @Test
    public void startShowsSavedWeighInsNewestFirst() {
        weights.add(TODAY.minusDays(2), 200f);
        weights.add(TODAY, 198f);
        viewModel.start(USER);

        assertEquals(2, shown().size());
        assertEquals(198f, shown().get(0).getWeight(), 0.001f);
        assertEquals(GoalSummary.State.NO_GOAL, viewModel.getSummary().getValue().getState());
    }

    @Test
    public void addingAWeighInSavesItAndSaysSo() {
        viewModel.start(USER);
        add(TODAY, 197.4f);

        assertEquals(1, shown().size());
        assertEquals(Notice.Type.ADDED, lastNotice());
    }

    @Test
    public void editingAnEntryWithoutChangingTheDateDoesNotAsk() {
        WeightEntry entry = weights.add(TODAY, 200f);
        viewModel.start(USER);
        viewModel.onEntryResult(entry.getId(), false, TODAY, 199f);

        assertNull(viewModel.getReplaceRequest().getValue());
        assertEquals(199f, shown().get(0).getWeight(), 0.001f);
        assertEquals(Notice.Type.UPDATED, lastNotice());
    }

    @Test
    public void aSecondWeighInOnTheSameDayAsksFirst() {
        weights.add(TODAY, 200f);
        viewModel.start(USER);
        add(TODAY, 199f);

        // Nothing changes until the user agrees.
        assertNotNull(viewModel.getReplaceRequest().getValue());
        assertEquals(200f, shown().get(0).getWeight(), 0.001f);

        viewModel.confirmReplace(viewModel.getReplaceRequest().getValue().getIfNotHandled());
        assertEquals(1, shown().size());
        assertEquals(199f, shown().get(0).getWeight(), 0.001f);
    }

    @Test
    public void weightsThatBreakTheRulesAreNotSaved() {
        viewModel.start(USER);
        add(TODAY, 800f);
        assertEquals(Notice.Type.SAVE_FAILED, lastNotice());

        add(TODAY, Float.NaN);
        assertEquals(Notice.Type.SAVE_FAILED, lastNotice());
        assertTrue(weights.stored.isEmpty());
    }

    @Test
    public void futureDatesAreNotSaved() {
        viewModel.start(USER);
        add(TODAY.plusDays(1), 190f);

        assertEquals(Notice.Type.SAVE_FAILED, lastNotice());
        assertTrue(weights.stored.isEmpty());
    }

    @Test
    public void deleteOffersUndoAndUndoPutsItBack() {
        WeightEntry entry = weights.add(TODAY, 200f);
        viewModel.start(USER);
        viewModel.delete(entry);

        assertTrue(shown().isEmpty());
        Notice notice = viewModel.getNotice().getValue().peek();
        assertEquals(Notice.Type.DELETED, notice.getType());
        assertSame(entry, notice.getDeletedEntry());

        viewModel.undoDelete(notice.getDeletedEntry());
        assertEquals(1, shown().size());
    }

    @Test
    public void reachingTheGoalIsAnnouncedOnceWithTheTextSettings() {
        weights.add(TODAY.minusDays(1), 190f);
        settings.stored = new SettingsRepository.SmsSettings(true, "5551234567");
        viewModel.start(USER);
        viewModel.saveGoal(185f);

        add(TODAY, 184.6f);
        WeightLogViewModel.GoalReached reached = viewModel.getGoalReached().getValue().getIfNotHandled();
        assertNotNull(reached);
        assertEquals(185f, reached.getGoal(), 0.001f);
        assertTrue(reached.getSmsSettings().isReadyToSend());

        // The next save, still past the goal, is an ordinary save, not a second announcement.
        viewModel.onEntryResult(shown().get(0).getId(), false, TODAY, 184.2f);
        assertEquals(Notice.Type.UPDATED, lastNotice());
        assertNull(viewModel.getGoalReached().getValue().getIfNotHandled());
    }

    @Test
    public void goalSetBeforeAnyWeighInsStartsFromTheFirstOne() {
        viewModel.start(USER);
        viewModel.saveGoal(185f);
        assertFalse(goals.stored.get(USER).hasStart());

        add(TODAY, 203f);
        GoalWeight goal = goals.stored.get(USER);
        assertTrue(goal.hasStart());
        assertEquals(203f, goal.getStartWeight(), 0.001f);
        assertTrue(goal.isWorkingDown());
        assertEquals(GoalSummary.State.IN_PROGRESS, viewModel.getSummary().getValue().getState());
    }

    @Test
    public void goalOutsideTheRangeIsNotSaved() {
        viewModel.start(USER);
        viewModel.saveGoal(20f);

        assertEquals(Notice.Type.SAVE_FAILED, lastNotice());
        assertTrue(goals.stored.isEmpty());
    }

    @Test
    public void aDatabaseFailureIsReportedNotHidden() {
        weights.failNext = true;
        viewModel.start(USER);

        // A failed load says so, instead of showing an empty history as if there were none.
        assertEquals(Notice.Type.LOAD_FAILED, lastNotice());
        assertNull(shown());
    }
}
