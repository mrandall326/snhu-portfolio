# CS 499 — Computer Science Capstone

[Home](../) · [Code Review](#code-review) · [Enhancement One](Enhancement-One) · [Enhancement Two](Enhancement-Two) · [Enhancement Three](Enhancement-Three)

For my capstone, I took work from earlier courses and enhanced it in three areas of computer science: software design and engineering, algorithms and data structures, and databases. This page has the code review I recorded before starting and a summary of each enhancement, with links to the full write-ups and the code before and after. My professional self-assessment is on the [home page](../#professional-self-assessment).

## Code Review

Before starting any of the enhancements, I recorded a code review that walks through the original version of each artifact. In the video, I explain what each program does, go through its code to point out where it could be better structured, faster, or more secure, and lay out the specific changes I planned to make in each of the three categories. Where it helped, I showed the running app next to the code so it is clear how each piece of code affects what the user actually sees.

<video controls preload="metadata" width="100%" src="Code-Review/Randall_Matthew_CS499_Code_Review.mp4">
  Your browser cannot play this video here, but you can download it with the link below.
</video>

[Watch or download the code review video](Code-Review/Randall_Matthew_CS499_Code_Review.mp4) (about 34 minutes, MP4)

## Documents

These are Word versions of the written work on this site, for anyone who would rather download them.

- [Professional Self-Assessment](Narratives/Randall_Matthew_CS499_7-1_Professional_Self-Assessment.docx)
- [Enhancement One narrative: Software Design and Engineering](Narratives/Randall_Matthew_CS499_3-2_Narrative.docx)
- [Enhancement Two narrative: Algorithms and Data Structures](Narratives/Randall_Matthew_CS499_4-2_Narrative.docx)
- [Enhancement Three narrative: Databases](Narratives/Randall_Matthew_CS499_5-2_Narrative.docx)

## Enhancement One: Software Design and Engineering

For the first enhancement, I took Scalable, the Android weight-tracking app I built in my mobile development class, and restructured it into the MVVM architecture with a repository layer that moves all database work off the main thread. Along the way I gathered every input rule into one validator, added login throttling with escalating lockouts, closed a timing leak that revealed which usernames existed, added session expiry, kept the database out of cloud backups, and grew the test suite from 17 unit tests to 89 plus 4 instrumented migration tests.

[Read the full write-up and browse the code](Enhancement-One) · [Original version](../CS-360-Mobile-Architecture-and-Programming)

## Enhancement Two: Algorithms and Data Structures

For the second enhancement, I went back to Scalable and changed how it stores, finds, and analyzes a user's weigh-in history. The weigh-ins now live in a `TreeMap` indexed by date and a `HashMap` indexed by ID instead of a plain list that every save searched from the front, the grid uses `DiffUtil` so only the rows that changed are redrawn, and the summary card adds a 7-day average, a weekly rate from a 28-day least-squares trend line, and a projected goal date. On ten years of simulated weigh-ins, finding an entry by ID went from about 1.5 microseconds to 11 nanoseconds, and the project grew to 124 unit tests.

[Read the full write-up and browse the code](Enhancement-Two) · [Original version](../CS-360-Mobile-Architecture-and-Programming)

## Enhancement Three: Databases

For the third enhancement, I took the Grazioso Salvare dashboard I built in my client/server development class, which helps a client find search-and-rescue dogs in about 10,000 animal shelter records, and rebuilt it as a standalone application on a MongoDB server I configure myself. The rescue searches now use an index designed around them, so finding 23 water rescue dogs reads 23 records instead of 9,999. Aggregation pipelines do the work that used to happen in Python, a schema validator checks the data, and the dashboard logs in with a read-only account behind an allow-list that checks every query. The project has 106 automated tests.

[Read the full write-up and browse the code](Enhancement-Three) · [Original version](../CS-340-Client-Server-Development)
