# Enhancement Two: Algorithms and Data Structures

[Home](../../) · [Code Review](../#code-review) · [Enhancement One](../Enhancement-One) · **Enhancement Two** · [Enhancement Three](../Enhancement-Three)

**Artifact:** Scalable, an Android weight-tracking app written in Java

| | |
|---|---|
| **Original version** | [Browse the original code](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-360-Mobile-Architecture-and-Programming/Randall_Matthew_Scalable) · [Original course page](../../CS-360-Mobile-Architecture-and-Programming) · [Enhancement One](../Enhancement-One), which this enhancement builds on |
| **Enhanced version** | [Browse the enhanced code](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-499-Computer-Science-Capstone/Enhancement-Two/Randall_Matthew_Scalable_Enhanced) · [Download the project as a ZIP](Randall_Matthew_Scalable_Enhanced.zip) |
| **Code review** | [Watch the code review](../#code-review), where I walk through the original app and plan this enhancement |
| **Narrative** | [Download this narrative as a Word document](../Narratives/Randall_Matthew_CS499_4-2_Narrative.docx) |

## Before and After at a Glance

| | Before (original and Enhancement One) | After Enhancement Two |
|---|---|---|
| **How weigh-ins are stored** | A plain list, newest first. | A `WeightHistory` class that indexes the same weigh-ins in a `TreeMap` by date and a `HashMap` by ID. |
| **Finding the entry being edited** | Walked the list from the front, O(n). | One hash lookup, O(1) on average. |
| **Checking whether a day already has a weigh-in** | Walked the list from the front again, O(n). | One tree lookup, O(log n). |
| **Updating the grid after a change** | `notifyDataSetChanged` threw away every row and drew them all again. | `ListAdapter` with `DiffUtil` redraws only the rows that changed, so adding today's weigh-in inserts one row. |
| **Summary card** | Showed only the newest weigh-in, so one heavy morning moved it as much as a real change. | Adds a 7-day average, a weekly rate from a 28-day least-squares trend line, and a projected goal date. |
| **Test data** | A handful of weigh-ins typed in by hand. | A simulated data set of ten years of daily weigh-ins (3,296 entries), plus a debug-only demo account that loads it. |
| **Tests** | 89 unit tests at the end of Enhancement One. | 124 unit tests, including a benchmark that checks the old and new lookups agree before timing them. |

At ten years of data, finding an entry by ID went from about 1.5 microseconds to 11 nanoseconds, and the gap keeps widening as the history grows.

## The App Running

These screenshots are from the enhanced app on my Pixel 9. The first two use the debug-only demo account with ten years of simulated weigh-ins, and the third is a new account with a single weigh-in.

<table>
  <tr>
    <td align="center" valign="top" width="33%">
      <img src="screenshots/summary-card-trend.png" width="260" alt="Summary card showing a 7-day average of 193.3 pounds, a trend of down 0.2 pounds a week, and a projected goal date of July 12, 2027">
      <br>The summary card with the 7-day average, the weekly rate from the 28-day trend line, and the projected goal date.
    </td>
    <td align="center" valign="top" width="33%">
      <img src="screenshots/weigh-in-history.png" width="260" alt="The weigh-in grid scrolled partway through a long history, with the change from the previous weigh-in shown on each row">
      <br>The grid partway through the history. Each row shows the change from the weigh-in before it, which is why the adapter compares an entry together with its neighbor.
    </td>
    <td align="center" valign="top" width="33%">
      <img src="screenshots/not-enough-data.png" width="260" alt="Summary card on a new account saying to log 13 more weigh-ins within four weeks to see the trend">
      <br>With too few weigh-ins, the card says how many more it needs instead of showing a trend it cannot support.
    </td>
  </tr>
</table>

## Narrative

### Artifact Description

The artifact for this enhancement is Scalable, the Android weight-tracking app that I built in Java for my mobile development class (CS 360: Mobile Architecture and Programming) in October 2026 and re-architected into the Model-View-ViewModel pattern for [Enhancement One](../Enhancement-One). Scalable lets a user create an account, log one weigh-in per day in a grid, set a goal weight, and get a text message when they reach that goal, and it keeps everything in a local SQLite database on the phone. Enhancement One changed how the app is organized, while this enhancement changes how it stores, finds, and analyzes a user's weigh-in history once that history is loaded into memory.

### Justification for Inclusion

I selected Scalable for this category because a weight log is a data set that grows by one entry every day for as long as someone uses the app, so the choice of data structures matters more the longer the app is in use. In my code review, I found three problems with how the app handled that history. The weigh-ins were held in a plain list, and every save searched it twice from the front, once to find the entry being edited and once to check whether the chosen day already had a weigh-in, so each save cost O(n). After every change, the grid called `notifyDataSetChanged`, which throws away every row on screen and draws them all again, even when only one weigh-in was added. And although the app collects a daily time series, the summary card only ever looked at the newest value, so a single heavy morning from water weight moved it as much as a real change.

**Before:** both searches started at the front of the list and checked one weigh-in at a time until they found a match or ran out.

```java
// WeightLogFragment.java (original)
private WeightEntry findById(long id) {
    for (WeightEntry entry : entries) {
        if (entry.getId() == id) {
            return entry;
        }
    }
    return null;
}

private WeightEntry findByDate(LocalDate date) {
    for (WeightEntry entry : entries) {
        if (entry.getDate().equals(date)) {
            return entry;
        }
    }
    return null;
}
```

To fix the lookups, I added a `WeightHistory` class that keeps the same weigh-ins in two indexes, each chosen for the question it answers. The first is a `TreeMap` keyed by date. Java's `TreeMap` is a red-black tree that guarantees log(n) time for lookups, insertions, and removals (Oracle, n.d.), and because it keeps its keys in order, the newest weigh-in and any range of days can be read without sorting. The second is a `HashMap` keyed by entry ID, since the edit dialog only knows an entry's ID, and a hash table finds it in constant time on average. Both maps hold references to the same `WeightEntry` objects rather than copies, so the extra memory is only a pair of small map nodes per entry. A `WeightHistory` never changes after it is built, which means the background database thread and the main thread can share one safely without any locking, and `WeightLogViewModel` reads it once at the start of each save so both lookups see the same snapshot.

**After:** each lookup goes straight to the index built for it.

```java
// WeightHistory.java (enhanced)
public WeightEntry findById(long id) {
    return byId.get(id);
}

public WeightEntry findByDate(LocalDate date) {
    return date == null ? null : byDate.get(date);
}
```

```java
// WeightLogViewModel.java (enhanced)
// Read the history once, so both lookups below use the same snapshot even if a reload
// finishes on the background thread in between.
WeightHistory current = history;
WeightEntry existing = current.findById(entryId);
...
WeightEntry sameDay = current.findByDate(date);
```

For the grid, I replaced the adapter with a `ListAdapter` that uses `DiffUtil`. `DiffUtil` runs Eugene Myers' difference algorithm to find the smallest set of inserts, removals, and changes between the old list and the new one, with O(N + D²) expected time, where D is the number of differences, and `ListAdapter` runs that comparison on a background thread (Android Developers, n.d.; Myers, 1986). One detail took some thought, because each row also shows the change from the weigh-in before it, so a row's text depends on its neighbor and not just on its own entry. The adapter therefore compares rows that pair each entry with the weight before it, which means editing one weigh-in redraws that row and the one above it, and adding today's weigh-in inserts a single row and redraws nothing else. Six unit tests run `DiffUtil` the same way `ListAdapter` does and check exactly which rows it reports for an add, an edit, and a delete.

**Before:** every change redrew the whole grid.

```java
// WeightLogFragment.java (original)
@SuppressLint("NotifyDataSetChanged")
private void refreshScreen() {
    ...
    adapter.notifyDataSetChanged();
```

**After:** the adapter tells `DiffUtil` how to recognize the same weigh-in and when its row needs redrawing, including when the weight before it changed.

```java
// WeightEntryAdapter.java (enhanced)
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
```

On top of the indexes, I added a `WeightTrend` class that gives the summary card three steadier numbers. The first is a 7-day average, shown once there are at least three weigh-ins that week. The second is a weekly rate of change from a least-squares line fitted through the last 28 days, which needs at least 14 weigh-ins. The line is fitted against each weigh-in's actual date rather than its position in the list, so a gap of three skipped days counts as three days and the slope stays correct. The third is a projected date for reaching the goal, which only appears when the line is heading toward the goal and the date is within two years. Otherwise the card says the trend is steady, heading away from the goal, or how many more weigh-ins are needed. Both windows are read with the `TreeMap`'s range query, which finds the start of the range in O(log n) time and then reads only the entries inside it, so the whole calculation costs O(log n + k) with k at most 28, whether the user has five weeks of history or five years.

**Before:** the summary card's numbers all came from the single newest weigh-in.

```java
// WeightLogFragment.java (original)
float latest = entries.get(0).getWeight();
...
binding.summaryMessage.setText(getString(R.string.summary_to_go,
        WeightEntry.formatWeight(Math.abs(latest - goal.getGoal()))));
```

**After:** the trend reads only the last week and the last four weeks out of the tree, then fits a line through the four weeks.

```java
// WeightTrend.java (enhanced)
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
```

Following feedback on my enhancement plan, I tested the change against a large, varied data set and timed the code before and after. The data set holds ten years of simulated daily weigh-ins, 3,296 entries in all, with a loss and regain pattern, holiday weight gain, a weekly swing, missed days, vacation gaps, and some entries typed in late so their IDs fall out of date order. A benchmark test keeps a word-for-word copy of the original search loops, first checks that the old and new code return the same entry for every query, and then times both at several history sizes. Table 1 shows the results from Android Studio on my computer. The old searches grow in step with the history, about 90 times slower at 32,960 entries than at 365, while the indexed lookups stay between 11 and 48 nanoseconds at every size. Building the indexes costs 0.33 milliseconds for ten years of data, and it happens once per reload rather than once per lookup. In all, the project now has 124 passing unit tests, up from 89 at the end of Enhancement One.

**Table 1.** Time per lookup before and after Enhancement Two

| Weigh-ins | Find by ID (old / new) | Find by date, day has entry (old / new) | Find by date, empty day (old / new) | Build `WeightHistory` |
|---:|---|---|---|---:|
| 365 | 168 ns / 38 ns | 245 ns / 43 ns | 579 ns / 48 ns | 0.02 ms |
| 3,296 | 1.5 µs / 11 ns | 1.8 µs / 30 ns | 3.9 µs / 18 ns | 0.33 ms |
| 32,960 | 15.1 µs / 11 ns | 18.8 µs / 43 ns | 37.2 µs / 21 ns | 4.02 ms |

*Note.* The 32,960 row repeats the ten-year history ten times as a stress test. Each value is the median of nine rounds of 500 random lookups on the desktop JVM, so a phone gives different absolute times but the same growth pattern.

### Reflection on the Enhancement Process

The biggest thing I learned is that Big O tells you how a cost grows, while measuring tells you whether it matters. At a realistic size of ten years of daily weigh-ins, the old search took a few microseconds, which a user would never notice, so the honest case for the enhancement is the growth curve and the headroom it creates rather than a visible speedup today. Timing code well also turned out to be its own skill. The first size measured kept coming out slower than the next one because the Java runtime was still compiling the code, so the benchmark now runs every size once untimed and reports the median of several rounds. I also learned that whether a row counts as changed depends on everything the row displays, which is why the adapter compares an entry together with its neighbor's weight.

The trend line brought its own challenges. I had to decide what the card should say in every case, including too few weigh-ins, no goal, a flat trend, a trend moving away from the goal, and a goal years away, and each case has its own test with data whose answer can be worked out by hand. One edge case was a trend line that had already crossed the goal while the newest weigh-in had not, which would have made the projection say the user was heading the wrong way, so the direction now comes from the goal itself. Testing on my phone was another challenge, because the trend needs at least 14 weigh-ins in four weeks before it appears. I solved that with a demo account that exists only in debug builds and loads the same ten-year data set in a single database transaction, so the full summary card and a long grid can be checked and demonstrated without entering weeks of data by hand.

Two details of the design changed from my plan as I built it. My plan said the app would update the indexes in place after a save instead of reloading, but I kept the reload from the database and rebuild the indexes each time, because the database is the source of truth and an index that never changes is safe to share between threads. Rebuilding takes a third of a millisecond for ten years of data, so I judged it the better trade. I had also planned a running-sum sliding window over the whole series for the moving average, but the summary card only shows the current 7-day average, so a single range query over the last seven days gives the same answer in O(log n + k). A running-sum series would make sense if I later add a chart of the full history.

**How I used feedback.** In the feedback on my enhancement plan, my instructor suggested using an LLM to generate a large test data set so the change could be measured on realistic data rather than a few hand-entered weigh-ins. That suggestion shaped this enhancement, since it led to the ten-year data set, the benchmark in Table 1, and the demo account. The feedback on this enhancement highlighted the timing tests on a large data set and the extra unit tests, and no changes were requested, so I kept the design as submitted. On this page I carried over the approach from my code review feedback by showing the code before and after each change, along with screenshots of the app running, so the difference can be seen and not just described.

### AI Usage Disclosure

I used Claude, an AI assistant made by Anthropic, for two parts of this enhancement. Following my instructor's suggestion to use an LLM to generate a large test data set, I had Claude write the Python script in [`tools/generate_weigh_ins.py`](https://github.com/mrandall326/snhu-portfolio/blob/main/CS-499-Computer-Science-Capstone/Enhancement-Two/Randall_Matthew_Scalable_Enhanced/tools/generate_weigh_ins.py), which produces the ten years of simulated weigh-ins. The data is synthetic and does not come from any real person, and it is used by the benchmark, the trend tests, and the debug-only demo account. I also had Claude write code for the enhancement, following the design I laid out in my enhancement plan and code review, which called for the `TreeMap` and `HashMap` indexes, the move to `ListAdapter` and `DiffUtil`, and the moving average, least-squares trend, and goal projection. I reviewed all of the code before keeping it, ran all 124 unit tests in Android Studio, and tested each change on my phone and an emulator, including adding, editing, and deleting weigh-ins and checking the demo account. I also used Claude to help draft and edit this narrative.

### Course Outcomes

In my enhancement plan, I planned for this enhancement to meet Outcomes 3 and 4, and I believe it fully meets both.

- **Outcome 3 (algorithmic principles and design trade-offs):** I found where the app's cost grew with its data, chose each structure for the operation it actually performs, and backed the choice with measurements instead of only Big O reasoning. I also weighed the trade-offs, such as the extra memory for the second index and the decision to keep a sorted tree rather than a sorted `ArrayList`, which would also allow O(log n) lookups but must shift every later element on each insert or delete.
- **Outcome 4 (well-founded techniques and tools):** Java's collections framework, `ListAdapter` and `DiffUtil`, and benchmark-backed unit tests are standard professional tools, and the debug-only demo account is a common way to exercise an app with realistic data without shipping test code or test data in the release build.
- **Outcome 2 (communication):** This narrative and the timing table continue to support it, and it is fully met across the finished ePortfolio and my [professional self-assessment](../../#professional-self-assessment).
- **Outcomes 1 and 5** were not goals of this enhancement, since Enhancement One already covered collaboration through its layered design and security through its sign-in and storage hardening. The benchmark's word-for-word copy of the original loops does help a reviewer confirm that the new code returns the same results as the old, and keeping the demo account and its data out of release builds means none of it reaches a real user's phone.

### References

Android Developers. (n.d.). *DiffUtil*. Android API reference. https://developer.android.com/reference/androidx/recyclerview/widget/DiffUtil

Myers, E. W. (1986). An O(ND) difference algorithm and its variations. *Algorithmica, 1*(2), 251–266. https://doi.org/10.1007/BF01840446

Oracle. (n.d.). *TreeMap (Java SE 17 & JDK 17)*. https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/TreeMap.html

## How to Run It

1. Download the [project ZIP](Randall_Matthew_Scalable_Enhanced.zip) and unzip it.
2. Open the `Randall_Matthew_Scalable_Enhanced` folder in a current version of Android Studio and let Gradle finish syncing.
3. Run the app on an emulator or phone with Android 14 (API 34) or newer.
4. To see ten years of simulated data, sign in to the debug build as `demo` with the password `demo1234`. That account does not exist in release builds.

## Built With

**Java** · **Android Studio** · **SQLite** · **Java Collections (TreeMap and HashMap)** · **ListAdapter and DiffUtil** · **JUnit** · **Python** (test data generator)

I tested every change on my Pixel 9 and an emulator, including the demo account with ten years of weigh-ins, and ran the full test suite in Android Studio after each stage of the work.
