# Enhancement One: Software Design and Engineering

[Home](../../) · [Code Review](../#code-review) · **Enhancement One** · [Enhancement Two](../Enhancement-Two) · [Enhancement Three](../Enhancement-Three)

**Artifact:** Scalable, an Android weight-tracking app written in Java

| | |
|---|---|
| **Original version** | [Browse the original code](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-360-Mobile-Architecture-and-Programming/Randall_Matthew_Scalable) · [Original course page](../../CS-360-Mobile-Architecture-and-Programming) |
| **Enhanced version** | [Browse the enhanced code](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-499-Computer-Science-Capstone/Enhancement-One/Randall_Matthew_Scalable_Enhanced) · [Download the project as a ZIP](Randall_Matthew_Scalable_Enhanced.zip) |
| **Code review** | [Watch the code review](../#code-review), where I walk through the original app and plan this enhancement |
| **Narrative** | [Download this narrative as a Word document](../Narratives/Randall_Matthew_CS499_3-2_Narrative.docx) |

## Before and After at a Glance

| | Original | Enhanced |
|---|---|---|
| **Structure** | Logic lived inside the screens. The weight log screen was 535 lines and handled navigation, database calls, goal rules, the summary card, and the text message. | Model-View-ViewModel with a repository layer. The weight log screen only displays data and has no database code. |
| **Database work** | Most reads and writes ran on the main thread. | Every database call runs on one background thread, and failures are reported as errors. |
| **Input rules** | Written separately on several screens. | One `InputValidator` that every layer checks against. |
| **Failed sign-ins** | Unlimited. | Locked after five in a row, with each lockout doubling from one minute up to one hour. |
| **Unknown usernames** | Answered faster than real ones, which revealed which usernames existed. | Same timing and same message as a wrong password. |
| **Sessions** | Never expired. | Expire twelve hours after sign-in. |
| **Cloud backups** | Included the whole database, password hashes and weight history included. | Leave out the database and the session file. |
| **Tests** | 17 unit tests, none of which could reach the logic inside the screens. | 89 unit tests plus 4 instrumented tests that run the database migration on a real phone. |

The app looks and works the same for the person using it, which was the point. The goal was to change how it is built without losing a single feature.

## The App Running

These screenshots are from the enhanced app on my Pixel 9.

<table>
  <tr>
    <td align="center" valign="top" width="33%">
      <img src="screenshots/weight-log.png" width="260" alt="The weight log screen with a goal of 150 pounds, two weigh-ins, and a Weigh-in saved message">
      <br>The weight log after saving a weigh-in. The save now runs on a background thread through the repository, and the screen only shows the result.
    </td>
    <td align="center" valign="top" width="33%">
      <img src="screenshots/sign-in-lockout.png" width="260" alt="The sign-in screen saying too many attempts, sign-in is paused for 1 minute, with the Sign in button disabled">
      <br>The login throttle after five wrong passwords in a row. The first lockout lasts one minute, and each one after it doubles, up to one hour.
    </td>
    <td align="center" valign="top" width="33%">
      <img src="screenshots/weight-validation.png" width="260" alt="The Add weigh-in dialog with a weight of 0 and the error Enter a weight between 50 and 700 lb">
      <br>The weigh-in dialog refusing a weight outside the 50 to 700 pound range. The rule comes from the shared InputValidator, which the ViewModel and repository check as well.
    </td>
  </tr>
</table>

## Narrative

### Artifact Description

The artifact for this enhancement is Scalable, an Android weight-tracking app that I built in Java for my mobile development class (CS 360: Mobile Architecture and Programming) in October 2026. Scalable lets a user create an account, log one weigh-in per day in a grid, set a goal weight, and opt in to a text message when they reach that goal, and everything it stores stays on the phone in a local SQLite database. The original version already stored passwords as salted PBKDF2 hashes and used parameterized queries, but because I built the app one screen at a time as the course moved through each module, most of its logic ended up living inside the screens themselves. The restructured app from this enhancement is also the starting point for [Enhancement Two](../Enhancement-Two).

### Justification for Inclusion

I chose Scalable because it was working software with real structural and security problems, which is the situation most developers walk into when they join a team. My code review found the problems listed in the table above, and fixing them without losing any of the app's features let me show the kind of design work that matters in a professional codebase. Since Scalable handles personal health data, the work also lines up with the secure application development I want to pursue in my career.

To improve the artifact, I re-architected it into the Model-View-ViewModel (MVVM) pattern with a repository layer. Android's architecture guide calls separation of concerns the most important principle, with an app divided into layers that have clearly defined responsibilities, and it says a class doing long-running work should be responsible for moving that work to the right thread (Android Developers, 2026). I added four repositories, for accounts, weigh-ins, goals, and text settings, that run every database call on a single background thread. When a database call fails, the repository reports an error instead of returning an empty list, so a failure can never be mistaken for a user who simply has no weigh-ins yet. On top of the repositories, each screen now has a ViewModel that holds its state in LiveData, so the screens only display data and pass the user's actions back.

**Before:** the weight log screen saved a weigh-in itself, on the main thread, and then reloaded everything from the database before it could update the screen.

```java
// WeightLogFragment.java (original)
private void saveEntry(WeightEntry existing, WeightEntry replaced, LocalDate date, float weight) {
    boolean wasReached = isGoalReached();
    long entryId = existing != null ? existing.getId() : -1L;
    long replacedId = replaced != null ? replaced.getId() : -1L;
    boolean saved = weightDao.saveEntry(userId, entryId, replacedId, date, weight);
    reloadFromDatabase();
    ...
}
```

**After:** the ViewModel hands the save to the repository, which runs it on the database thread and calls back with either a result or an error. The screen only reacts to what the ViewModel reports.

```java
// WeightLogViewModel.java (enhanced)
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
```

I also added an `InputValidator` class that holds every input rule in one place, including the 50 to 700 pound weight range, weigh-in dates, username and password lengths, and phone numbers. The screens, the ViewModels, and the repositories all check input against it, so a rule now changes in a single line and every layer agrees. Writing tests for it turned up a bug in the original app, because Java's number parser accepts the word "NaN," and NaN passed the old range check since every comparison with it is false.

**Before:** "NaN" parses without an error, and both comparisons in the range check are false for it, so typing "NaN" as a weight got past the check.

```java
// WeightEntryDialogFragment.java (original)
weight = Float.parseFloat(getWeightText());
...
if (weight < MIN_WEIGHT || weight > MAX_WEIGHT) {
    binding.weightLayout.setError(getString(R.string.entry_weight_error));
    return;
}
```

**After:** the validator refuses anything that is not a finite number before the range is ever checked.

```java
// InputValidator.java (enhanced)
float value = Float.parseFloat(text.trim());
// Java's parser accepts the words "NaN" and "Infinity". Neither is a weight, and NaN
// would slip past a plain range check because every comparison with it is false.
return Float.isFinite(value) ? value : null;
```

The security work centers on a `LoginThrottle` class that locks an account after five wrong passwords in a row, with each later lockout lasting twice as long as the one before, from one minute up to one hour. The lockout state is stored in three new columns that a version 2 database migration adds to the users table without losing any existing accounts, weigh-ins, or goals. While building the sign-in flow, I also noticed that the original code returned almost immediately for a username that did not exist but spent time hashing for one that did, so the response time revealed which usernames were real.

**Before:** for an unknown username, the stored hash is null, so the check returns right away without doing the slow hashing a real account gets.

```java
// UserDao.java and PasswordHasher.java (original)
return PasswordHasher.verify(password, storedHash) ? userId : NO_USER;
...
public static boolean verify(char[] password, String stored) {
    if (stored == null) {
        return false;
    }
```

**After:** an unknown username runs one full password hash against a placeholder, gets the same message as a wrong password, and is throttled the same way.

```java
// SqliteAuthRepository.java (enhanced)
// Spend the same time a real check would. The result is ignored on purpose.
PasswordHasher.verify(password, placeholderHash());

LoginThrottle.State next = throttle.recordFailure(state);
unknownUsers.put(key, next);
return throttle.isLocked(next)
        ? SignInResult.locked(throttle.remaining(next))
        : SignInResult.invalid();
```

Sessions now record a sign-in time and expire after twelve hours, and the backup rules exclude both the database and the session file, which addresses the kind of leakage OWASP describes in MASVS-STORAGE-2, where an app must prevent sensitive data from leaking through system features such as backups (OWASP Foundation, n.d.-b).

Finally, the enhancement made the app's logic testable. The original project had 17 unit tests, and none of them could reach the decisions inside the screens. The enhanced project has 89 unit tests and four instrumented tests that run the database migration on a real phone. The throttle and session tests use an injectable clock, so a lockout or an expired session can be checked without waiting for it, and the ViewModel tests run against in-memory fake repositories, which lets them check things like the goal message appearing exactly once without a phone or a database.

### Reflection on the Enhancement Process

The biggest thing I learned is how much easier code is to trust once its logic is separated from the screen. In the original app, the only way to confirm that the goal message appeared once and only once was to tap through the app and watch, but now a test checks it in a fraction of a second every time the code changes. Seeing that benefit firsthand meant more to me than following MVVM because it is considered a best practice. I also learned a lot about Android's threading model. Repository results arrive on the background thread, so the ViewModels update their LiveData with `postValue`, and the fields shared between threads are marked `volatile` so each thread sees the other's changes. One-time messages such as snackbars also have to be handled differently from screen state, because LiveData hands its latest value to a screen whenever it is rebuilt, which would show the same snackbar again after every rotation. I solved that by wrapping one-time messages in a small `Event` class that can only be read once.

The hardest part was getting the order of background work right. After a save, the app has to reload the weigh-ins before it can decide whether that save reached the goal, and a goal set before any weigh-ins existed has to take its starting point from the first one added afterward. With everything running asynchronously, I had to chain those steps carefully on the single database thread so each one saw the results of the last. Another challenge was changing every screen without breaking behavior that already worked. I handled that by building the enhancement in stages, starting with the validator and the throttle, then the repositories and the migration, and finally the ViewModels, and after each stage I ran the full test suite and walked through every screen on my phone, including the lockout itself.

The work also involved trade-offs that I had to think through rather than just code. Excluding the database from backups means a user's history no longer follows them to a new phone, but for health data in an app with no server of its own, I decided that keeping the data on the device was the safer default. The twelve-hour session length is a balance between convenience and security, and I kept it as a single constant so it is easy to adjust. The lockout also relies on the phone's clock, which a user can change, because Android's elapsed-time counter resets when the phone restarts and would end every lockout on a reboot. I documented that limit in the code instead of hiding it, since I think being honest about what a security control does not cover is part of having a security mindset.

**How I used feedback.** In the feedback on my code review, my instructor pointed out that showing the running app next to the code made the review easier to follow, because how an interface behaves matters as much as how its code reads. I carried that into this page by pairing each change with the code before and after it and adding screenshots of the enhanced app running, so the difference can be seen and not just described. The feedback on this enhancement highlighted the value of seeing MVVM's benefits in practice and noted that the unit tests are the kind of work employers look for. No changes were requested, so I kept the design as submitted and focused on presenting it clearly here.

### AI Usage Disclosure

I used Claude, an AI assistant made by Anthropic, to write code for this enhancement, following the design I laid out in my enhancement plan and code review. That design called for moving the app to MVVM, adding repositories that run the database work on a background thread, gathering the input rules into one validator, and adding the login throttle with its database migration, session expiry, backup rules that leave out the database, and JUnit tests. I reviewed all of the code, ran the full test suite in Android Studio after each stage, ran the migration tests on my phone, and walked through every screen there, including the lockout. I also used Claude to help draft and edit this narrative.

### Course Outcomes

In my enhancement plan, I planned for this enhancement to meet Outcomes 1, 4, and 5, and I believe it fully meets all three.

- **Outcome 4 (well-founded techniques and tools):** MVVM, repositories, LiveData, background threading, schema migrations, and automated testing are standard tools in professional Android development, and the 89 unit tests and the migration test show that the changes were verified rather than assumed.
- **Outcome 5 (security mindset):** The login throttle, the timing fix for unknown usernames, session expiry, and the backup exclusions each close a specific attack the original app allowed, and checking input in the screens, the ViewModels, and the repositories means no single missed check lets bad data reach the database. OWASP's MASVS-AUTH-2 control says an app that relies on local authentication must perform it securely according to platform best practices (OWASP Foundation, n.d.-a), and since Scalable has no server, its local sign-in is the only thing protecting a user's history.
- **Outcome 1 (collaborative environments):** The layered design with clear interfaces is easier for a team to divide up and review, because one developer could work on a screen while another works on a repository, and the fakes let each person test their part independently. Every new class also has a header and comments that explain not only what it does but why.
- **Outcome 2 (communication):** This narrative and the code review partially meet it, and it is fully met across the finished ePortfolio and my [professional self-assessment](../../#professional-self-assessment).
- **Outcome 3 (algorithms and data structures)** was not a goal of this enhancement. I deliberately left the linear searches and the full grid redraw in place, since replacing them with indexed data structures is the focus of Enhancement Two.

I did not move the data layer from SQLiteOpenHelper to the Room library, which I had listed in my plan as optional. Because the screens and ViewModels now depend only on the repository interfaces, the SQLite classes could be swapped for Room later without changing any of them.

### References

Android Developers. (2026, October 5). *Guide to app architecture*. https://developer.android.com/topic/architecture

OWASP Foundation. (n.d.-a). *MASVS-AUTH-2*. OWASP Mobile Application Security. https://mas.owasp.org/MASVS/controls/MASVS-AUTH-2/

OWASP Foundation. (n.d.-b). *MASVS-STORAGE-2*. OWASP Mobile Application Security. https://mas.owasp.org/MASVS/controls/MASVS-STORAGE-2/

## How to Run It

1. Download the [project ZIP](Randall_Matthew_Scalable_Enhanced.zip) and unzip it.
2. Open the `Randall_Matthew_Scalable_Enhanced` folder in a current version of Android Studio and let Gradle finish syncing.
3. Run the app on an emulator or phone with Android 14 (API 34) or newer.

## Built With

**Java** · **Android Studio** · **SQLite** · **MVVM (ViewModel and LiveData)** · **JUnit** · **AndroidX Test**

I tested every screen on my Pixel 9, including the account lockout, and ran the full test suite in Android Studio after each stage of the work.
