"""
File:        tests/test_security_roles.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Confirms the least-privilege roles are enforced by MongoDB itself. These tests go
             around the AnimalShelter class and call the driver directly, the way an attacker
             who found a flaw in the app would, to show the database still refuses.
"""

import pytest
from pymongo.errors import OperationFailure

UNAUTHORIZED = 13


def test_dashboard_account_can_read(dashboard_shelter):
    assert dashboard_shelter.collection.count_documents({}) > 0


@pytest.mark.parametrize('attempt', [
    lambda c: c.insert_one({'animal_id': 'A000001'}),
    lambda c: c.update_many({}, {'$set': {'name': 'x'}}),
    lambda c: c.delete_many({'animal_id': 'A000001'}),
    lambda c: c.drop(),
    lambda c: c.create_index('name'),
])
def test_dashboard_account_cannot_change_anything(dashboard_shelter, attempt):
    with pytest.raises(OperationFailure) as error:
        attempt(dashboard_shelter.collection)
    assert error.value.code == UNAUTHORIZED


def test_dashboard_account_cannot_write_with_an_aggregation(dashboard_shelter):
    # $out writes a pipeline's results to a collection. Without insert rights it is refused.
    with pytest.raises(OperationFailure):
        list(dashboard_shelter.collection.aggregate([{'$match': {}},
                                                     {'$out': 'stolen_copy'}]))


def test_dashboard_account_cannot_see_other_collections(dashboard_shelter):
    with pytest.raises(OperationFailure):
        dashboard_shelter.database['other_collection'].find_one({})
    with pytest.raises(OperationFailure):
        dashboard_shelter.client.admin.command('usersInfo')


def test_editor_account_can_write_but_only_to_animals(editor_shelter, record_factory):
    record = record_factory(999_001, animal_id='A999001')
    try:
        assert editor_shelter.create(record) is True
        assert editor_shelter.delete({'rec_num': 999_001}) == 1
    finally:
        editor_shelter.collection.delete_many({'rec_num': 999_001})
    with pytest.raises(OperationFailure):
        editor_shelter.database['other_collection'].insert_one({'x': 1})
    with pytest.raises(OperationFailure):
        editor_shelter.collection.drop()


def test_schema_validation_is_on_for_the_real_collection(editor_shelter, record_factory):
    bad = record_factory(999_002, animal_id='A999002', age_upon_outcome_in_weeks=-3.0)
    try:
        assert editor_shelter.create(bad) is False
    finally:
        editor_shelter.collection.delete_many({'rec_num': 999_002})


def test_server_side_javascript_is_turned_off(editor_shelter):
    # start_mongodb.bat runs the server with --noscripting. Even if a $where query got past the
    # QueryValidator (here the driver is called directly), the server cannot run it.
    with pytest.raises(OperationFailure):
        editor_shelter.collection.find_one({'$where': 'true'})
