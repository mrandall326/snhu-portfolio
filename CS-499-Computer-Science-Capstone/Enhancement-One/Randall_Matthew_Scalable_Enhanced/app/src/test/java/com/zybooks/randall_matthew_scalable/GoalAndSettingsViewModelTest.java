/*
 * File:        GoalAndSettingsViewModelTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Unit tests for the two smaller ViewModels, GoalViewModel and SmsSettingsViewModel.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import org.junit.Rule;
import org.junit.Test;

/**
 * Tests the goal screen's direction sentence and range check, and the text notification
 * screen's saving rules.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class GoalAndSettingsViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTasks = new InstantTaskExecutorRule();

    // ---------------------------------------------------------------------------------------
    // GoalViewModel
    // ---------------------------------------------------------------------------------------

    private GoalViewModel goalScreen(float latest) {
        GoalViewModel viewModel = new GoalViewModel();
        viewModel.setLatestWeight(latest);
        return viewModel;
    }

    @Test
    public void goalBelowTheLatestWeighInReadsAsWorkingDown() {
        GoalViewModel viewModel = goalScreen(200f);
        viewModel.onGoalTextChanged("185");

        GoalViewModel.Form form = viewModel.getForm().getValue();
        assertTrue(form.isSaveEnabled());
        assertEquals(GoalViewModel.Direction.DOWN, form.getDirection());
        assertEquals(15f, form.getAmount(), 0.001f);
    }

    @Test
    public void goalAboveOrEqualReadsAsUpOrSteady() {
        GoalViewModel viewModel = goalScreen(150f);
        viewModel.onGoalTextChanged("160");
        assertEquals(GoalViewModel.Direction.UP, viewModel.getForm().getValue().getDirection());

        viewModel.onGoalTextChanged("150.0");
        assertEquals(GoalViewModel.Direction.SAME, viewModel.getForm().getValue().getDirection());
    }

    @Test
    public void emptyOrUnreadableGoalShowsTheHintAndDisablesSave() {
        GoalViewModel viewModel = goalScreen(150f);
        viewModel.onGoalTextChanged("");
        assertFalse(viewModel.getForm().getValue().isSaveEnabled());

        viewModel.onGoalTextChanged("NaN");
        assertEquals(GoalViewModel.Direction.HINT, viewModel.getForm().getValue().getDirection());
    }

    @Test
    public void goalInRangeIsAcceptedAndRounded() {
        GoalViewModel viewModel = goalScreen(200f);
        viewModel.save("185.04");

        assertEquals(185.0f, viewModel.getAccepted().getValue().peek(), 0.001f);
        assertNull(viewModel.getInvalid().getValue());
    }

    @Test
    public void goalOutsideTheRangeIsRefused() {
        GoalViewModel viewModel = goalScreen(200f);
        viewModel.save("900");

        assertEquals(InputValidator.Result.OUT_OF_RANGE, viewModel.getInvalid().getValue().peek());
        assertNull(viewModel.getAccepted().getValue());
    }

    // ---------------------------------------------------------------------------------------
    // SmsSettingsViewModel
    // ---------------------------------------------------------------------------------------

    @Test
    public void savedSettingsLoadForTheSignedInUser() {
        FakeRepositories.Settings repository = new FakeRepositories.Settings();
        repository.stored = new SettingsRepository.SmsSettings(true, "5551234567");
        SmsSettingsViewModel viewModel = new SmsSettingsViewModel(repository);

        assertFalse(viewModel.isLoaded());
        viewModel.start(1L);
        assertTrue(viewModel.isEnabled());
        assertEquals("5551234567", viewModel.getPhone());
    }

    @Test
    public void partialNumberIsSavedAsNoNumber() {
        FakeRepositories.Settings repository = new FakeRepositories.Settings();
        repository.stored = new SettingsRepository.SmsSettings(true, "5551234567");
        SmsSettingsViewModel viewModel = new SmsSettingsViewModel(repository);
        viewModel.start(1L);

        viewModel.setPhone("(555) 12");
        assertEquals("", viewModel.getPhone());
        assertEquals("", repository.stored.getPhone());
        assertFalse(repository.stored.isReadyToSend());
    }

    @Test
    public void unchangedNumberIsNotSavedAgain() {
        FakeRepositories.Settings repository = new FakeRepositories.Settings();
        SmsSettingsViewModel viewModel = new SmsSettingsViewModel(repository);
        viewModel.start(1L);

        viewModel.setPhone("(555) 123-4567");
        viewModel.setPhone("555-123-4567");
        viewModel.setPhone("(555) 123-4567");
        // Three keystroke-style updates of the same complete number make one save, where the
        // original app wrote to the database on every keystroke.
        assertEquals(1, repository.saves);
    }

    @Test
    public void turningTextsOnAndOffIsSaved() {
        FakeRepositories.Settings repository = new FakeRepositories.Settings();
        SmsSettingsViewModel viewModel = new SmsSettingsViewModel(repository);
        viewModel.start(1L);

        viewModel.setEnabled(true);
        assertTrue(repository.stored.isEnabled());
        viewModel.setEnabled(false);
        assertFalse(repository.stored.isEnabled());
    }
}
