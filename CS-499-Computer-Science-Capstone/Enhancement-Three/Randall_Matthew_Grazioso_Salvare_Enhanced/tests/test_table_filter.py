"""
File:        tests/test_table_filter.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Unit tests for turning the table's filter boxes and sort arrows into MongoDB
             conditions, including text a user might type to try to break the query.
"""

import re

import table_filter
from query_validator import QueryValidator


def test_empty_filter_gives_no_conditions():
    assert table_filter.parse_filter_query('') == ([], [])
    assert table_filter.parse_filter_query(None) == ([], [])


def test_text_contains_is_case_insensitive_and_escaped():
    conditions, problems = table_filter.parse_filter_query('{breed} icontains "Lab (mix)"')
    assert problems == []
    assert conditions == [{'breed': {'$regex': re.escape('Lab (mix)'), '$options': 'i'}}]


def test_numeric_comparison():
    conditions, _ = table_filter.parse_filter_query('{age_upon_outcome_in_weeks} >= 26')
    assert conditions == [{'age_upon_outcome_in_weeks': {'$gte': 26.0}}]


def test_several_parts_are_combined():
    conditions, problems = table_filter.parse_filter_query(
        '{name} icontains lucy && {location_lat} < 30.5')
    assert problems == []
    assert len(conditions) == 2


def test_numeric_column_with_text_is_reported():
    conditions, problems = table_filter.parse_filter_query('{location_lat} > north')
    assert conditions == []
    assert 'needs a number' in problems[0]


def test_hidden_or_unknown_columns_are_refused():
    for text in ('{breed_key} icontains lab', '{password} = x', '{$where} = 1'):
        conditions, problems = table_filter.parse_filter_query(text)
        assert conditions == [] and problems


def test_operator_text_typed_into_a_box_stays_a_literal():
    # Someone typing MongoDB syntax into a filter box only searches for that text.
    conditions, problems = table_filter.parse_filter_query(
        '{name} icontains {"$where": "sleep(5000)"}')
    assert problems == []
    pattern = conditions[0]['name']['$regex']
    assert pattern == re.escape('{"$where": "sleep(5000)"}')
    QueryValidator().validate_filter({'$and': conditions})


def test_every_parsed_condition_passes_the_validator():
    text = ('{breed} icontains retriever && {name} ne Max && {sex_upon_outcome} ieq "intact male"'
            ' && {age_upon_outcome_in_weeks} <= 300 && {datetime} datestartswith 2016')
    conditions, problems = table_filter.parse_filter_query(text)
    assert problems == [] and len(conditions) == 5
    QueryValidator().validate_filter({'$and': conditions})


def test_overlong_value_is_reported():
    conditions, problems = table_filter.parse_filter_query('{name} icontains ' + 'a' * 100)
    assert conditions == [] and problems


def test_sort_by_keeps_only_display_columns():
    sort_by = [{'column_id': 'breed', 'direction': 'asc'},
               {'column_id': 'breed_key', 'direction': 'desc'},
               {'column_id': 'age_upon_outcome_in_weeks', 'direction': 'desc'}]
    assert table_filter.parse_sort_by(sort_by) == [('breed', 1),
                                                   ('age_upon_outcome_in_weeks', -1)]
