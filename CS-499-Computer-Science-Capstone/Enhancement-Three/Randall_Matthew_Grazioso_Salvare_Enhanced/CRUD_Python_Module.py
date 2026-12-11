"""
File:        CRUD_Python_Module.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     August 2026 (version 1.0, CS 340 Project One)
Modified:    November 25, 2026
Version:     2.0

Description: The CRUD access layer between the dashboard (or any other Python client) and the
             Austin Animal Center records in MongoDB. The dashboard never talks to MongoDB
             directly; every query goes through the AnimalShelter class below.

Changes in version 2.0 (CS 499 Enhancement Three)
-------------------------------------------------
  * Every filter, new record, update and sort is checked by QueryValidator before it reaches
    MongoDB. Version 1.0 passed caller dictionaries straight through, which allowed operator
    injection such as {'$where': ...} or {'name': {'$ne': ''}}.
  * delete() and update() refuse an empty filter. In version 1.0, delete({}) would have removed
    all 10,000 records in one call.
  * A lost connection now raises DatabaseUnavailable instead of being reported as an empty
    result. Version 1.0 caught every database error and returned [] or 0, so the dashboard showed
    "0 matching records" when the server was actually down.
  * The connection settings (host, port, database, collection) are no longer hard-coded, and the
    credentials are handed to the driver as separate arguments rather than built into a URI.
  * dashboard_page() runs one aggregation pipeline that returns a single page of table rows, the
    total count, the top breeds and the outcome summary together. Version 1.0 loaded every
    matching record into pandas and counted breeds in Python.

The return values of create(), read(), update() and delete() are the same as in version 1.0
(True/False, a list, and two counts), so code written against the CS 340 specification still
works.
"""

import logging

from pymongo import MongoClient
from pymongo.errors import (ConnectionFailure, OperationFailure, PyMongoError,
                            ServerSelectionTimeoutError, WriteError)

import config
from query_validator import QueryValidator

logger = logging.getLogger(__name__)

# The order the table uses when the user has not chosen a sort. It matches the table_order index
# in shelter_schema.py, so MongoDB can return the rows already in order.
DEFAULT_SORT = [('animal_id', 1), ('rec_num', 1)]

# The table never asks for more than this many rows at once.
MAX_PAGE_SIZE = 100

# How many breeds the pie chart names before grouping the rest into "Other breeds".
TOP_BREEDS = 10

# Fields the table and map need. _id (an ObjectId the table cannot display), breed_key and
# rec_num are internal and are left out.
ROW_PROJECTION = {'_id': 0, 'breed_key': 0, 'rec_num': 0}


class DatabaseUnavailable(RuntimeError):
    """Raised when MongoDB cannot be reached, so the caller can tell an outage from no results."""


class AnimalShelter:
    """CRUD operations on the animals collection in the aac database.

    Create one instance and reuse it. The driver keeps a pool of connections, so opening a new
    client for every query would be slower and is not needed.

    Attributes:
        client (MongoClient): the authenticated connection.
        database: handle to the aac database.
        collection: handle to the animals collection, which every method works through.
        validator (QueryValidator): the allow-list every query is checked against.
    """

    def __init__(self, username, password, settings=None, timeout_ms=3000):
        """Open an authenticated connection.

        Args:
            username (str): the account to log in with.
            password (str): that account's password.
            settings (config.Settings): where the database is. Defaults to the values from the
                environment (.env).
            timeout_ms (int): how long to wait for the server before giving up. The driver's
                default is 30 seconds, which would leave the dashboard frozen for half a minute
                during an outage.

        Raises:
            ValueError: if either credential is missing.
        """
        if not username or not password:
            raise ValueError('A username and password are both required')

        self.settings = settings or config.Settings.from_environment()

        # Passing the credentials as their own arguments, instead of building a
        # mongodb://user:password@host URI, means a password containing '@', ':' or '/' cannot
        # break the connection string, and the password never appears inside a URI that might
        # end up in an error message or a log.
        self.client = MongoClient(
            host=self.settings.host,
            port=self.settings.port,
            username=username,
            password=password,
            authSource=self.settings.auth_source,
            serverSelectionTimeoutMS=timeout_ms,
            appname='grazioso-salvare-dashboard',
        )
        self.database = self.client[self.settings.database]
        self.collection = self.database[self.settings.collection]
        self.validator = QueryValidator()

    # ------------------------------------------------------------------ connection

    def check_connection(self):
        """Confirm the server is reachable and the login works.

        The dashboard calls this at startup so it can show a clear message if the database is
        down, instead of failing on the first search.

        Raises:
            DatabaseUnavailable: if the server cannot be reached or the login is refused.
        """
        try:
            self.client.admin.command('ping')
            # ping succeeds even before authentication is checked on some setups, so a cheap
            # read on the collection confirms the account can actually see the data.
            self.collection.find_one({}, {'_id': 1})
        except (ConnectionFailure, OperationFailure) as error:
            logger.error('Database check failed: %s', error)
            raise DatabaseUnavailable(_describe(error)) from error

    # ------------------------------------------------------------------ create

    def create(self, data):
        """Insert one record.

        Args:
            data (dict): the new record, for example {'animal_id': 'A123456', ...}. It must
                satisfy the collection's schema (required fields, types and ranges).

        Returns:
            bool: True if MongoDB acknowledged the insert, False if it was refused (for
                example by schema validation or because the account cannot write).

        Raises:
            ValueError: if data is None.
            QueryRejected: if data contains an unknown field or a non-plain value.
            DatabaseUnavailable: if the server cannot be reached.
        """
        if data is None:
            raise ValueError('Nothing to save, because data parameter is empty')
        self.validator.validate_document(data)
        # insert_one() adds an _id to the dictionary it is given. Inserting a copy leaves the
        # caller's dictionary unchanged, so it can be reused or compared afterwards.
        document = dict(data)
        # breed_key is derived, so callers never have to remember to fill it in. Without it the
        # record would be invisible to the rescue filters (and the schema requires it).
        if isinstance(document.get('breed'), str):
            document['breed_key'] = document['breed'].lower()

        try:
            return self.collection.insert_one(document).acknowledged
        except ConnectionFailure as error:
            raise DatabaseUnavailable(_describe(error)) from error
        except WriteError as error:
            # Code 121 is a schema validation failure. Its details say which rule failed, which
            # is far more useful in the log than the generic message.
            logger.error('create() refused: %s', error.details or error)
            return False
        except PyMongoError as error:
            logger.error('create() failed: %s', error)
            return False

    # ------------------------------------------------------------------ read

    def read(self, query, projection=None, sort=None, limit=0):
        """Find records matching a filter.

        Args:
            query (dict): the filter. {} matches every record.
            projection (dict): optional, which fields to return.
            sort (list): optional (field, direction) pairs.
            limit (int): optional maximum number of records; 0 means no limit.

        Returns:
            list: the matching records, or an empty list if the query fails on the server.

        Raises:
            ValueError: if query is None.
            QueryRejected: if the filter or sort is outside the allow-list.
            DatabaseUnavailable: if the server cannot be reached.
        """
        if query is None:
            raise ValueError('Nothing to query, because query parameter is empty')
        self.validator.validate_filter(query)
        if sort is not None:
            self.validator.validate_sort(sort)

        try:
            cursor = self.collection.find(query, projection)
            if sort:
                cursor = cursor.sort(sort)
            if limit:
                cursor = cursor.limit(int(limit))
            return list(cursor)
        except ConnectionFailure as error:
            raise DatabaseUnavailable(_describe(error)) from error
        except PyMongoError as error:
            logger.error('read() failed: %s', error)
            return []

    # ------------------------------------------------------------------ update

    def update(self, query, update_data):
        """Change the records matching a filter.

        Args:
            query (dict): which records to change. It may not be empty.
            update_data (dict): either update operators, such as
                {'$set': {'outcome_type': 'Transfer'}}, or plain field/value pairs, which are
                wrapped in $set as in version 1.0. Only $set, $unset and $inc are allowed.

        Returns:
            int: how many records were changed, or 0 if the update was refused.

        Raises:
            ValueError: if either argument is None or the filter is empty.
            QueryRejected: if the filter or update is outside the allow-list.
            DatabaseUnavailable: if the server cannot be reached.
        """
        if query is None or update_data is None:
            raise ValueError('Nothing to update, because the query or update_data parameter '
                             'is empty')
        if not query:
            # An empty filter matches every record. Changing the whole collection is never
            # something the dashboard or the maintainers should do by accident.
            raise ValueError('An update needs a filter; an empty filter would change every '
                             'record')
        if update_data and not any(str(key).startswith('$') for key in update_data):
            update_data = {'$set': update_data}

        self.validator.validate_filter(query)
        self.validator.validate_update(update_data)
        # Keep breed_key in step when a breed is changed, for the same reason as in create().
        new_breed = update_data.get('$set', {}).get('breed')
        if isinstance(new_breed, str):
            update_data = {**update_data,
                           '$set': {**update_data['$set'], 'breed_key': new_breed.lower()}}

        try:
            return self.collection.update_many(query, update_data).modified_count
        except ConnectionFailure as error:
            raise DatabaseUnavailable(_describe(error)) from error
        except PyMongoError as error:
            logger.error('update() failed: %s', getattr(error, 'details', None) or error)
            return 0

    # ------------------------------------------------------------------ delete

    def delete(self, query):
        """Remove the records matching a filter.

        Args:
            query (dict): which records to remove. It may not be empty.

        Returns:
            int: how many records were removed, or 0 if the delete was refused.

        Raises:
            ValueError: if query is None or empty.
            QueryRejected: if the filter is outside the allow-list.
            DatabaseUnavailable: if the server cannot be reached.
        """
        if query is None:
            raise ValueError('Nothing to delete, because query parameter is empty')
        if not query:
            # Version 1.0 only checked for None, so delete({}) would have emptied the whole
            # collection. A delete cannot be undone, so an empty filter is refused outright.
            raise ValueError('A delete needs a filter; an empty filter would remove every '
                             'record')
        self.validator.validate_filter(query)

        try:
            return self.collection.delete_many(query).deleted_count
        except ConnectionFailure as error:
            raise DatabaseUnavailable(_describe(error)) from error
        except PyMongoError as error:
            logger.error('delete() failed: %s', error)
            return 0

    # ------------------------------------------------------------------ dashboard

    def dashboard_page(self, match, page=0, page_size=10, sort=None):
        """Everything the dashboard shows for one filter, in a single round trip.

        The pipeline is built here from fixed stages. Callers only supply the filter, the page
        and the sort, and each of those is validated, so no caller can add stages of its own
        (such as $out or $merge, which write data, or $lookup, which reads other collections).

        Pipeline:
            $match   - the rescue filter (uses the rescue_filter index) or {} for all records
            $sort    - before $facet so MongoDB can use the table_order index; stages inside
                       $facet cannot use indexes
            $facet   - four results from the same matched records:
                         rows      one page of the table ($skip + $limit)
                         total     how many records matched
                         breeds    the most common breeds, for the pie chart
                         outcomes  how many records had each outcome type

        Args:
            match (dict): the filter, checked by the validator.
            page (int): zero-based page number.
            page_size (int): rows per page, 1 to MAX_PAGE_SIZE.
            sort (list): (field, direction) pairs. Defaults to DEFAULT_SORT.

        Returns:
            dict: {'rows': [...], 'total': int, 'breeds': [(breed, count), ...],
                   'other_breeds': int, 'outcomes': [(outcome, count), ...]}

        Raises:
            QueryRejected: if the filter or sort is outside the allow-list.
            ValueError: if page or page_size is out of range.
            DatabaseUnavailable: if the server cannot be reached or the query fails.
        """
        self.validator.validate_filter(match)
        sort = list(sort) if sort else []
        self.validator.validate_sort(sort)
        if not isinstance(page, int) or page < 0:
            raise ValueError('page must be zero or a positive whole number')
        if not isinstance(page_size, int) or not 1 <= page_size <= MAX_PAGE_SIZE:
            raise ValueError(f'page_size must be between 1 and {MAX_PAGE_SIZE}')

        # Always end with the tie-breakers so rows never swap places between pages when the
        # chosen sort field has repeated values.
        sort_fields = [field for field, _ in sort]
        for field, direction in DEFAULT_SORT:
            if field not in sort_fields:
                sort.append((field, direction))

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
                'breeds': [
                    {'$group': {'_id': '$breed', 'count': {'$sum': 1}}},
                    # Ties are broken by name so the chart does not change order between runs.
                    {'$sort': {'count': -1, '_id': 1}},
                    {'$limit': TOP_BREEDS},
                ],
                'outcomes': [
                    {'$group': {'_id': '$outcome_type', 'count': {'$sum': 1}}},
                    {'$sort': {'count': -1, '_id': 1}},
                ],
            }},
        ]

        try:
            result = next(self.collection.aggregate(pipeline), None) or {}
        except (ConnectionFailure, OperationFailure) as error:
            # Here an OperationFailure (for example a lost login) also means the dashboard
            # cannot show anything, so it is reported the same way as an outage.
            logger.error('dashboard_page() failed: %s', error)
            raise DatabaseUnavailable(_describe(error)) from error

        total = result['total'][0]['n'] if result.get('total') else 0
        breeds = [(group['_id'], group['count']) for group in result.get('breeds', [])]
        outcomes = [(group['_id'] or 'Not recorded', group['count'])
                    for group in result.get('outcomes', [])]
        return {
            'rows': result.get('rows', []),
            'total': total,
            'breeds': breeds,
            'other_breeds': total - sum(count for _, count in breeds),
            'outcomes': outcomes,
        }

    # ------------------------------------------------------------------ cleanup

    def close(self):
        """Close the connection pool. The dashboard keeps one instance open while it runs."""
        self.client.close()

    def __enter__(self):
        """Return this instance so it can be used in a with statement."""
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        """Close the connection when the with block ends, even if it ended with an error."""
        self.close()


def _describe(error):
    """A short, user-safe explanation of a connection or login failure."""
    if isinstance(error, ServerSelectionTimeoutError):
        return 'The database server did not respond. Check that MongoDB is running.'
    if isinstance(error, OperationFailure) and error.code in (13, 18):
        # 18 is a failed login and 13 is a permission error. The details stay in the log rather
        # than on the screen, since they can reveal account names.
        return 'The database refused the login or the request. Check the account settings.'
    return 'The database could not be reached.'
