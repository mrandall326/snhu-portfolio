"""
File:        benchmark_queries.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Measures the rescue queries and the dashboard's data loading before and after the
             enhancement, using MongoDB's explain("executionStats") output and wall-clock timing,
             and writes the results to reports/benchmark_results.md.

Three versions of each rescue query are compared:

  A. CS 340 as built: the original case-insensitive regex filter with no index that fits it, so
     MongoDB reads every record (a collection scan). Forced here with hint({'$natural': 1}).
  B. The original filter with the new compound index available. This shows that an index alone
     is not enough: MongoDB can use the animal_type and sex_upon_outcome part of the index, but
     not the case-insensitive breed pattern, so it still loads every intact male or female dog.
  C. The enhanced filter (lowercase breed_key with anchored prefixes) with the compound index.
     The index narrows to the exact matches, so documents examined equals documents returned.

The number that matters most is "documents examined". Timing on 10,000 records is a fraction of a
millisecond either way and varies from run to run, but the number of records read grows directly
with the size of the collection. Running with --scale 10 copies the data ten times into a
separate benchmark database (using the administrator account) to show how each version grows.

Run from the project folder:   python benchmark_queries.py            (the real collection)
                               python benchmark_queries.py --scale 10 (also 100,000 records)
"""

import argparse
import statistics
import time
from dataclasses import replace
from datetime import datetime

import pandas as pd
from pymongo import MongoClient

import config
import rescue_queries
import setup_database
from CRUD_Python_Module import AnimalShelter

RUNS = 25
RESULTS_PATH = config.PROJECT_DIR / 'reports' / 'benchmark_results.md'
BENCHMARK_DATABASE = 'aac_benchmark'


def explain_find(collection, query, hint=None):
    """executionStats for a find(), plus the winning plan's index name (or COLLSCAN)."""
    cursor = collection.find(query)
    if hint is not None:
        cursor = cursor.hint(hint)
    explanation = cursor.explain()
    stats = explanation['executionStats']
    return {
        'plan': _plan_name(explanation['queryPlanner']['winningPlan']),
        'returned': stats['nReturned'],
        'docs': stats['totalDocsExamined'],
        'keys': stats['totalKeysExamined'],
    }


def _plan_name(plan):
    """Walk the plan tree to the stage that reads data: an index name or COLLSCAN."""
    while plan:
        if plan.get('stage') == 'IXSCAN':
            return f"IXSCAN {plan.get('indexName')}"
        if plan.get('stage') == 'COLLSCAN':
            return 'COLLSCAN'
        plan = plan.get('inputStage') or (plan.get('inputStages') or [None])[0] \
            or plan.get('queryPlan')
    return 'unknown'


def median_ms(action, runs=RUNS):
    """Median wall-clock time of action() in milliseconds, after one warm-up run."""
    action()
    samples = []
    for _ in range(runs):
        start = time.perf_counter()
        action()
        samples.append((time.perf_counter() - start) * 1000)
    return statistics.median(samples)


def benchmark_rescue_queries(collection):
    """Rows of results for versions A, B and C of each rescue type."""
    rows = []
    for rescue_type in ('water', 'mountain', 'disaster'):
        original = rescue_queries.original_rescue_filter(rescue_type)
        enhanced = rescue_queries.rescue_filter(rescue_type)
        versions = (
            ('A. CS 340 filter, no fitting index', original, {'$natural': 1}),
            ('B. CS 340 filter, new index', original, None),
            ('C. Enhanced filter, new index', enhanced, None),
        )
        for label, query, hint in versions:
            result = explain_find(collection, query, hint)

            def run(query=query, hint=hint):
                """Run the query once and return every match, including reading the results."""
                cursor = collection.find(query)
                if hint is not None:
                    cursor = cursor.hint(hint)
                return list(cursor)

            result.update(rescue=rescue_queries.RESCUE_LABELS[rescue_type], version=label,
                          ms=median_ms(run))
            rows.append(result)
    return rows


def benchmark_dashboard_load(shelter):
    """Compare how the dashboard gets its unfiltered first screen, before and after.

    Before: read({}) returns every record, which the notebook turned into a DataFrame and
            counted breeds from in pandas.
    After:  dashboard_page({}) returns one page of 10 rows plus the counts, computed in MongoDB.
    """
    def before():
        """Load every record into pandas and count the breeds, the way the CS 340 notebook did."""
        frame = pd.DataFrame.from_records(shelter.read({}))
        frame['breed'].value_counts()
        return len(frame)

    def after():
        """Ask MongoDB for one page of rows plus the chart counts, as the dashboard does now."""
        return shelter.dashboard_page({}, page=0, page_size=10)

    return [
        {'approach': 'CS 340: read every record into pandas, count breeds in Python',
         'transferred': before(), 'ms': median_ms(before, runs=10)},
        {'approach': 'Enhanced: one aggregation pipeline, one page of rows',
         'transferred': len(after()['rows']), 'ms': median_ms(after, runs=10)},
    ]


def build_scaled_copy(settings, factor):
    """Copy the records factor times into aac_benchmark.animals, with the same indexes.

    Uses the administrator account, since the app accounts can only see aac.animals. The copy
    is dropped when the benchmark finishes.
    """
    admin = config.admin_account()
    client = MongoClient(settings.host, settings.port, username=admin.username,
                         password=admin.password, authSource=settings.auth_source)
    client.drop_database(BENCHMARK_DATABASE)
    source = list(client[settings.database][settings.collection].find({}, {'_id': 0}))
    target = client[BENCHMARK_DATABASE]['animals']
    # rec_num must stay unique, so each copy is offset past the highest number in the original.
    offset = max(doc['rec_num'] for doc in source)
    for copy_number in range(factor):
        target.insert_many([{**doc, 'rec_num': doc['rec_num'] + copy_number * offset}
                            for doc in source])
    setup_database.create_indexes(target)
    return client, target


def markdown_table(rows, columns):
    """Format rows as a Markdown table, with a (title, formatter) pair per column."""
    header = '| ' + ' | '.join(title for title, _ in columns) + ' |'
    rule = '|' + '|'.join('---' for _ in columns) + '|'
    lines = [header, rule]
    for row in rows:
        lines.append('| ' + ' | '.join(fmt(row) for _, fmt in columns) + ' |')
    return '\n'.join(lines)


RESCUE_COLUMNS = [
    ('Rescue type', lambda r: r['rescue']),
    ('Version', lambda r: r['version']),
    ('Plan', lambda r: r['plan']),
    ('Returned', lambda r: f"{r['returned']:,}"),
    ('Docs examined', lambda r: f"{r['docs']:,}"),
    ('Keys examined', lambda r: f"{r['keys']:,}"),
    ('Median time (ms)', lambda r: f"{r['ms']:.2f}"),
]
LOAD_COLUMNS = [
    ('Approach', lambda r: r['approach']),
    ('Records sent to Python', lambda r: f"{r['transferred']:,}"),
    ('Median time (ms)', lambda r: f"{r['ms']:.2f}"),
]


def main():
    """Run every benchmark, print the results, and save them to reports/benchmark_results.md."""
    parser = argparse.ArgumentParser(description=__doc__.split('\n\n')[0])
    parser.add_argument('--scale', type=int, default=0,
                        help='also benchmark a copy of the data this many times larger')
    args = parser.parse_args()

    settings = config.Settings.from_environment()
    account = config.dashboard_account()
    shelter = AnimalShelter(account.username, account.password, settings=settings)
    shelter.check_connection()
    count = shelter.collection.count_documents({})

    sections = [
        '# Benchmark results',
        f'Run on {datetime.now():%B %d, %Y at %I:%M %p}. Each time is the median of {RUNS} '
        'runs after a warm-up run.',
        f'## Rescue queries on {count:,} records (aac.animals)',
        markdown_table(benchmark_rescue_queries(shelter.collection), RESCUE_COLUMNS),
        '## Loading the unfiltered dashboard',
        markdown_table(benchmark_dashboard_load(shelter), LOAD_COLUMNS),
    ]
    shelter.close()

    if args.scale > 1:
        client, scaled = build_scaled_copy(settings, args.scale)
        try:
            sections += [
                f'## Rescue queries on {scaled.count_documents({}):,} records '
                f'({args.scale} copies of the data)',
                markdown_table(benchmark_rescue_queries(scaled), RESCUE_COLUMNS),
            ]
            scaled_shelter = AnimalShelter(config.admin_account().username,
                                           config.admin_account().password,
                                           settings=replace(settings,
                                                            database=BENCHMARK_DATABASE))
            sections += ['## Loading the unfiltered dashboard (scaled copy)',
                         markdown_table(benchmark_dashboard_load(scaled_shelter), LOAD_COLUMNS)]
            scaled_shelter.close()
        finally:
            client.drop_database(BENCHMARK_DATABASE)
            client.close()

    RESULTS_PATH.parent.mkdir(exist_ok=True)
    RESULTS_PATH.write_text('\n\n'.join(sections) + '\n', encoding='utf-8')
    print('\n\n'.join(sections))
    print(f'\nSaved to {RESULTS_PATH}')


if __name__ == '__main__':
    main()
