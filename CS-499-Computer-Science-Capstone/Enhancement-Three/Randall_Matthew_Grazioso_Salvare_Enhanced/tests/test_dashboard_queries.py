"""
File:        tests/test_dashboard_queries.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Checks the enhanced queries against the original ones and against the source CSV,
             so the speed-up is shown to come without any change in which dogs are found.
"""

import pytest

import rescue_queries

RESCUE_TYPES = ['water', 'mountain', 'disaster']


def _rec_nums(shelter, query):
    return sorted(doc['rec_num'] for doc in shelter.read(query, projection={'rec_num': 1}))


@pytest.mark.parametrize('rescue_type', RESCUE_TYPES + ['reset'])
def test_new_filters_find_exactly_the_same_records_as_cs340(dashboard_shelter, rescue_type):
    new = _rec_nums(dashboard_shelter, rescue_queries.rescue_filter(rescue_type))
    original = _rec_nums(dashboard_shelter, rescue_queries.original_rescue_filter(rescue_type))
    assert new == original
    assert new  # every rescue type has candidates in this data set


@pytest.mark.parametrize('rescue_type', RESCUE_TYPES)
def test_new_filters_use_the_index_without_wasted_reads(dashboard_shelter, rescue_type):
    query = rescue_queries.rescue_filter(rescue_type)
    stats = dashboard_shelter.collection.find(query).explain()['executionStats']
    # Every document MongoDB had to load was one it returned: the index did all the narrowing.
    assert stats['totalDocsExamined'] == stats['nReturned']


@pytest.mark.parametrize('rescue_type', RESCUE_TYPES)
def test_totals_and_breeds_match_the_source_csv(dashboard_shelter, csv_frame, rescue_type):
    breeds, sex, low, high = rescue_queries.RESCUE_TYPES[rescue_type]
    pattern = '^(?:' + '|'.join(breeds) + ')'
    expected = csv_frame[
        (csv_frame['animal_type'] == 'Dog')
        & csv_frame['breed'].str.contains(pattern, case=False, regex=True)
        & (csv_frame['sex_upon_outcome'] == sex)
        & csv_frame['age_upon_outcome_in_weeks'].between(low, high)
    ]
    page = dashboard_shelter.dashboard_page(rescue_queries.rescue_filter(rescue_type))
    assert page['total'] == len(expected)
    top_counts = expected['breed'].value_counts()
    for breed, count in page['breeds']:
        assert top_counts[breed] == count


def test_unfiltered_total_matches_the_csv(dashboard_shelter, csv_frame):
    assert dashboard_shelter.dashboard_page({})['total'] == len(csv_frame)


def test_paging_covers_every_record_once(dashboard_shelter):
    query = rescue_queries.rescue_filter('disaster')
    page_size = 7
    total = dashboard_shelter.dashboard_page(query, page_size=page_size)['total']
    seen = []
    for page in range(-(-total // page_size)):
        rows = dashboard_shelter.dashboard_page(query, page=page, page_size=page_size)['rows']
        seen.extend(row['animal_id'] + row['datetime'] for row in rows)
    assert len(seen) == total == len(set(seen))
