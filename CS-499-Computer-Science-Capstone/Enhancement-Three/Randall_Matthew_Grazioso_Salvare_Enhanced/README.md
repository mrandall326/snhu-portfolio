# Grazioso Salvare Dashboard (Enhanced)

**CS 499 Computer Science Capstone, Enhancement Three: Databases**
Matthew Randall, Southern New Hampshire University, November 2026

This is my CS 340 Project Two dashboard, rebuilt for the databases category of my ePortfolio.
Grazioso Salvare trains dogs for search and rescue. The dashboard filters about 10,000 Austin
Animal Center outcome records by rescue type and shows the matching dogs in a table, a breed chart,
an outcome summary and a map.

The original ran only inside SNHU's Codio lab as a Jupyter notebook. This version is a standalone
Dash application on a MongoDB server I configure myself, with the database doing the work and
locked down to what each part of the app needs.

## What changed

| Area | CS 340 version | Enhanced version |
|---|---|---|
| Environment | JupyterDash notebook inside Codio | Standalone Dash app (`app.py`), own MongoDB server with logins required |
| Setup | Typed by hand in the Codio terminal | `setup_database.py` builds everything and can be re-run |
| Data quality | No validation | `$jsonSchema` validator on the collection (required fields, types, ID format, age and location ranges) |
| Breed search | Case-insensitive regex that reads every record | Lowercase `breed_key` with anchored prefixes that use the index |
| Indexes | None that fit the filters | Compound `rescue_filter` index (equality fields, then ranges) and a `table_order` index for paging |
| Data loading | All 10,000 records into pandas at startup | One aggregation pipeline returns one page of rows plus the chart counts |
| Accounts | One account with read/write on the whole database | Read-only `dashboard_reader` role for the dashboard, `shelter_editor` for maintenance, both limited to `aac.animals` |
| Credentials | Password typed in the notebook | `.env` file, kept out of Git |
| Query safety | Any dictionary passed straight to MongoDB | `QueryValidator` allow-list for fields, operators and values. Free-text filters are escaped. Server-side JavaScript turned off (`--noscripting`) |
| Deletes | `delete({})` would remove every record | Empty filters refused for delete and update |
| Outages | Showed as "0 matching records" | Message bar explains the database is unavailable |
| Tests | None | 106 pytest tests |

The measured effect of the index and query changes is in
[`reports/benchmark_results.md`](reports/benchmark_results.md).

## Running it on Windows

You need Python 3.10 or newer and
[MongoDB Community Server](https://www.mongodb.com/try/download/community).

1. **Install the Python packages.** In a terminal in this folder:
   ```
   py -m pip install -r requirements.txt
   ```
2. **Create `.env`.** Copy `.env.example` to `.env` and replace each `change-me` with a password.
3. **Start the project's MongoDB server.** Double-click `start_mongodb.bat` and leave its window
   open. It runs on port 27018 with logins required, separate from any MongoDB service already
   on the default port 27017.
4. **Build the database** (first time, or to reset it):
   ```
   py setup_database.py
   ```
   This creates the administrator, the two roles and their accounts, the validated collection,
   the records and the indexes. One record is refused by the schema because its outcome date is
   before its birth date, which gives a negative age. It is listed in `reports/rejected_records.csv`.
5. **Start the dashboard:**
   ```
   py app.py
   ```
   Then open http://127.0.0.1:8050.

## Tests and benchmark

```
py -m pytest
py benchmark_queries.py --scale 10
```

The tests need the server from step 3 running. They use a separate `aac_test` database for
anything that writes, so the real records are never changed.

## Project layout

| File | Purpose |
|---|---|
| `app.py` | The dashboard (layout and callbacks) |
| `CRUD_Python_Module.py` | `AnimalShelter` CRUD class and the dashboard aggregation pipeline |
| `query_validator.py` | Allow-list validation for filters, documents, updates and sorts |
| `rescue_queries.py` | The three rescue-type filters, plus the original CS 340 versions for comparison |
| `table_filter.py` | Turns the table's filter boxes and sort arrows into safe MongoDB conditions |
| `shelter_schema.py` | Field list, `$jsonSchema` validator and index definitions |
| `config.py` | Reads settings and credentials from `.env` |
| `setup_database.py` | Builds the accounts, collection, records and indexes |
| `benchmark_queries.py` | `explain()` and timing comparison, written to `reports/` |
| `start_mongodb.bat` | Starts the project's MongoDB server |
| `tests/` | pytest tests |
| `data/aac_shelter_outcomes.csv` | Austin Animal Center outcomes data set (as provided in CS 340) |
| `assets/` | Grazioso Salvare logo |
