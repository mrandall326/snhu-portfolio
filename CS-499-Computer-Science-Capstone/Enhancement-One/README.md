# Enhancement One: Software Design and Engineering

**Artifact:** Scalable, the Android weight-tracking app I built in Java for CS 360: Mobile Architecture and Programming

**Original version:** [Scalable as built in CS 360](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-360-Mobile-Architecture-and-Programming/Randall_Matthew_Scalable) ([course page](../../CS-360-Mobile-Architecture-and-Programming))

**Enhanced version:** [Randall_Matthew_Scalable_Enhanced](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-499-Computer-Science-Capstone/Enhancement-One/Randall_Matthew_Scalable_Enhanced) (or [download it as a ZIP](Randall_Matthew_Scalable_Enhanced.zip) to open in Android Studio)

## The Artifact

Scalable lets someone create an account, log one weigh-in a day in a grid, set a goal weight, and opt in to a text message when they reach that goal, with everything stored in a SQLite database on the phone. The original app worked, and it already stored passwords as salted PBKDF2 hashes and used parameterized queries. Because I built it one screen at a time as CS 360 moved from module to module, though, most of its logic ended up living inside the screens themselves.

When I reviewed the code for this capstone, I found that the main weight log screen was 535 lines long and handled navigation, database reads and writes, the goal rules, the summary card, and the text message all in one class. Most database work ran on the main thread, the same input rules were written separately on several screens, there was no limit on failed sign-ins, a session never expired, and the backup rules copied the whole database, including password hashes and weight history, into the user's cloud backup. That is the kind of working-but-tangled code a developer usually walks into when joining a team, which is why I chose it for this category.

## What I Changed

- **MVVM architecture with a repository layer.** I restructured the app into the Model-View-ViewModel pattern that Android's architecture guide recommends. Four repositories (accounts, weigh-ins, goals, and text settings) now own all database access and run it on a single background thread, and each screen has a ViewModel that holds its state, so the screens only display data and pass the user's actions back. A failed database call is reported as an error instead of an empty list, so a failure can't be mistaken for a user with no weigh-ins.
- **One place for every input rule.** An `InputValidator` class holds the weight range, date rules, username and password lengths, and phone number format, and the screens, ViewModels, and repositories all check against it. Writing its tests turned up a bug in the original app, where the word "NaN" slipped past the weight range check.
- **Login throttling.** A `LoginThrottle` locks an account after five wrong passwords in a row, with each later lockout doubling from one minute up to one hour. A version 2 database migration adds the lockout columns without losing any existing accounts, weigh-ins, or goals.
- **Closing a timing leak.** The original sign-in answered faster for a username that didn't exist, which revealed which usernames were real. An unknown username now takes the same path and gets the same message as a wrong password.
- **Session expiry and backup rules.** Sessions expire twelve hours after sign-in, and the backup rules now leave the database and the session file out of cloud backups, following OWASP's MASVS-STORAGE-2 guidance on keeping sensitive data from leaking through backups.
- **Tests.** The original project had 17 unit tests, and none of them could reach the decisions made inside the screens. The enhanced project has 89 unit tests, plus 4 instrumented tests that run the database migration on a real phone.

## What It Shows

This enhancement shows that I can take working software and reorganize it around an industry-standard architecture without losing any of its features, work within Android's threading model, migrate a database safely, and verify each change with automated tests. The throttling, the timing fix, session expiry, and the backup rules come from looking at the app the way an attacker would and closing each path I found. It covers Outcome 4 (well-founded techniques and tools), Outcome 5 (a security mindset), and Outcome 1, since a layered design with clear interfaces is much easier for a team to divide up, review, and test.

The part I found most satisfying was seeing the benefit of the structure for myself rather than just following a best practice. In the original app, the only way to confirm that the goal message appeared exactly once was to tap through the app and watch, and now a test checks it in a fraction of a second every time the code changes. A sign-in that is still running when the phone is rotated now finishes and shows its result, where the original app quietly threw that result away.

## Built With

**Java** · **Android Studio** · **SQLite** · **MVVM (ViewModel and LiveData)** · **JUnit** · **AndroidX Test**

I tested every screen on my Pixel 9, including the account lockout, and ran the full test suite in Android Studio after each stage of the work.
