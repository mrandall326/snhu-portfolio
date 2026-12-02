/*
 * File:        WeightLogFragment.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 360 Mobile Architecture and Programming
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     October 1, 2026
 * Updated:     November 19, 2026 (CS 499 Computer Science Capstone)
 * Version:     3.1
 *
 * Description: The weigh-in grid and goal summary card, the home screen once signed in. Draws
 *              what WeightLogViewModel publishes and passes the user's taps back to it.
 */
package com.zybooks.randall_matthew_scalable;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.zybooks.randall_matthew_scalable.databinding.FragmentWeightLogBinding;

import java.time.LocalDate;
import java.util.List;

/**
 * The weigh-in grid, which is the home screen once the user is signed in.
 *
 * It shows the goal summary card, the grid of weigh-ins with a delete button on every row, and
 * the Add weight button. Adding and editing happen in WeightEntryDialogFragment, and the goal is
 * set in GoalFragment; both send their results back here through the Fragment Result API.
 *
 * This class only handles the screen. It watches WeightLogViewModel for the weigh-ins, the
 * summary, and one-time messages, draws them, and passes every tap and result straight back to
 * the ViewModel, which decides what happens and saves through the repositories on the background
 * thread. Because the ViewModel keeps the data, rotating the phone no longer reloads the history.
 *
 * @author Matthew Randall
 * @version 3.1
 */
public class WeightLogFragment extends Fragment {

    private FragmentWeightLogBinding binding;
    private WeightEntryAdapter adapter;
    private WeightLogViewModel viewModel;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewModel = new ViewModelProvider(this,
                AppContainer.get(requireContext()).viewModelFactory()).get(WeightLogViewModel.class);

        // Results from the add/edit dialog and the goal screen. Registering here, with this
        // fragment as the lifecycle owner, means a result is delivered once this screen is
        // visible again, never while it is hidden behind another one.
        getParentFragmentManager().setFragmentResultListener(
                WeightEntryDialogFragment.RESULT_KEY, this, (key, result) -> viewModel.onEntryResult(
                        result.getLong(WeightEntryDialogFragment.RESULT_ID, WeightRepository.NO_ENTRY),
                        result.getBoolean(WeightEntryDialogFragment.RESULT_DELETED, false),
                        LocalDate.ofEpochDay(result.getLong(WeightEntryDialogFragment.RESULT_EPOCH_DAY,
                                LocalDate.now().toEpochDay())),
                        result.getFloat(WeightEntryDialogFragment.RESULT_WEIGHT)));
        getParentFragmentManager().setFragmentResultListener(
                GoalFragment.RESULT_KEY, this, (key, result) ->
                        viewModel.saveGoal(result.getFloat(GoalFragment.RESULT_GOAL)));
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        binding = FragmentWeightLogBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // This screen only makes sense for a signed-in user. If there is no session, or it has
        // expired, go back to the login screen instead of showing a grid that can't be saved to.
        long userId = SessionManager.getUserId(requireContext());
        if (userId == UserDao.NO_USER) {
            NavHostFragment.findNavController(this).navigate(R.id.action_weightLog_to_login);
            return;
        }

        setUpGrid();
        setUpMenu();

        // Add weight opens the dialog in add mode. The summary card and its Edit goal button
        // both lead to the goal screen.
        binding.addWeightFab.setOnClickListener(v -> openEntryDialog(null));
        binding.summaryCard.setOnClickListener(v -> openGoal());
        binding.editGoalButton.setOnClickListener(v -> openGoal());

        observeViewModel();
        viewModel.start(userId);
    }

    // ---------------------------------------------------------------------------------------
    // Setup
    // ---------------------------------------------------------------------------------------

    /** Connects the grid to its adapter and the Add weight button to scrolling. */
    private void setUpGrid() {
        adapter = new WeightEntryAdapter(new WeightEntryAdapter.Listener() {
            @Override
            public void onEdit(WeightEntry entry) {
                openEntryDialog(entry);
            }

            @Override
            public void onDelete(WeightEntry entry) {
                confirmDelete(entry);
            }
        });
        binding.weightGrid.setAdapter(adapter);
        // A thin divider between rows keeps the columns easy to follow across the screen.
        binding.weightGrid.addItemDecoration(
                new DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL));

        // Shrink the Add weight button to just its icon while scrolling down, so it covers less
        // of the grid, and bring the label back when scrolling up.
        binding.weightGrid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0) {
                    binding.addWeightFab.shrink();
                } else if (dy < 0) {
                    binding.addWeightFab.extend();
                }
            }
        });
    }

    /**
     * App bar actions for this screen only. Tying the menu to the view's lifecycle removes it
     * automatically when the user moves to another screen.
     */
    private void setUpMenu() {
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_main, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                int id = item.getItemId();
                if (id == R.id.action_goal) {
                    openGoal();
                    return true;
                } else if (id == R.id.action_sms) {
                    openSmsSettings();
                    return true;
                } else if (id == R.id.action_sign_out) {
                    signOut();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    /** Draws whatever the ViewModel publishes. */
    private void observeViewModel() {
        viewModel.getEntries().observe(getViewLifecycleOwner(), this::showEntries);
        viewModel.getSummary().observe(getViewLifecycleOwner(), this::showSummary);
        viewModel.getTrend().observe(getViewLifecycleOwner(), this::showTrend);

        viewModel.getNotice().observe(getViewLifecycleOwner(), event -> {
            WeightLogViewModel.Notice notice = event.getIfNotHandled();
            if (notice != null) {
                showNotice(notice);
            }
        });
        viewModel.getReplaceRequest().observe(getViewLifecycleOwner(), event -> {
            WeightLogViewModel.ReplaceRequest request = event.getIfNotHandled();
            if (request != null) {
                confirmReplace(request);
            }
        });
        viewModel.getGoalReached().observe(getViewLifecycleOwner(), event -> {
            WeightLogViewModel.GoalReached reached = event.getIfNotHandled();
            if (reached != null) {
                announceGoal(reached);
            }
        });
    }

    // ---------------------------------------------------------------------------------------
    // Navigation
    // ---------------------------------------------------------------------------------------

    /** Opens the add/edit dialog. Passing null opens it in add mode with today's date. */
    private void openEntryDialog(WeightEntry entry) {
        Bundle args = new Bundle();
        if (entry != null) {
            args.putLong(WeightEntryDialogFragment.ARG_ID, entry.getId());
            args.putLong(WeightEntryDialogFragment.ARG_EPOCH_DAY, entry.getDate().toEpochDay());
            args.putFloat(WeightEntryDialogFragment.ARG_WEIGHT, entry.getWeight());
        }
        NavHostFragment.findNavController(this).navigate(R.id.action_weightLog_to_entryDialog, args);
    }

    /** Opens the goal screen, passing the current goal and latest weigh-in for context. */
    private void openGoal() {
        Bundle args = new Bundle();
        args.putFloat(GoalFragment.ARG_CURRENT_GOAL, viewModel.getGoalValue());
        WeightEntry latest = viewModel.getLatestEntry();
        if (latest != null) {
            args.putFloat(GoalFragment.ARG_LATEST_WEIGHT, latest.getWeight());
            args.putLong(GoalFragment.ARG_LATEST_EPOCH_DAY, latest.getDate().toEpochDay());
        }
        NavHostFragment.findNavController(this).navigate(R.id.action_weightLog_to_goal, args);
    }

    /** Opens the SMS notification screen, passing the goal so its preview shows the real number. */
    private void openSmsSettings() {
        Bundle args = new Bundle();
        args.putFloat(SmsNotificationFragment.ARG_GOAL_WEIGHT, viewModel.getGoalValue());
        NavHostFragment.findNavController(this).navigate(R.id.action_weightLog_to_sms, args);
    }

    /** Forgets the signed-in user and returns to the login screen. */
    private void signOut() {
        SessionManager.signOut(requireContext());
        NavHostFragment.findNavController(this).navigate(R.id.action_weightLog_to_login);
    }

    // ---------------------------------------------------------------------------------------
    // Questions for the user
    // ---------------------------------------------------------------------------------------

    /** Asks before deleting, since a removed weigh-in is part of the user's history. */
    private void confirmDelete(WeightEntry entry) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_title)
                .setMessage(getString(R.string.delete_message,
                        WeightEntry.formatWeight(entry.getWeight()),
                        WeightEntry.formatFullDate(entry.getDate())))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_confirm, (dialog, which) -> viewModel.delete(entry))
                .show();
    }

    /**
     * Shows both weights side by side and lets the user choose whether the new one replaces the
     * weigh-in already recorded for that day. Cancel leaves the history exactly as it was.
     */
    private void confirmReplace(WeightLogViewModel.ReplaceRequest request) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.replace_title)
                .setMessage(getString(R.string.replace_message,
                        WeightEntry.formatWeight(request.getSameDay().getWeight()),
                        WeightEntry.formatFullDate(request.getDate()),
                        WeightEntry.formatWeight(request.getWeight())))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.replace_confirm,
                        (dialog, which) -> viewModel.confirmReplace(request))
                .show();
    }

    // ---------------------------------------------------------------------------------------
    // Display
    // ---------------------------------------------------------------------------------------

    /**
     * Hands the new list to the grid and switches between the grid and the empty-state message.
     * The adapter works out which rows changed and redraws only those (see WeightEntryAdapter).
     */
    private void showEntries(List<WeightEntry> entries) {
        // RecyclerView keeps the row that was at the top in place when a row is inserted above
        // it, so a new weigh-in for today would land just out of sight. If the user was already
        // looking at the top of the grid, scroll up once the new row is in, so they see it.
        boolean wasAtTop = !binding.weightGrid.canScrollVertically(-1);
        adapter.submitEntries(entries, () -> {
            if (binding != null && wasAtTop) {
                binding.weightGrid.scrollToPosition(0);
            }
        });
        boolean empty = entries.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.weightGrid.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /**
     * Fills in the trend part of the summary card from the WeightTrend the ViewModel worked out:
     * the 7-day average and weekly rate on one row, and a sentence about the goal date below the
     * summary message. Each part is hidden when there isn't enough data for it.
     */
    private void showTrend(WeightTrend trend) {
        Float average = trend.getSevenDayAverage();
        Float rate = trend.getWeeklyRate();

        binding.trendRow.setVisibility(average != null || rate != null ? View.VISIBLE : View.GONE);
        binding.trendAverage.setText(average != null
                ? getString(R.string.trend_average, WeightEntry.formatWeight(average)) : "");
        if (rate == null) {
            binding.trendRate.setText("");
        } else if (Math.abs(rate) < WeightTrend.STEADY_POUNDS_PER_WEEK) {
            binding.trendRate.setText(R.string.trend_steady);
        } else {
            String amount = WeightEntry.formatWeight(Math.abs(rate));
            binding.trendRate.setText(getString(rate < 0 ? R.string.trend_down : R.string.trend_up,
                    amount));
        }

        String projection;
        switch (trend.getProjection()) {
            case ON_PACE:
                projection = getString(R.string.trend_on_pace,
                        WeightEntry.formatFullDate(trend.getProjectedDate()));
                break;
            case HEADING_AWAY:
                projection = getString(R.string.trend_heading_away);
                break;
            case STEADY:
                projection = getString(R.string.trend_holding);
                break;
            case TOO_FAR:
                projection = getString(R.string.trend_too_far);
                break;
            case NOT_ENOUGH_DATA:
                // NONE means there are no weigh-ins at all, and the summary message already
                // asks for the first one.
                projection = trend == WeightTrend.NONE ? null : getResources().getQuantityString(
                        R.plurals.trend_need_more, trend.getEntriesNeeded(),
                        trend.getEntriesNeeded());
                break;
            case NO_GOAL:
            case REACHED:
            default:
                // The summary message already covers these.
                projection = null;
                break;
        }
        binding.trendProjection.setVisibility(projection != null ? View.VISIBLE : View.GONE);
        binding.trendProjection.setText(projection);
    }

    /**
     * Fills in the goal summary card from the GoalSummary the ViewModel worked out: goal, latest
     * weight, progress bar and its labels, and the one-sentence message.
     */
    private void showSummary(GoalSummary summary) {
        GoalWeight goal = summary.getGoal();
        Float latest = summary.getLatestWeight();

        binding.goalValue.setText(goal != null
                ? getString(R.string.weight_value, WeightEntry.formatWeight(goal.getGoal()))
                : getString(R.string.summary_not_set));
        binding.latestValue.setText(latest != null
                ? getString(R.string.weight_value, WeightEntry.formatWeight(latest))
                : getString(R.string.summary_not_set));
        binding.editGoalButton.setText(goal != null ? R.string.summary_edit_goal : R.string.summary_set_goal);

        String distance = WeightEntry.formatWeight(summary.getDistance());
        switch (summary.getState()) {
            case NO_GOAL:
            case NO_ENTRIES:
                binding.summaryMessage.setText(summary.getState() == GoalSummary.State.NO_GOAL
                        ? R.string.summary_no_goal : R.string.summary_no_entries);
                binding.goalProgress.setProgressCompat(0, false);
                binding.progressLabels.setVisibility(View.GONE);
                setProgressColor(false);
                return;
            case REACHED:
                binding.summaryMessage.setText(R.string.summary_reached);
                break;
            case PASSED:
                binding.summaryMessage.setText(getString(R.string.summary_passed, distance));
                break;
            case IN_PROGRESS:
            default:
                binding.summaryMessage.setText(getString(R.string.summary_to_go, distance));
                break;
        }

        binding.progressLabels.setVisibility(View.VISIBLE);
        binding.progressStartLabel.setText(getString(R.string.progress_start,
                WeightEntry.formatWeight(goal.getStartWeight())));
        binding.progressGoalLabel.setText(getString(R.string.progress_goal,
                WeightEntry.formatWeight(goal.getGoal())));
        binding.progressPercentLabel.setText(summary.isReached()
                ? getString(R.string.progress_done)
                : getString(R.string.progress_percent, summary.getPercent()));
        binding.goalProgress.setProgressCompat(summary.getPercent(), true);
        setProgressColor(summary.isReached());
    }

    /**
     * Colors the progress bar teal while the user is on the way and amber, the color used for
     * the goal throughout the app, once the goal is reached.
     */
    private void setProgressColor(boolean reached) {
        // The colors come from colors.xml, which has light and dark versions, so the bar
        // follows the theme the same way the rest of the card does.
        int color = ContextCompat.getColor(requireContext(),
                reached ? R.color.scalable_tertiary : R.color.scalable_primary);
        binding.goalProgress.setIndicatorColor(color);
    }

    /** Shows a one-time message from the ViewModel, with Undo after a delete. */
    private void showNotice(WeightLogViewModel.Notice notice) {
        switch (notice.getType()) {
            case ADDED:
                makeSnackbar(getString(R.string.added_snackbar), Snackbar.LENGTH_SHORT).show();
                break;
            case UPDATED:
                makeSnackbar(getString(R.string.updated_snackbar), Snackbar.LENGTH_SHORT).show();
                break;
            case GOAL_SAVED:
                makeSnackbar(getString(R.string.goal_saved), Snackbar.LENGTH_SHORT).show();
                break;
            case DELETED:
                WeightEntry deleted = notice.getDeletedEntry();
                makeSnackbar(getString(R.string.deleted_snackbar), Snackbar.LENGTH_LONG)
                        .setAction(R.string.undo, v -> viewModel.undoDelete(deleted))
                        .show();
                break;
            case LOAD_FAILED:
                makeSnackbar(getString(R.string.load_failed_snackbar), Snackbar.LENGTH_LONG).show();
                break;
            case SAVE_FAILED:
            default:
                makeSnackbar(getString(R.string.save_failed_snackbar), Snackbar.LENGTH_LONG).show();
                break;
        }
    }

    /**
     * Tells the user they reached their goal. A text is sent only when SmsNotifier confirms the
     * device can text, the setting is on, a complete phone number is saved, and permission is
     * granted. The goal message shows inside the app either way, so a user who declined SMS
     * still sees it.
     */
    private void announceGoal(WeightLogViewModel.GoalReached reached) {
        boolean texted = SmsNotifier.sendGoalReached(requireContext(), reached.getGoal(),
                reached.getSmsSettings());
        int message = texted ? R.string.goal_reached_text_sent : R.string.goal_reached_in_app;
        makeSnackbar(getString(message, WeightEntry.formatWeight(reached.getGoal())),
                Snackbar.LENGTH_LONG).show();
    }

    /**
     * Builds a snackbar anchored above the Add weight button. Every message on this screen goes
     * through here, so they all look and behave the same. In the original version, this same
     * call was written out five separate times.
     *
     * @param text     the message
     * @param duration Snackbar.LENGTH_SHORT or Snackbar.LENGTH_LONG
     * @return the snackbar, ready for an optional action and then show()
     */
    private Snackbar makeSnackbar(String text, int duration) {
        return Snackbar.make(binding.getRoot(), text, duration)
                .setAnchorView(binding.addWeightFab);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
