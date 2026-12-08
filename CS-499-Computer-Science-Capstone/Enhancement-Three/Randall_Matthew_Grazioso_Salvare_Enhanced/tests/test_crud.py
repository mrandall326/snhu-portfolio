"""
File:        tests/test_crud.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Tests for AnimalShelter's create, read, update and delete methods, run against the
             separate aac_test database. They confirm the return values from the CS 340
             specification still hold and that the new safeguards work.
"""

import pytest

from CRUD_Python_Module import AnimalShelter, DatabaseUnavailable
from query_validator import QueryRejected


# ---------------------------------------------------------------------- create

def test_create_returns_true_and_fills_breed_key(test_shelter, record_factory):
    assert test_shelter.create(record_factory(1, breed='Golden Retriever')) is True
    saved = test_shelter.read({'rec_num': 1})[0]
    assert saved['breed_key'] == 'golden retriever'


def test_create_leaves_the_callers_dictionary_alone(test_shelter, record_factory):
    record = record_factory(2)
    test_shelter.create(record)
    assert '_id' not in record and 'breed_key' not in record


def test_create_refused_by_schema_returns_false(test_shelter, record_factory):
    # Negative age, latitude outside the Austin area, and a malformed animal ID.
    assert test_shelter.create(record_factory(3, age_upon_outcome_in_weeks=-1.0)) is False
    assert test_shelter.create(record_factory(4, location_lat=97.5)) is False
    assert test_shelter.create(record_factory(5, animal_id='12345')) is False
    assert test_shelter.read({}) == []


def test_create_none_raises(test_shelter):
    with pytest.raises(ValueError):
        test_shelter.create(None)


def test_create_with_operator_is_rejected_before_reaching_mongodb(test_shelter, record_factory):
    with pytest.raises(QueryRejected):
        test_shelter.create(record_factory(6, name={'$gt': ''}))


# ---------------------------------------------------------------------- read

def test_read_returns_a_list_of_every_match(test_shelter, record_factory):
    for number in range(10, 15):
        test_shelter.create(record_factory(number))
    results = test_shelter.read({'animal_type': 'Dog'})
    assert isinstance(results, list) and len(results) == 5


def test_read_with_sort_projection_and_limit(test_shelter, record_factory):
    for number in (21, 23, 22):
        test_shelter.create(record_factory(number))
    results = test_shelter.read({}, projection={'_id': 0, 'rec_num': 1},
                                sort=[('rec_num', -1)], limit=2)
    assert results == [{'rec_num': 23}, {'rec_num': 22}]


def test_read_rejects_injection(test_shelter):
    with pytest.raises(QueryRejected):
        test_shelter.read({'$where': 'true'})


def test_read_none_raises(test_shelter):
    with pytest.raises(ValueError):
        test_shelter.read(None)


# ---------------------------------------------------------------------- update

def test_update_returns_modified_count(test_shelter, record_factory):
    for number in (30, 31):
        test_shelter.create(record_factory(number))
    assert test_shelter.update({'rec_num': {'$in': [30, 31]}},
                               {'outcome_type': 'Transfer'}) == 2
    # Matching records that already hold the value are not counted as modified.
    assert test_shelter.update({'rec_num': 30}, {'$set': {'outcome_type': 'Transfer'}}) == 0


def test_update_keeps_breed_key_in_step(test_shelter, record_factory):
    test_shelter.create(record_factory(32))
    test_shelter.update({'rec_num': 32}, {'breed': 'Bloodhound'})
    assert test_shelter.read({'rec_num': 32})[0]['breed_key'] == 'bloodhound'


def test_update_that_breaks_the_schema_changes_nothing(test_shelter, record_factory):
    test_shelter.create(record_factory(33))
    assert test_shelter.update({'rec_num': 33}, {'location_long': 200.0}) == 0
    assert test_shelter.read({'rec_num': 33})[0]['location_long'] == -97.5


def test_update_with_empty_filter_is_refused(test_shelter):
    with pytest.raises(ValueError):
        test_shelter.update({}, {'outcome_type': 'Transfer'})


def test_update_with_disallowed_operator_is_rejected(test_shelter):
    with pytest.raises(QueryRejected):
        test_shelter.update({'rec_num': 1}, {'$rename': {'name': 'x'}})


# ---------------------------------------------------------------------- delete

def test_delete_returns_deleted_count(test_shelter, record_factory):
    for number in (40, 41, 42):
        test_shelter.create(record_factory(number))
    assert test_shelter.delete({'rec_num': {'$gte': 41}}) == 2
    assert len(test_shelter.read({})) == 1


def test_delete_with_empty_filter_is_refused(test_shelter, record_factory):
    test_shelter.create(record_factory(43))
    with pytest.raises(ValueError):
        test_shelter.delete({})
    assert len(test_shelter.read({})) == 1


def test_delete_none_raises(test_shelter):
    with pytest.raises(ValueError):
        test_shelter.delete(None)


def test_delete_with_injection_is_rejected(test_shelter, record_factory):
    test_shelter.create(record_factory(44))
    with pytest.raises(QueryRejected):
        test_shelter.delete({'name': {'$ne': ''}, '$where': 'true'})
    assert len(test_shelter.read({})) == 1


# ---------------------------------------------------------------------- dashboard_page

def test_dashboard_page_pages_counts_and_groups(test_shelter, record_factory):
    breeds = ['Bloodhound'] * 3 + ['Rottweiler'] * 2 + ['Poodle Mix']
    for number, breed in enumerate(breeds, start=50):
        test_shelter.create(record_factory(number, breed=breed,
                                           outcome_type='Adoption' if number % 2 else ''))
    page = test_shelter.dashboard_page({}, page=1, page_size=4)
    assert page['total'] == 6
    assert len(page['rows']) == 2  # the second page of four holds the last two records
    assert page['breeds'][:2] == [('Bloodhound', 3), ('Rottweiler', 2)]
    assert page['other_breeds'] == 0
    assert dict(page['outcomes']) == {'Adoption': 3, 'Not recorded': 3}
    # Internal fields are never sent to the table.
    assert {'_id', 'breed_key', 'rec_num'}.isdisjoint(page['rows'][0])


def test_dashboard_page_rejects_bad_paging(test_shelter):
    with pytest.raises(ValueError):
        test_shelter.dashboard_page({}, page=-1)
    with pytest.raises(ValueError):
        test_shelter.dashboard_page({}, page_size=1000)


def test_dashboard_page_rejects_injection(test_shelter):
    with pytest.raises(QueryRejected):
        test_shelter.dashboard_page({'$where': 'true'})


# ---------------------------------------------------------------------- connection

def test_unreachable_server_raises_database_unavailable(settings):
    # Port 1 has nothing listening, which stands in for a server that is down.
    from dataclasses import replace
    shelter = AnimalShelter('nobody', 'nothing', settings=replace(settings, port=1),
                            timeout_ms=300)
    with pytest.raises(DatabaseUnavailable):
        shelter.check_connection()
    with pytest.raises(DatabaseUnavailable):
        shelter.read({})


def test_wrong_password_raises_database_unavailable(settings, dashboard_shelter):
    shelter = AnimalShelter('dashboard', 'definitely-not-the-password', settings=settings,
                            timeout_ms=2000)
    with pytest.raises(DatabaseUnavailable):
        shelter.check_connection()


def test_missing_credentials_raise_value_error():
    with pytest.raises(ValueError):
        AnimalShelter('', 'x')
