/*
 * File:        WeightEntryAdapter.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 360 Mobile Architecture and Programming
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     October 1, 2026
 * Updated:     November 19, 2026 (CS 499 Computer Science Capstone)
 * Version:     2.0
 *
 * Description: RecyclerView adapter that binds weigh-ins to rows of the grid and reports
 *              edit and delete actions back to the screen. Uses DiffUtil to redraw only the
 *              rows that changed.
 */
package com.zybooks.randall_matthew_scalable;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.zybooks.randall_matthew_scalable.databinding.ItemWeightEntryBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Fills the weigh-in grid, one row per WeightEntry.
 *
 * The adapter only displays the list it is given and reports taps back to the screen through
 * Listener. It never changes the list itself, so the screen that owns the data, and the
 * database behind it, stay the one place where entries are added, edited, or removed.
 *
 * Before Enhancement Two, the screen copied every new list into the adapter and called
 * notifyDataSetChanged, which throws away every row on screen and draws them all again, even
 * when one weigh-in was added. This adapter is a {@link ListAdapter}: each new list is compared
 * with the one already shown using DiffUtil, which runs Eugene Myers' difference algorithm on a
 * background thread and works out the smallest set of inserts, removals, moves, and changes that
 * turns one list into the other. It costs O(N + D²), where N is the number of rows and D is the
 * number of differences, so the usual case of one added or edited weigh-in is close to a single
 * pass over the list. Only those rows are redrawn, and RecyclerView animates them, so
 * an added weigh-in slides in at the top instead of the whole grid flashing.
 *
 * Each row also shows the change from the weigh-in before it, so a row's text depends on its
 * neighbor as well as its own entry. Adding, editing, or deleting one weigh-in can change the
 * arrow on the row above it. For that reason the adapter compares {@link Row} objects, which pair
 * each entry with the weight before it, rather than bare entries. A row whose neighbor changed is
 * then seen as changed and redrawn, and every other row is left alone.
 *
 * @author Matthew Randall
 * @version 2.0
 */
public class WeightEntryAdapter
        extends ListAdapter<WeightEntryAdapter.Row, WeightEntryAdapter.RowHolder> {

    /** Callbacks for the two things a user can do to a row. */
    public interface Listener {
        /**
         * The user tapped the row to edit it.
         *
         * @param entry the weigh-in shown in that row
         */
        void onEdit(WeightEntry entry);

        /**
         * The user tapped the row's delete button or pressed and held the row.
         *
         * @param entry the weigh-in shown in that row
         */
        void onDelete(WeightEntry entry);
    }

    /** One row of the grid: a weigh-in and the weight recorded before it. */
    public static final class Row {
        private final WeightEntry entry;
        private final Float previousWeight;

        /**
         * @param entry          the weigh-in for this row
         * @param previousWeight the next older weight, or null for the oldest weigh-in
         */
        Row(WeightEntry entry, @Nullable Float previousWeight) {
            this.entry = entry;
            this.previousWeight = previousWeight;
        }

        /** @return the weigh-in for this row */
        public WeightEntry getEntry() {
            return entry;
        }

        /** @return the next older weight, or null for the oldest weigh-in */
        @Nullable
        public Float getPreviousWeight() {
            return previousWeight;
        }
    }

    /** Tells DiffUtil when two rows are the same weigh-in, and when one needs redrawing. */
    static final DiffUtil.ItemCallback<Row> DIFF = new DiffUtil.ItemCallback<Row>() {
        @Override
        public boolean areItemsTheSame(@NonNull Row oldRow, @NonNull Row newRow) {
            // The database ID stays the same when an entry is edited, so an edit is treated as
            // a change to one row rather than a removal plus an insert.
            return oldRow.entry.getId() == newRow.entry.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull Row oldRow, @NonNull Row newRow) {
            return oldRow.entry.getDate().equals(newRow.entry.getDate())
                    && oldRow.entry.getWeight() == newRow.entry.getWeight()
                    && Objects.equals(oldRow.previousWeight, newRow.previousWeight);
        }
    };

    private final Listener listener;

    /**
     * Creates the adapter. It starts empty; call {@link #submitEntries} to fill it.
     *
     * @param listener receives edit and delete actions from the rows
     */
    public WeightEntryAdapter(Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    /**
     * Shows a new list of weigh-ins. DiffUtil compares it with the rows already on screen on a
     * background thread, and only the rows that differ are redrawn.
     *
     * @param newestFirst the weigh-ins to show, newest first; the adapter never changes it
     * @param onShown     runs on the main thread once the new rows are in place, or null
     */
    public void submitEntries(List<WeightEntry> newestFirst, @Nullable Runnable onShown) {
        submitList(toRows(newestFirst), onShown);
    }

    /**
     * Pairs each weigh-in with the one recorded before it, in one pass over the list.
     *
     * @param newestFirst the weigh-ins, newest first
     * @return one Row per weigh-in, in the same order
     */
    static List<Row> toRows(List<WeightEntry> newestFirst) {
        List<Row> rows = new ArrayList<>(newestFirst.size());
        for (int i = 0; i < newestFirst.size(); i++) {
            // The list is newest first, so the entry just below this one is the previous weigh-in.
            Float previous = i + 1 < newestFirst.size() ? newestFirst.get(i + 1).getWeight() : null;
            rows.add(new Row(newestFirst.get(i), previous));
        }
        return rows;
    }

    @NonNull
    @Override
    public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemWeightEntryBinding rowBinding = ItemWeightEntryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new RowHolder(rowBinding);
    }

    @Override
    public void onBindViewHolder(@NonNull RowHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    /** Holds the views for one row so they are looked up once, not on every scroll. */
    static class RowHolder extends RecyclerView.ViewHolder {

        private final ItemWeightEntryBinding rowBinding;

        /** @param rowBinding the views for one row */
        RowHolder(ItemWeightEntryBinding rowBinding) {
            super(rowBinding.getRoot());
            this.rowBinding = rowBinding;
        }

        /**
         * Fills one row and connects its taps.
         *
         * @param row      the weigh-in for this row and the weight before it
         * @param listener receives edit and delete taps
         */
        void bind(Row row, Listener listener) {
            WeightEntry entry = row.getEntry();
            Context context = rowBinding.getRoot().getContext();
            String dateText = WeightEntry.formatRowDate(entry.getDate());

            rowBinding.rowDate.setText(dateText);
            rowBinding.rowWeight.setText(context.getString(
                    R.string.weight_value, WeightEntry.formatWeight(entry.getWeight())));
            rowBinding.rowChange.setText(describeChange(context, entry.getWeight(),
                    row.getPreviousWeight()));

            // Descriptions that name the date, so a screen reader says which row each control
            // belongs to instead of repeating "Delete" for every row.
            rowBinding.getRoot().setContentDescription(
                    context.getString(R.string.row_edit_description, dateText));
            rowBinding.rowDelete.setContentDescription(
                    context.getString(R.string.row_delete_description, dateText));

            // Tap a row to edit it. Delete is offered two ways: the trash button at the end of
            // every row, which is easy to find, and pressing and holding the row, which is the
            // shortcut many Android lists use. Both go to the same confirmation dialog, so
            // neither one removes anything without asking first.
            rowBinding.getRoot().setOnClickListener(v -> listener.onEdit(entry));
            rowBinding.getRoot().setOnLongClickListener(v -> {
                listener.onDelete(entry);
                return true;
            });
            rowBinding.rowDelete.setOnClickListener(v -> listener.onDelete(entry));
        }

        /**
         * Describes the change from the previous weigh-in with an arrow and the amount.
         * The arrow shows direction only; it is not colored as good or bad.
         */
        private static String describeChange(Context context, float weight, Float previous) {
            if (previous == null) {
                return context.getString(R.string.change_first);
            }
            float difference = weight - previous;
            String amount = WeightEntry.formatWeight(Math.abs(difference));
            if (amount.equals(WeightEntry.formatWeight(0f))) {
                return context.getString(R.string.change_none);
            }
            return difference > 0
                    ? context.getString(R.string.change_up, amount)
                    : context.getString(R.string.change_down, amount);
        }
    }
}
