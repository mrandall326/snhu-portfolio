"""
File:        query_validator.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Checks every query, new document, update and sort against an allow-list before the
             CRUD module sends it to MongoDB, and rejects anything outside it.

Why this exists
---------------
The original AnimalShelter class passed whatever dictionary it was given straight to find(),
update_many() and delete_many(). MongoDB queries are made of the same dictionaries as the data,
so a value that is supposed to be a plain string can instead be an operator. For example, a
login check written as {'user': name, 'password': supplied} is defeated if "supplied" arrives
as {'$ne': ''}, because that matches every password. Operators such as $where and $function go
further and run JavaScript on the database server.

Rather than trying to list every dangerous input (a deny-list that would need updating every time
MongoDB adds an operator), this class lists what is allowed and rejects the rest:

  * field names must be real shelter-record fields (shelter_schema.FIELDS)
  * operators must be on a short list of comparison and logical operators the app actually uses,
    so $where, $expr, $function, $accumulator and anything added later are refused
  * values must be plain strings, numbers, booleans, None, or lists of them
  * regular expressions are limited in length, which keeps a hostile pattern from tying up the
    server (a ReDoS attack)
  * nesting is limited in depth, so an attacker cannot send a query designed to exhaust the
    recursion

Every rejection is logged with the reason, so attempted abuse leaves a record.
"""

import logging
import numbers
import re

from bson.regex import Regex

import shelter_schema

logger = logging.getLogger(__name__)


class QueryRejected(ValueError):
    """Raised when a query, document, update or sort is not allowed. The message says why."""


# Comparison operators that may appear inside a field's condition, e.g. {'age': {'$gte': 26}}.
FIELD_OPERATORS = frozenset({
    '$eq', '$ne', '$gt', '$gte', '$lt', '$lte', '$in', '$nin', '$exists', '$regex', '$options',
})
# Operators that combine whole conditions, e.g. {'$or': [{...}, {...}]}.
LOGICAL_OPERATORS = frozenset({'$and', '$or', '$nor'})
# Update operators the editor account is allowed to use.
UPDATE_OPERATORS = frozenset({'$set', '$unset', '$inc'})

# A few operators are named explicitly only so the log message is clearer about what was tried.
# They are rejected by the allow-list either way.
KNOWN_DANGEROUS = frozenset({'$where', '$expr', '$function', '$accumulator'})

MAX_DEPTH = 5
MAX_REGEX_LENGTH = 200
MAX_LIST_LENGTH = 100
REGEX_OPTIONS = frozenset('imsx')

SCALAR_TYPES = (str, bool, numbers.Real, type(None))


class QueryValidator:
    """Allow-list validator for MongoDB filters, documents, updates and sorts."""

    def __init__(self, allowed_fields=shelter_schema.FIELDS):
        """
        Args:
            allowed_fields (Iterable[str]): the field names a query may use. Defaults to every
                field of a shelter record.
        """
        self.allowed_fields = frozenset(allowed_fields)

    # ------------------------------------------------------------------ filters (find, delete)

    def validate_filter(self, query):
        """Check a filter document. Returns it unchanged if it is allowed.

        Args:
            query (dict): a MongoDB filter, such as {'animal_type': 'Dog'}.

        Returns:
            dict: the same query, so a call can be written as find(validator.validate_filter(q)).

        Raises:
            QueryRejected: if any part of the query is outside the allow-list.
        """
        self._check_filter(query, depth=0)
        return query

    def _check_filter(self, query, depth):
        """Check one level of a filter, following $and, $or, and $nor into their sub-filters."""
        if not isinstance(query, dict):
            self._reject('a filter must be a dictionary', query)
        if depth > MAX_DEPTH:
            self._reject('the filter is nested too deeply', query)

        for key, value in query.items():
            if key in LOGICAL_OPERATORS:
                # $and/$or/$nor take a non-empty list of whole filters.
                if not isinstance(value, list) or not value or len(value) > MAX_LIST_LENGTH:
                    self._reject(f'{key} needs a list of 1 to {MAX_LIST_LENGTH} conditions', key)
                for sub_query in value:
                    self._check_filter(sub_query, depth + 1)
            elif isinstance(key, str) and key.startswith('$'):
                self._reject_operator(key)
            else:
                self._check_field_name(key)
                self._check_condition(key, value)

    def _check_condition(self, field, condition):
        """A field's condition is either a plain value, a regex, or a dict of operators."""
        if isinstance(condition, dict):
            if not condition:
                self._reject(f'the condition on {field} is empty', field)
            for operator, operand in condition.items():
                if operator not in FIELD_OPERATORS:
                    # This is also what stops {'name': {'$where': ...}} and, importantly, a nested
                    # document such as {'name': {'first': 'x'}}, which shelter records never have.
                    self._reject_operator(operator)
                self._check_operand(field, operator, operand)
            if '$options' in condition and '$regex' not in condition:
                self._reject(f'$options on {field} needs a $regex beside it', field)
        else:
            self._check_value(field, condition)

    def _check_operand(self, field, operator, operand):
        """Check the value given to a field operator, such as the list for $in."""
        if operator in ('$in', '$nin'):
            if not isinstance(operand, list) or len(operand) > MAX_LIST_LENGTH:
                self._reject(f'{operator} on {field} needs a list of at most '
                             f'{MAX_LIST_LENGTH} values', field)
            for item in operand:
                self._check_value(field, item)
        elif operator == '$exists':
            if not isinstance(operand, bool):
                self._reject(f'$exists on {field} must be true or false', field)
        elif operator == '$regex':
            self._check_regex(field, operand)
        elif operator == '$options':
            if not isinstance(operand, str) or not set(operand) <= REGEX_OPTIONS:
                self._reject(f'$options on {field} may only use the letters i, m, s and x', field)
        else:
            self._check_value(field, operand)

    def _check_value(self, field, value):
        """A plain value: a string, number, boolean, None, or a regular expression."""
        if isinstance(value, (re.Pattern, Regex)):
            self._check_regex(field, value)
        elif not isinstance(value, SCALAR_TYPES):
            self._reject(f'the value for {field} must be a plain value, not '
                         f'{type(value).__name__}', field)

    def _check_regex(self, field, pattern):
        """Make sure a pattern is text and short enough that it cannot slow the server down."""
        source = pattern.pattern if isinstance(pattern, (re.Pattern, Regex)) else pattern
        if not isinstance(source, str):
            self._reject(f'the pattern for {field} must be text', field)
        if len(source) > MAX_REGEX_LENGTH:
            self._reject(f'the pattern for {field} is longer than {MAX_REGEX_LENGTH} characters',
                         field)

    # ------------------------------------------------------------------ documents (create)

    def validate_document(self, document):
        """Check a new record before it is inserted. Returns it unchanged if it is allowed.

        The collection's $jsonSchema validator checks types and ranges on the server. This
        check runs first and refuses anything that could be read as an operator, such as a key
        starting with '$' or containing a '.', and any field that is not part of a shelter
        record.

        Raises:
            QueryRejected: if the document has an unknown field or a value that is not plain.
        """
        if not isinstance(document, dict) or not document:
            self._reject('a new record must be a non-empty dictionary', document)
        for key, value in document.items():
            self._check_field_name(key)
            if not isinstance(value, SCALAR_TYPES):
                self._reject(f'the value for {key} must be a plain value', key)
        return document

    # ------------------------------------------------------------------ updates

    def validate_update(self, update):
        """Check an update. It must use only $set, $unset or $inc on known fields.

        Raises:
            QueryRejected: if the update uses another operator or touches an unknown field.
        """
        if not isinstance(update, dict) or not update:
            self._reject('an update must be a non-empty dictionary', update)
        for operator, changes in update.items():
            if operator not in UPDATE_OPERATORS:
                self._reject_operator(operator)
            if not isinstance(changes, dict) or not changes:
                self._reject(f'{operator} needs a dictionary of field changes', operator)
            for field, value in changes.items():
                self._check_field_name(field)
                if operator == '$inc' and (isinstance(value, bool)
                                           or not isinstance(value, numbers.Real)):
                    self._reject(f'$inc on {field} needs a number', field)
                if not isinstance(value, SCALAR_TYPES):
                    self._reject(f'the new value for {field} must be a plain value', field)
        return update

    # ------------------------------------------------------------------ sorts

    def validate_sort(self, sort):
        """Check a sort given as a list of (field, direction) pairs, direction 1 or -1.

        Raises:
            QueryRejected: if a field is unknown or a direction is not 1 or -1.
        """
        if not isinstance(sort, list):
            self._reject('a sort must be a list of (field, direction) pairs', sort)
        for pair in sort:
            if not isinstance(pair, (list, tuple)) or len(pair) != 2:
                self._reject('each sort entry must be a (field, direction) pair', pair)
            field, direction = pair
            self._check_field_name(field)
            if direction not in (1, -1) or isinstance(direction, bool):
                self._reject(f'the sort direction for {field} must be 1 or -1', field)
        return sort

    # ------------------------------------------------------------------ helpers

    def _check_field_name(self, field):
        """Refuse any field name that is not part of a shelter record."""
        if not isinstance(field, str) or field not in self.allowed_fields:
            # Covers '$where' as a top-level key, dotted paths, and simple typos alike.
            self._reject(f'{field!r} is not a field of a shelter record', field)

    def _reject_operator(self, operator):
        """Refuse an operator, naming the ones that can run code on the server."""
        if operator in KNOWN_DANGEROUS:
            self._reject(f'{operator} can run code on the database server and is never allowed',
                         operator)
        self._reject(f'the operator {operator!r} is not allowed', operator)

    @staticmethod
    def _reject(reason, detail):
        """Log a short form of the rejected input and raise QueryRejected."""
        # Log only a short form of the offending part. Logging the whole input could fill the
        # log or copy something sensitive into it.
        logger.warning('Query rejected: %s (near %.80r)', reason, detail)
        raise QueryRejected(reason)
