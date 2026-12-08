"""
File:        tests/test_query_validator.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Unit tests for QueryValidator. These need no database: they check that the queries
             the app really uses pass, and that known injection techniques are refused.
"""

import re

import pytest
from bson.regex import Regex

import rescue_queries
from query_validator import QueryRejected, QueryValidator


@pytest.fixture()
def validator():
    return QueryValidator()


# ---------------------------------------------------------------------- allowed

@pytest.mark.parametrize('rescue_type', ['water', 'mountain', 'disaster', 'reset'])
def test_every_rescue_filter_is_allowed(validator, rescue_type):
    query = rescue_queries.rescue_filter(rescue_type)
    assert validator.validate_filter(query) is query


def test_original_cs340_filters_are_still_allowed(validator):
    # The benchmark runs these for comparison, so they must pass validation too.
    for rescue_type in ('water', 'mountain', 'disaster'):
        validator.validate_filter(rescue_queries.original_rescue_filter(rescue_type))


@pytest.mark.parametrize('query', [
    {'animal_type': 'Dog'},
    {'name': None},
    {'age_upon_outcome_in_weeks': {'$gte': 26, '$lte': 156}},
    {'outcome_type': {'$in': ['Adoption', 'Transfer']}},
    {'breed_key': {'$in': [Regex('^labrador'), re.compile('^poodle')]}},
    {'$or': [{'animal_type': 'Cat'}, {'animal_type': 'Dog'}]},
    {'name': {'$regex': 'lucy', '$options': 'i'}},
    {'outcome_subtype': {'$exists': False}},
])
def test_ordinary_queries_are_allowed(validator, query):
    validator.validate_filter(query)


# ---------------------------------------------------------------------- injection attempts

@pytest.mark.parametrize('query', [
    # Server-side JavaScript
    {'$where': 'sleep(5000) || true'},
    {'name': {'$where': 'true'}},
    {'$expr': {'$function': {'body': 'return true', 'args': [], 'lang': 'js'}}},
    {'$and': [{'$where': 'true'}]},
    # The classic login bypass: an operator where a plain value was expected
    {'name': {'$ne': ''}, 'password': {'$ne': ''}},
    # Fields that do not exist, including dotted paths and lookalikes
    {'password': 'x'},
    {'breed.0': 'x'},
    {'Breed': 'Labrador'},
    # A nested document, which shelter records never contain
    {'name': {'first': 'Lucy'}},
    # Unknown or misspelled operators
    {'name': {'$regx': 'a'}},
    {'name': {'$elemMatch': {'$eq': 'a'}}},
])
def test_injection_attempts_are_rejected(validator, query):
    with pytest.raises(QueryRejected):
        validator.validate_filter(query)


def test_rejection_is_logged(validator, caplog):
    with pytest.raises(QueryRejected):
        validator.validate_filter({'$where': 'true'})
    assert 'Query rejected' in caplog.text
    assert 'never allowed' in caplog.text


def test_long_regex_is_rejected(validator):
    # A long pattern can be crafted to take a very long time to evaluate (ReDoS).
    with pytest.raises(QueryRejected):
        validator.validate_filter({'name': {'$regex': '(a+)+' * 50}})


def test_bad_regex_options_are_rejected(validator):
    with pytest.raises(QueryRejected):
        validator.validate_filter({'name': {'$regex': 'a', '$options': 'g'}})


def test_deep_nesting_is_rejected(validator):
    query = {'animal_type': 'Dog'}
    for _ in range(10):
        query = {'$and': [query]}
    with pytest.raises(QueryRejected):
        validator.validate_filter(query)


@pytest.mark.parametrize('query', [None, [], 'animal_type', {'$or': []}, {'$or': 'x'}])
def test_malformed_filters_are_rejected(validator, query):
    with pytest.raises(QueryRejected):
        validator.validate_filter(query)


# ---------------------------------------------------------------------- documents and updates

def test_document_with_operator_key_is_rejected(validator):
    with pytest.raises(QueryRejected):
        validator.validate_document({'animal_id': 'A123456', '$set': {'x': 1}})


def test_document_with_nested_value_is_rejected(validator):
    with pytest.raises(QueryRejected):
        validator.validate_document({'animal_id': {'$gt': ''}})


@pytest.mark.parametrize('update', [
    {'$set': {'outcome_type': 'Transfer'}},
    {'$unset': {'outcome_subtype': ''}},
    {'$inc': {'age_upon_outcome_in_weeks': 1}},
])
def test_allowed_updates(validator, update):
    validator.validate_update(update)


@pytest.mark.parametrize('update', [
    {'$rename': {'name': 'owner'}},
    {'$set': {'password': 'x'}},
    {'$set': {'name': {'$where': 'true'}}},
    {'$inc': {'age_upon_outcome_in_weeks': 'ten'}},
    {'$set': {}},
])
def test_disallowed_updates(validator, update):
    with pytest.raises(QueryRejected):
        validator.validate_update(update)


# ---------------------------------------------------------------------- sorts

def test_allowed_sort(validator):
    validator.validate_sort([('breed', 1), ('age_upon_outcome_in_weeks', -1)])


@pytest.mark.parametrize('sort', [[('password', 1)], [('breed', 2)], [('breed', True)],
                                  ['breed'], 'breed'])
def test_disallowed_sort(validator, sort):
    with pytest.raises(QueryRejected):
        validator.validate_sort(sort)
