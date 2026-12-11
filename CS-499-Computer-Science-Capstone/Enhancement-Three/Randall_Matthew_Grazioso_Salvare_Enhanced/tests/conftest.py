"""
File:        tests/conftest.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Shared pytest fixtures: connections for each account, and a separate test database
             so the CRUD tests can insert and delete freely without touching the real records.

The tests need the project's MongoDB server running and setup_database.py run once, the same as
the dashboard. Tests that need the server are skipped, with a message saying why, if it cannot
be reached. The validator and table-filter tests need no database at all.
"""

import sys
from dataclasses import replace
from pathlib import Path

import pytest
from pymongo import MongoClient
from pymongo.errors import PyMongoError

# Make the project folder importable when pytest is run from it or from the tests folder.
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import config  # noqa: E402
import setup_database  # noqa: E402
import shelter_schema  # noqa: E402
from CRUD_Python_Module import AnimalShelter  # noqa: E402

TEST_DATABASE = 'aac_test'


@pytest.fixture(scope='session')
def settings():
    """The connection settings, read once from the environment for the whole test session."""
    return config.Settings.from_environment()


def _connect_or_skip(account_factory, settings):
    """Connect with the given account, or skip the test if MongoDB is not running."""
    try:
        account = account_factory()
        shelter = AnimalShelter(account.username, account.password, settings=settings,
                                timeout_ms=2000)
        shelter.check_connection()
        return shelter
    except (config.ConfigurationError, PyMongoError, RuntimeError) as error:
        pytest.skip(f'MongoDB is not available for this test ({error}). Start it with '
                    'start_mongodb.bat and run setup_database.py first.')


@pytest.fixture(scope='session')
def dashboard_shelter(settings):
    """The real collection, through the read-only dashboard account."""
    shelter = _connect_or_skip(config.dashboard_account, settings)
    yield shelter
    shelter.close()


@pytest.fixture(scope='session')
def editor_shelter(settings):
    """The real collection, through the read/write editor account."""
    shelter = _connect_or_skip(config.editor_account, settings)
    yield shelter
    shelter.close()


@pytest.fixture()
def test_shelter(settings):
    """A fresh aac_test.animals collection with the same schema and indexes as the real one.

    Built with the administrator account, because the two app accounts are deliberately limited
    to aac.animals and cannot create other collections. Dropped again after each test.
    """
    try:
        admin = config.admin_account()
        client = MongoClient(settings.host, settings.port, username=admin.username,
                             password=admin.password, authSource=settings.auth_source,
                             serverSelectionTimeoutMS=2000)
        client.admin.command('usersInfo')
    except (config.ConfigurationError, PyMongoError) as error:
        pytest.skip(f'MongoDB is not available for this test ({error}).')

    test_settings = replace(settings, database=TEST_DATABASE)
    collection = setup_database.create_collection(client, test_settings)
    setup_database.create_indexes(collection)
    shelter = AnimalShelter(admin.username, admin.password, settings=test_settings)
    yield shelter
    shelter.close()
    client.drop_database(TEST_DATABASE)
    client.close()


def make_record(rec_num, **overrides):
    """A valid shelter record for tests, with any field replaced through keyword arguments."""
    record = {
        'rec_num': rec_num,
        'animal_id': f'A{900000 + rec_num:06d}',
        'animal_type': 'Dog',
        'breed': 'Labrador Retriever Mix',
        'color': 'Black',
        'name': f'Test Dog {rec_num}',
        'sex_upon_outcome': 'Intact Female',
        'age_upon_outcome': '1 year',
        'age_upon_outcome_in_weeks': 52.0,
        'date_of_birth': '2015-01-01',
        'datetime': '2016-01-01 10:00:00',
        'monthyear': '2016-01-01T10:00:00',
        'outcome_type': 'Adoption',
        'outcome_subtype': '',
        'location_lat': 30.5,
        'location_long': -97.5,
    }
    record.update(overrides)
    return record


@pytest.fixture()
def record_factory():
    """A helper that builds a valid shelter record, with any fields the test wants to change."""
    return make_record


@pytest.fixture(scope='session')
def csv_frame():
    """The original CSV as a DataFrame, used to check the database against the source data."""
    import pandas as pd
    frame = pd.read_csv(setup_database.CSV_PATH)
    # The one record the schema rejects (negative age) is not in the database either.
    return frame[frame['age_upon_outcome_in_weeks'] >= 0]


@pytest.fixture(scope='session')
def display_columns():
    """The columns the dashboard table shows."""
    return shelter_schema.DISPLAY_COLUMNS
