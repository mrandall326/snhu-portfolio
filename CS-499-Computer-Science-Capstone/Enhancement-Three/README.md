# Enhancement Three: Databases

[Home](../../) · [Code Review](../#code-review) · [Enhancement One](../Enhancement-One) · [Enhancement Two](../Enhancement-Two) · **Enhancement Three**

**Artifact:** The Grazioso Salvare dashboard, a Python and MongoDB web application that finds search-and-rescue dog candidates

| | |
|---|---|
| **Original version** | [Browse the original code](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-340-Client-Server-Development) · [Original course page](../../CS-340-Client-Server-Development) |
| **Enhanced version** | [Browse the enhanced code](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-499-Computer-Science-Capstone/Enhancement-Three/Randall_Matthew_Grazioso_Salvare_Enhanced) · [Download the project as a ZIP](Randall_Matthew_Grazioso_Salvare_Enhanced.zip) · [How to run it](https://github.com/mrandall326/snhu-portfolio/tree/main/CS-499-Computer-Science-Capstone/Enhancement-Three/Randall_Matthew_Grazioso_Salvare_Enhanced#running-it-on-windows) |
| **Code review** | [Watch the code review](../#code-review), where I walk through the original dashboard and plan this enhancement |
| **Narrative** | [Download this narrative as a Word document](../Narratives/Randall_Matthew_CS499_5-2_Narrative.docx) |

## Before and After at a Glance

| | Original | Enhanced |
|---|---|---|
| **Records read for a water rescue search** | All 9,999, to find 23 dogs. | 23, to find the same 23 dogs. |
| **Loading the first screen** | Read every record into Python, in about 51 ms. | Reads one page of 10 rows plus the chart totals, in about 17 ms. |
| **Environment** | A Jupyter notebook that only ran inside a school lab. | A standalone Dash application on a MongoDB server I configure myself. |
| **Setup** | Commands typed by hand. | One script that builds the accounts, collection, records, and indexes, and can be run again. |
| **Data quality** | No checks. | A schema validator, which caught a record with a negative age. |
| **Database access** | One account that could read and write the whole database. | A read-only account for the dashboard and a separate editor account, both limited to one collection. |
| **Query safety** | Any dictionary went straight to MongoDB, and `delete({})` would have removed every record. | An allow-list checks every query, and empty deletes and updates are refused. |
| **Database outage** | Looked like a search with zero results. | A message says the database is unavailable. |
| **Tests** | None. | 106 automated tests. |

## The Dashboard Running

These screenshots are from the enhanced dashboard running on my own computer.

<p align="center">
  <img src="screenshots/water-rescue.png" width="620" alt="Dashboard with the Water Rescue filter selected, showing 23 matching records, a breed pie chart, an outcome bar chart, and a map marker for the selected dog">
  <br>The Water Rescue filter. The breed and outcome charts describe all 23 matching dogs and not just the visible page, and the map shows where the selected dog is.
</p>

<p align="center">
  <img src="screenshots/dashboard-unfiltered.png" width="620" alt="Unfiltered dashboard showing the first 10 of 9,999 records, on page 1 of 1,000">
  <br>The unfiltered dashboard. The table shows 10 rows out of 9,999, and the record count and page count come from the same database request as the rows.
</p>

<p align="center">
  <img src="screenshots/column-filter.png" width="620" alt="Dashboard with the word retriever typed in the breed filter box, showing 960 matching records and updated charts">
  <br>Typing "retriever" in the breed filter box narrows 9,999 records to 960. The search runs in the database, and the typed text is escaped before it becomes part of the query.
</p>

For comparison, the [original course page](../../CS-340-Client-Server-Development#screenshots) has screenshots of the original.

## Narrative

### Artifact Description

The artifact for this enhancement is the Grazioso Salvare dashboard, which I built in Python for my client/server development class (CS 340: Client/Server Development) and finished in August 2026. Grazioso Salvare is a fictional company that trains dogs for search and rescue, and the dashboard helps it find candidate dogs among about 10,000 animal shelter outcome records from the Austin Animal Center. The original project had two parts. The first was an `AnimalShelter` class in `CRUD_Python_Module.py` that performed create, read, update, and delete operations on a MongoDB collection, and the second was a Jupyter notebook that used Dash to show a filter for three rescue types, a data table, a breed chart, and a map of the selected animal. The whole project ran inside SNHU's Codio lab, which I no longer have access to, so part of this enhancement was giving it an environment of its own. My first two enhancements worked on an Android app that keeps its data on the phone, so this one adds a database that runs as its own server, along with a second language.

### Justification for Inclusion

I selected the dashboard for the databases category because the database drives everything the application does, and my code review found problems in how it was used, how it performed, and how it was secured. When the dashboard started, it asked MongoDB for every record in the collection, loaded all of them into a pandas DataFrame, and sent them to the browser, and the Reset option did the same thing again. The breed chart was counted in Python from that copy. The rescue filters matched breeds with case-insensitive regular expressions, and none of the indexes I had created in the original class fit those filters, so every search read the entire collection. On the security side, the dashboard logged in with an account that had read and write access to the whole database even though it only ever reads, the password was typed directly into the notebook, and the CRUD methods passed whatever dictionary they received straight to MongoDB. That last problem allows operator injection, and it also meant that `delete({})` would have removed every record in a single call. Finally, if the database went down, the dashboard showed a search with zero results instead of saying that anything was wrong.

The first step was rebuilding the environment. The notebook became a standalone Dash application, `app.py`, and the project now runs on a MongoDB server I configure myself. That server is started by `start_mongodb.bat` with logins required, listens only on this computer, and runs on port 27018 so that it does not interfere with the server my full stack development class project uses on the default port. Its data files are kept outside my OneDrive folder, because OneDrive syncing database files while the server has them open can corrupt them. In the original class, the setup was a series of commands typed by hand into the Codio terminal, but a script called `setup_database.py` now creates the administrator account, the roles and accounts, the collection, the records, and the indexes in one repeatable step. The collection has a `$jsonSchema` validator that requires the key fields and checks their types, the format of the animal ID, the age range, and the latitude and longitude bounds for the Austin area. The validator caught a real problem in the original data set the first time I ran it, since record 8055 has an outcome date before its birth date, which gives it an age of negative seven weeks. The script refuses that record and lists it in a report with the reason, rather than loading data that cannot be correct.

The second step was making the searches use an index. I added a compound index on animal type, sex, breed, and age, placing the two exact-match fields first and the range fields after them, which follows MongoDB's Equality, Sort, Range guideline for compound indexes (MongoDB, n.d.-a). The index alone was not enough, though. When a case-sensitive regular expression is anchored to the start of the string, MongoDB can turn that prefix into a range and check only the index entries inside it (MongoDB, n.d.-b), but the original filters were case-insensitive, so they could not take advantage of the breed part of the index. To get around that, each record now stores a lowercase copy of its breed in a `breed_key` field, and each preferred breed becomes its own anchored, case-sensitive prefix pattern on that field. Anchoring still includes mixes like "Labrador Retriever Mix" and still leaves out unrelated breeds like "Australian Shepherd." Table 1 shows the effect, using MongoDB's `explain()` output and timings from my own computer. The original filter read all 9,999 records for every search. With the new index available, the original filter still loaded between 200 and 389 records, because MongoDB could narrow by animal type and sex but not by the case-insensitive breed pattern. The enhanced filter loads only the records it returns. To show how each version grows, I also ran the benchmark against a copy of the data that is ten times larger, where a water rescue search went from reading 99,990 records in about 32 milliseconds to reading 230 records in about 1 millisecond. A set of tests confirms that every rescue type still returns exactly the same dogs as the original version.

**Before:** one case-insensitive pattern covered every breed, so MongoDB could not use an index to find them.

```python
# ProjectTwoDashboard.ipynb (original)
def breed_pattern(breeds):
    """Build an anchored, case-insensitive regex that also matches mixes."""
    return '^(' + '|'.join(breeds) + ')'
...
        'breed': {'$regex': breed_pattern(breeds), '$options': 'i'},
```

**After:** each breed becomes its own lowercase prefix, which MongoDB can look up directly in the index.

```python
# rescue_queries.py (enhanced)
def breed_prefix_patterns(breeds):
    return [Regex('^' + re.escape(breed_key(breed))) for breed in breeds]
...
        'breed_key': {'$in': breed_prefix_patterns(breeds)},
```

**Table 1.** Records examined and median time for each rescue search

| Rescue type | Query version | Records examined (of 9,999) | Time | Records examined (of 99,990) | Time |
|---|---|---:|---:|---:|---:|
| Water | Original filter, no fitting index | 9,999 | 3.12 ms | 99,990 | 31.72 ms |
| Water | Original filter, new index | 200 | 0.63 ms | 2,000 | 3.98 ms |
| Water | **Enhanced filter, new index** | **23** | **0.30 ms** | **230** | **1.05 ms** |
| Mountain | Original filter, no fitting index | 9,999 | 3.11 ms | 99,990 | 30.26 ms |
| Mountain | Original filter, new index | 272 | 0.73 ms | 2,720 | 4.66 ms |
| Mountain | **Enhanced filter, new index** | **18** | **0.30 ms** | **180** | **0.91 ms** |
| Disaster | Original filter, no fitting index | 9,999 | 3.21 ms | 99,990 | 31.15 ms |
| Disaster | Original filter, new index | 389 | 0.84 ms | 3,890 | 6.54 ms |
| Disaster | **Enhanced filter, new index** | **30** | **0.35 ms** | **300** | **1.22 ms** |

*Note.* Records returned were 23, 18, and 30 for the three rescue types (ten times as many in the larger copy). Each time is the median of 25 runs after a warm-up run, measured with `benchmark_queries.py` on my own computer. The 99,990-record copy repeats the data set ten times and exists only while the benchmark runs.

The third step was moving the dashboard's work into the database. The CRUD module has a new `dashboard_page()` method that runs one aggregation pipeline for each request. It matches the records for the selected filter, sorts them, and then uses a `$facet` stage to return four results at once: a single page of ten table rows, the total count, the most common breeds for the pie chart, and a count of outcome types for a new outcome summary chart. The sort comes before the `$facet` stage because the stages inside `$facet` cannot use an index, and placing it first lets MongoDB return the unfiltered table already in order from a second index instead of sorting all 10,000 records in memory. The table's paging, column sorting, and filter boxes now run on the server too, which I added once I realized the browser would no longer have a full copy of the data to filter. Table 2 compares how long it takes to load the unfiltered first screen.

**Before:** the dashboard asked for every record in the collection when it started.

```python
# ProjectTwoDashboard.ipynb (original)
df = pd.DataFrame.from_records(db.read({}))
```

**After:** one pipeline returns a page of rows and the totals for the charts (shortened here).

```python
# CRUD_Python_Module.py (enhanced)
pipeline = [
    {'$match': match},
    {'$sort': dict(sort)},
    {'$facet': {
        'rows': [
            {'$skip': page * page_size},
            {'$limit': page_size},
            {'$project': ROW_PROJECTION},
        ],
        'total': [{'$count': 'n'}],
        'breeds': [...],
        'outcomes': [...],
    }},
]
```

**Table 2.** Loading the unfiltered dashboard

| Approach | Records sent to Python | Time (9,999 records) | Time (99,990 records) |
|---|---:|---:|---:|
| Original: read every record into pandas and count breeds in Python | 9,999 | 50.97 ms | 616.37 ms |
| **Enhanced: one aggregation pipeline, one page of rows** | **10** | **16.89 ms** | **240.52 ms** |

*Note.* In the larger copy, the original approach sends all 99,990 records to Python, while the enhanced approach still sends 10 rows. Times are medians of 10 runs.

The fourth step was security, and I approached it in layers, so that each one still protects the data if the one before it fails. Following MongoDB's security checklist, which recommends turning on access control, following the principle of least privilege, and creating roles that grant only the exact access a user needs (MongoDB, n.d.-c), I created two custom roles limited to the one collection the app uses. The dashboard's account can only run find, which covers both queries and aggregations, and a separate editor account can also insert, update, and remove records. The tests check this by going around my own code and calling the database driver directly, the way an attacker who found a flaw in the app would, and MongoDB refuses every insert, update, delete, drop, and `$out` attempt from the dashboard account. All three passwords now come from a `.env` file that is kept out of the repository. In front of the database, a `QueryValidator` class checks every filter, new record, update, and sort against an allow-list of real field names and the few operators the app needs. OWASP's testing guide notes that MongoDB's `$where` is a reserved operator that can be abused through injection (OWASP Foundation, n.d.), so instead of trying to list every dangerous input, the validator rejects anything that is not on its list and logs the attempt. Text typed into the table's filter boxes is escaped before it becomes a pattern, so typing MongoDB syntax into a box only searches for that text. As one more layer, the server runs with server-side JavaScript turned off, which the checklist recommends when an application does not use operators such as `$where` or `$function` (MongoDB, n.d.-c). Deletes and updates now refuse an empty filter, and a lost connection raises its own error, so the dashboard shows a message saying the database is unavailable instead of an empty search. The project has 106 pytest tests covering the validator, the CRUD methods, the roles, the filter boxes, paging, and the comparison against the original queries.

**Before:** `delete()` only checked for a missing filter, so an empty one matched everything.

```python
# CRUD_Python_Module.py (original)
if query is None:
    raise ValueError('Nothing to delete, because query parameter is '
                     'empty')

try:
    result = self.collection.delete_many(query)
```

**After:** an empty filter is refused, and anything else has to pass the allow-list first.

```python
# CRUD_Python_Module.py (enhanced)
if not query:
    raise ValueError('A delete needs a filter; an empty filter would remove every '
                     'record')
self.validator.validate_filter(query)

try:
    return self.collection.delete_many(query).deleted_count
```

### Reflection on the Enhancement Process

The biggest thing I learned is that an index only helps if the query is written in a form the index can use. I expected the compound index to fix the slow searches on its own, and `explain()` showed that the original filter, with the index in place, still read hundreds of records, because the case-insensitive breed pattern could not use it. Looking at the counts of keys and documents examined taught me more than looking at the times, since times on 10,000 records are fractions of a millisecond either way, while the counts show exactly how the work grows. I also came away with a clearer picture of defense in depth. Before this project, I thought of input validation and database permissions as alternatives, but building both and then testing the roles by going around my own code showed me why each layer should assume the others might fail.

Most of the challenges came from rebuilding the environment from scratch. Without Codio, I had to work out how a new MongoDB server lets you create the first administrator when logins are already required, and the login only works when the driver is told the accounts live in the admin database, which is the same detail that caught me the first time. Running the project beside my full stack project's server and keeping the data files out of OneDrive were problems I only noticed once I was setting things up on my own machine. The data brought its own surprises. Besides the record with a negative age, I found that 140 animal IDs appear more than once, because an animal that returns to the shelter gets a second outcome record, so paging by animal ID alone could have shown a dog twice or skipped one. Adding the original row number as a tie-breaker fixed that, and a test now pages through a full result set and checks that every record appears exactly once. Finally, moving the filter boxes to the server turned free text typed by the user into part of a database query, which made it the most direct injection path in the whole dashboard and the part I tested most carefully.

A few details of my plan changed as I built the enhancement. The question of a local server or a cloud cluster was settled in favor of a local MongoDB server, and I added the separate port and data folder once I realized that requiring logins on my existing server would break my full stack project. Moving the table's filter boxes to the server and turning off server-side JavaScript were not in my plan, but both came up while building, and both strengthen Outcome 5. I also made updates refuse an empty filter, not just deletes.

**How I used feedback.** On my enhancement plan, my instructor suggested timing the algorithms enhancement before and after the change on a large data set. I carried that approach into this enhancement by measuring the original and enhanced queries side by side, including on a copy of the data ten times larger. My code review feedback pointed out that how an interface renders matters as much as the code behind it, so I included the running dashboard here too. The feedback on this enhancement highlighted the timings, tables, and screenshots, and no changes were requested, so I kept the design as submitted.

### AI Usage Disclosure

I used Claude, an AI assistant made by Anthropic, to write code for this enhancement, following the design I laid out in my enhancement plan and code review. That design called for rebuilding the project as a standalone Dash application on my own MongoDB server, adding schema validation and a compound index measured with `explain()`, moving the table and charts into aggregation pipelines, creating a read-only role, moving credentials into environment variables, adding a query allow-list, refusing empty deletes, handling outages clearly, and testing with pytest. Two additions came up while building, server-side filtering for the table's filter boxes and turning off server-side JavaScript, and I reviewed both before keeping them. I reviewed all of the code, set up the database on my own computer, ran the full pytest suite and the benchmark there, and tested the dashboard in my browser, including each rescue type, paging, sorting, and the column filters. The benchmark numbers in this narrative come from my own computer. I also used Claude to help draft and edit this narrative.

### Course Outcomes

In my enhancement plan, I planned for this enhancement to meet Outcomes 1, 2, 3, and 5, and I believe it meets all four, along with Outcome 4.

- **Outcome 1 (collaborative environments):** The setup script and the README's numbered steps mean another developer or a reviewer can rebuild the exact environment on their own computer. The outcome summary also gives Grazioso Salvare a quick view of which candidates were actually adopted or transferred, which supports the decisions it makes about which dogs to pursue.
- **Outcome 2 (communication):** The dashboard presents the results to a non-technical client in a table, two charts, and a map, while the README, the benchmark report, and this narrative explain the work to technical readers.
- **Outcome 3 (algorithmic principles and design trade-offs):** I designed the index around the queries the dashboard actually runs and measured the result with `explain()` instead of assuming it would help. The `breed_key` field and the new indexes take extra storage and add a little work to every insert, which suits a collection that is read far more often than it changes. I also considered a case-insensitive index, but MongoDB's `$regex` is not collation-aware and cannot use one efficiently (MongoDB, n.d.-b), so a stored lowercase field was the dependable choice.
- **Outcome 4 (well-founded techniques and tools):** pytest, aggregation pipelines, schema validation, and `explain()` are standard tools for professional database work.
- **Outcome 5 (security mindset):** The least-privilege roles, the query allow-list, the external credentials, the disabled server-side JavaScript, the schema validation, and the refusal of empty deletes each close a specific path an attacker or a mistake could take.

### References

MongoDB. (n.d.-a). *The ESR (equality, sort, range) guideline*. MongoDB Manual. https://www.mongodb.com/docs/manual/tutorial/equality-sort-range-guideline/

MongoDB. (n.d.-b). *$regex (query predicate operator)*. MongoDB Manual. https://www.mongodb.com/docs/manual/reference/operator/query/regex/

MongoDB. (n.d.-c). *Security checklist for self-managed deployments*. MongoDB Manual. https://www.mongodb.com/docs/manual/administration/security-checklist/

OWASP Foundation. (n.d.). *NoSQL injection*. OWASP Web Security Testing Guide. https://wstg.owasp.org/latest/11-Injection/02-NoSQL_Injection/

## Built With

**Python** · **MongoDB** · **PyMongo** · **Dash** · **Dash Leaflet** · **Plotly** · **pytest**
