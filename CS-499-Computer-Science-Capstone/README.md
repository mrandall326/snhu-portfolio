# CS 499 — Computer Science Capstone

CS 499 is the final course in my Computer Science program. In it, I take work from earlier courses and enhance it in three areas of computer science: software design and engineering, algorithms and data structures, and databases. The finished ePortfolio will include a recorded code review, the original and enhanced versions of each artifact, a narrative explaining each enhancement, and a professional self-assessment, all presented on GitHub Pages by the end of the term.

## Code Review

Before starting any of the enhancements, I recorded a code review that walks through the original version of each artifact. In the video, I explain what each program does, go through its code to point out where it could be better structured, faster, or more secure, and lay out the specific changes I planned to make in each of the three categories. Where it helped, I showed the running app next to the code so it's clear how each piece of code affects what the user actually sees.

<video controls preload="metadata" width="100%" src="Code-Review/Randall_Matthew_CS499_Code_Review.mp4">
  Your browser can't play this video here, but you can download it with the link below.
</video>

[Watch or download the code review video](Code-Review/Randall_Matthew_CS499_Code_Review.mp4) (about 34 minutes, MP4)

## Enhancement One: Software Design and Engineering

For the first enhancement, I took Scalable, the Android weight-tracking app I built for CS 360, and restructured it into the MVVM architecture with a repository layer that moves all database work off the main thread. Along the way I gathered every input rule into one validator, added login throttling with escalating lockouts, closed a timing leak that revealed which usernames existed, added session expiry, kept the database out of cloud backups, and grew the test suite from 17 unit tests to 89 plus 4 instrumented migration tests.

[Read the full write-up and browse the code](Enhancement-One) · [Original CS 360 version](../CS-360-Mobile-Architecture-and-Programming)

## Enhancement Two: Algorithms and Data Structures

For the second enhancement, I went back to Scalable and changed how it stores, finds, and analyzes a user's weigh-in history. The weigh-ins now live in a `TreeMap` indexed by date and a `HashMap` indexed by ID instead of a plain list that every save searched from the front, the grid uses `DiffUtil` so only the rows that changed are redrawn, and the summary card adds a 7-day average, a weekly rate from a 28-day least-squares trend line, and a projected goal date. On ten years of simulated weigh-ins, finding an entry by ID went from about 1.5 microseconds to 11 nanoseconds, and the project grew to 124 unit tests.

[Read the full write-up and browse the code](Enhancement-Two) · [Original CS 360 version](../CS-360-Mobile-Architecture-and-Programming)

## Planned Artifacts

These are the artifacts and enhancements I planned for the term:

- **Software design and engineering:** Scalable, the Android weight-tracking app from [CS 360](../CS-360-Mobile-Architecture-and-Programming), restructured into the MVVM architecture with a repository layer, background database work, centralized input validation, and security hardening such as login throttling and session expiry.
- **Algorithms and data structures:** Scalable again, with its weigh-in history moved into indexed data structures and new trend analysis, including a sliding-window moving average and a projected goal date.
- **Databases:** The Grazioso Salvare dashboard from [CS 340](../CS-340-Client-Server-Development), rebuilt as a standalone application on a MongoDB server I set up myself, with schema validation, indexes designed around its queries, aggregation pipelines, and least-privilege database access.

As each enhancement is completed, I will add it here alongside the original version so the two can be compared.
