"""
File:        setup_database.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Builds the database from scratch on a MongoDB server that requires a login:
             creates the administrator (first run only), the two least-privilege roles and
             their accounts, the animals collection with schema validation, the shelter records
             from the CSV file, and the indexes.

In CS 340 all of this was done by hand in the Codio terminal (mongoimport, then createUser in the
mongo shell), and the account the dashboard used had readWrite on the whole aac database. Doing
it in one script means the setup can be repeated exactly, reviewed, and kept in version control.

Run it from the project folder after starting the server with start_mongodb.bat:

    python setup_database.py

It is safe to run again. Each run rebuilds the animals collection from the CSV file and resets
the two accounts' passwords to the values in .env.
"""

import csv
import logging
import sys
from pathlib import Path

from pymongo import MongoClient
from pymongo.errors import BulkWriteError, CollectionInvalid, OperationFailure

import config
import shelter_schema

logging.basicConfig(level=logging.INFO, format='%(message)s')
log = logging.getLogger('setup')

CSV_PATH = config.PROJECT_DIR / 'data' / 'aac_shelter_outcomes.csv'
REJECTED_PATH = config.PROJECT_DIR / 'reports' / 'rejected_records.csv'

# Least-privilege roles. Each is limited to the one collection the app uses, rather than the
# built-in read/readWrite roles, which cover every collection in the database.
DASHBOARD_ROLE = 'dashboard_reader'
EDITOR_ROLE = 'shelter_editor'


def role_definitions(settings):
    """The two custom roles, scoped to aac.animals only."""
    resource = {'db': settings.database, 'collection': settings.collection}
    return {
        # find is the only action needed for both find() and aggregate(). Without insert,
        # update or remove, a write attempted through this account fails on the server, no
        # matter what the application code does.
        DASHBOARD_ROLE: [{'resource': resource, 'actions': ['find']}],
        EDITOR_ROLE: [{'resource': resource,
                       'actions': ['find', 'insert', 'update', 'remove']}],
    }


# ---------------------------------------------------------------------- step 1: administrator

def connect_as_admin(settings, admin):
    """Log in as the administrator, creating that account first if the server has no users.

    A new MongoDB server started with authorization turned on has no accounts. MongoDB's
    "localhost exception" allows exactly one thing in that state: creating the first user, and
    only from the same computer. This function uses it once, and afterwards every connection
    has to log in.
    """
    client = MongoClient(settings.host, settings.port, username=admin.username,
                         password=admin.password, authSource='admin',
                         serverSelectionTimeoutMS=5000)
    try:
        client.admin.command('ping')
        client.admin.command('usersInfo')  # needs a successful login, unlike ping
        log.info('Logged in as the administrator (%s).', admin.username)
        return client
    except OperationFailure as error:
        if error.code != 18:  # 18 = authentication failed
            raise
        client.close()

    log.info('The administrator account does not exist yet. Creating it...')
    anonymous = MongoClient(settings.host, settings.port, serverSelectionTimeoutMS=5000)
    try:
        anonymous.admin.command('createUser', admin.username, pwd=admin.password,
                                roles=[{'role': 'root', 'db': 'admin'}])
    except OperationFailure as error:
        sys.exit('Could not log in as the administrator, and the server already has users, so '
                 'a new administrator cannot be created.\nCheck MONGO_ADMIN_USER and '
                 f'MONGO_ADMIN_PASSWORD in .env. (MongoDB said: {error.details.get("errmsg")})')
    finally:
        anonymous.close()
    return connect_as_admin(settings, admin)


# ---------------------------------------------------------------------- step 2: roles, users

def create_roles_and_users(client, settings):
    """Create or refresh the two roles and their accounts in the admin database."""
    admin_db = client.admin
    existing_roles = {r['role'] for r in admin_db.command('rolesInfo')['roles']}
    for role, privileges in role_definitions(settings).items():
        if role in existing_roles:
            admin_db.command('updateRole', role, privileges=privileges, roles=[])
        else:
            admin_db.command('createRole', role, privileges=privileges, roles=[])
        log.info('Role %s can do %s on %s.%s.', role, privileges[0]['actions'],
                 settings.database, settings.collection)

    accounts = ((config.editor_account(), EDITOR_ROLE),
                (config.dashboard_account(), DASHBOARD_ROLE))
    existing_users = {u['user'] for u in admin_db.command('usersInfo')['users']}
    for account, role in accounts:
        roles = [{'role': role, 'db': 'admin'}]
        if account.username in existing_users:
            # Re-running the setup resets the password and removes any extra roles someone
            # may have added by hand, so the account always matches this script.
            admin_db.command('updateUser', account.username, pwd=account.password, roles=roles)
        else:
            admin_db.command('createUser', account.username, pwd=account.password, roles=roles)
        log.info('Account %s has the %s role.', account.username, role)


# ---------------------------------------------------------------------- step 3: collection

def create_collection(client, settings):
    """Rebuild the animals collection with the $jsonSchema validator turned on."""
    database = client[settings.database]
    if settings.collection in database.list_collection_names():
        database.drop_collection(settings.collection)
        log.info('Dropped the old %s collection so it can be rebuilt.', settings.collection)
    try:
        # validationLevel strict checks every insert and update. validationAction error refuses
        # a bad record outright, instead of only writing a warning to the server log.
        database.create_collection(settings.collection,
                                   validator={'$jsonSchema': shelter_schema.JSON_SCHEMA},
                                   validationLevel='strict', validationAction='error')
    except CollectionInvalid:  # pragma: no cover - only if another process recreated it
        pass
    log.info('Created %s.%s with schema validation.', settings.database, settings.collection)
    return database[settings.collection]


def load_records(csv_path=CSV_PATH):
    """Read the CSV file into dictionaries with the right types.

    mongoimport guessed each column's type in CS 340. Converting explicitly here means numbers
    are always stored as numbers, which the schema and the age-range queries depend on.
    """
    records = []
    with open(csv_path, newline='', encoding='utf-8') as handle:
        for row in csv.DictReader(handle):
            # The first, unnamed CSV column is the original row number. It is kept as rec_num
            # so each record has a unique, stable number for ordering the table.
            record = {'rec_num': int(row.pop(''))}
            for field in shelter_schema.STRING_FIELDS:
                if field in row:
                    record[field] = row[field]
            for field in ('location_lat', 'location_long', 'age_upon_outcome_in_weeks'):
                record[field] = float(row[field])
            record['breed_key'] = record['breed'].lower()
            records.append(record)
    return records


def insert_records(collection, records, rejected_path=REJECTED_PATH):
    """Insert the records, letting the schema validator refuse any that break its rules.

    ordered=False keeps going after a refused record, so one bad row does not stop the import.
    The refused rows are written to reports/rejected_records.csv with MongoDB's reason, rather
    than silently dropped.
    """
    rejected = []
    try:
        result = collection.insert_many(records, ordered=False)
        inserted = len(result.inserted_ids)
    except BulkWriteError as error:
        inserted = error.details['nInserted']
        for failure in error.details['writeErrors']:
            record = records[failure['index']]
            rejected.append({'rec_num': record['rec_num'], 'animal_id': record['animal_id'],
                             'reason': _validation_reason(failure, record)})

    Path(rejected_path).parent.mkdir(exist_ok=True)
    with open(rejected_path, 'w', newline='', encoding='utf-8') as handle:
        writer = csv.DictWriter(handle, fieldnames=['rec_num', 'animal_id', 'reason'])
        writer.writeheader()
        writer.writerows(rejected)
    return inserted, rejected


def _validation_reason(failure, record):
    """Turn MongoDB's validation details into a short sentence for the report."""
    details = failure.get('errInfo', {}).get('details', {})
    for rule in details.get('schemaRulesNotSatisfied', []):
        for prop in rule.get('propertiesNotSatisfied', []):
            name = prop.get('propertyName')
            return f'{name} = {record.get(name)!r} breaks the schema rule for {name}'
    return failure.get('errmsg', 'refused by the server')


# ---------------------------------------------------------------------- step 4: indexes

def create_indexes(collection):
    """Build the indexes defined in shelter_schema.INDEXES.

    rescue_filter    animal_type, sex_upon_outcome, breed_key, age_upon_outcome_in_weeks
                     The two equality fields come first, so the index narrows to "intact male
                     dogs" (for example) before looking at breeds and ages. benchmark_queries.py
                     shows the effect with explain().
    table_order      animal_id, rec_num
                     Lets the unfiltered table come back already sorted, so paging through all
                     records never needs an in-memory sort of the whole collection.
    rec_num_unique   rec_num
                     Guarantees no record is loaded twice if the import is interrupted and run
                     again by hand.

    Indexes are built after the records are loaded, which is faster than updating them on every
    insert.
    """
    for name, keys, options in shelter_schema.INDEXES:
        collection.create_index(keys, name=name, **options)
        log.info('Created index %s on %s.', name, ', '.join(field for field, _ in keys))


def main():
    """Build the accounts, roles, collection, records, and indexes, and report any refusals."""
    settings = config.Settings.from_environment()
    log.info('Setting up %s.%s on %s:%s\n', settings.database, settings.collection,
             settings.host, settings.port)
    client = connect_as_admin(settings, config.admin_account())
    try:
        create_roles_and_users(client, settings)
        collection = create_collection(client, settings)
        records = load_records()
        inserted, rejected = insert_records(collection, records)
        log.info('Loaded %d of %d records from %s.', inserted, len(records), CSV_PATH.name)
        for row in rejected:
            log.info('  Refused by schema validation: record %s (%s): %s',
                     row['rec_num'], row['animal_id'], row['reason'])
        create_indexes(collection)
        log.info('\nDone. Start the dashboard with:  py app.py')
    finally:
        client.close()


if __name__ == '__main__':
    main()
