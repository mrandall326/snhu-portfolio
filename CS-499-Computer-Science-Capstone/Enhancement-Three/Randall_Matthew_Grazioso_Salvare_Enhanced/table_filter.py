"""
File:        table_filter.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Turns the data table's built-in filter boxes and column sorting into MongoDB
             conditions, so filtering and sorting happen in the database instead of in the
             browser.

In CS 340 the table held all 10,000 records in the browser, so its filter boxes and sort arrows
worked on that copy ("native" mode). Now the table only receives one page at a time, which means
a filter typed into a column box has to become part of the database query.

That box is free text typed by the user, which makes it the most direct path for injection in
the whole dashboard. The text is never placed into a query as-is:

  * the column must be one of the table's display columns
  * the operator must be one of the few the table offers (=, !=, <, <=, >, >=, contains)
  * for text, the value is escaped with re.escape() before it becomes a pattern, so characters
    like '.' or '(' are matched literally and cannot form a slow or malicious pattern
  * for numeric columns, the value must parse as a number
  * the finished conditions still go through QueryValidator in dashboard_page()

Anything that does not fit is reported back to the user and left out of the query.
"""

import re

import shelter_schema

NUMERIC_COLUMNS = frozenset({'age_upon_outcome_in_weeks', 'location_lat', 'location_long'})

# The table writes its filter as parts joined by ' && ', each like:
#     {breed} icontains Lab        {age_upon_outcome_in_weeks} > 26
_PART = re.compile(r'^\{(?P<column>[^{}]+)\}\s+(?P<operator>\S+)\s*(?P<value>.*)$')

# The table's operator names, including its case-sensitive (s) and case-insensitive (i) forms,
# mapped to the comparison used in the query.
_OPERATORS = {
    '=': 'eq', 'eq': 'eq', 's=': 'eq', 'seq': 'eq', 'i=': 'ieq', 'ieq': 'ieq',
    '!=': 'ne', 'ne': 'ne', 's!=': 'ne', 'sne': 'ne', 'i!=': 'ine', 'ine': 'ine',
    '<': '$lt', 'lt': '$lt', 's<': '$lt', 'i<': '$lt',
    '<=': '$lte', 'le': '$lte', 's<=': '$lte', 'i<=': '$lte',
    '>': '$gt', 'gt': '$gt', 's>': '$gt', 'i>': '$gt',
    '>=': '$gte', 'ge': '$gte', 's>=': '$gte', 'i>=': '$gte',
    'contains': 'icontains', 'icontains': 'icontains', 'scontains': 'contains',
    'datestartswith': 'startswith',
}

MAX_VALUE_LENGTH = 60


def parse_filter_query(filter_query):
    """Convert the table's filter text into a list of MongoDB conditions.

    Args:
        filter_query (str): the table's filter_query property, e.g.
            '{breed} icontains "lab" && {age_upon_outcome_in_weeks} >= 26'.

    Returns:
        tuple: (conditions, problems). conditions is a list of filter dictionaries to combine
            with $and; problems is a list of messages for parts that could not be used.
    """
    conditions, problems = [], []
    if not filter_query:
        return conditions, problems

    for part in filter_query.split(' && '):
        part = part.strip()
        match = _PART.match(part)
        if not match:
            problems.append(f'Could not read the filter "{part[:40]}".')
            continue
        column, operator, raw = match.group('column'), match.group('operator'), match.group('value')
        if column not in shelter_schema.DISPLAY_COLUMNS:
            problems.append(f'"{column[:30]}" is not a column that can be filtered.')
            continue
        kind = _OPERATORS.get(operator)
        if kind is None:
            problems.append(f'The filter "{operator[:10]}" is not supported.')
            continue
        value = _unquote(raw)
        if not value or len(value) > MAX_VALUE_LENGTH:
            problems.append(f'The filter for {column} must be 1 to {MAX_VALUE_LENGTH} characters.')
            continue
        condition = _condition(column, kind, value)
        if condition is None:
            problems.append(f'{column} needs a number, not "{value[:20]}".')
            continue
        conditions.append(condition)
    return conditions, problems


def _condition(column, kind, value):
    """Build one condition, or return None if a numeric column was given non-numeric text."""
    if column in NUMERIC_COLUMNS:
        try:
            number = float(value)
        except ValueError:
            return None
        if kind in ('eq', 'ieq'):
            return {column: number}
        if kind in ('ne', 'ine'):
            return {column: {'$ne': number}}
        if kind.startswith('$'):
            return {column: {kind: number}}
        # "contains" on a number is treated as equality, the same as the table's native mode.
        return {column: number}

    escaped = re.escape(value)
    if kind == 'eq':
        return {column: value}
    if kind == 'ne':
        return {column: {'$ne': value}}
    if kind == 'ieq':
        return {column: {'$regex': f'^{escaped}$', '$options': 'i'}}
    if kind == 'ine':
        return {'$nor': [{column: {'$regex': f'^{escaped}$', '$options': 'i'}}]}
    if kind == 'icontains':
        return {column: {'$regex': escaped, '$options': 'i'}}
    if kind == 'contains':
        return {column: {'$regex': escaped}}
    if kind == 'startswith':
        return {column: {'$regex': f'^{escaped}'}}
    # Text compared with <, >, etc. uses alphabetical order, as the table's native mode does.
    return {column: {kind: value}}


def _unquote(raw):
    """Strip the quotes the table puts around values that contain spaces."""
    value = raw.strip()
    if len(value) >= 2 and value[0] == value[-1] and value[0] in '"\'`':
        value = value[1:-1]
    return value


def parse_sort_by(sort_by):
    """Convert the table's sort_by property into (field, direction) pairs.

    Columns that are not display columns are skipped, so a tampered request cannot sort on (and
    thereby probe) a hidden field.
    """
    pairs = []
    for entry in sort_by or []:
        column = entry.get('column_id')
        if column in shelter_schema.DISPLAY_COLUMNS:
            pairs.append((column, -1 if entry.get('direction') == 'desc' else 1))
    return pairs
