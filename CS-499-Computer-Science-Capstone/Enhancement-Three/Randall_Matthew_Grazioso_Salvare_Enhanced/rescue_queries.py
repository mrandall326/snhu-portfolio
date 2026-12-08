"""
File:        rescue_queries.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     2.0 (version 1.0 was this code inside ProjectTwoDashboard.ipynb in CS 340)

Description: The three rescue types from the Grazioso Salvare specification, and the MongoDB
             filter each one runs.

What changed from CS 340
------------------------
The original filters matched breeds with a case-insensitive regular expression on the breed
field, such as {'breed': {'$regex': '^(Labrador Retriever|Newfoundland)', '$options': 'i'}}.
That returns the right dogs, but MongoDB cannot use an index efficiently for a case-insensitive
pattern, so every one of those queries read all 10,000 records.

Two things fix that:

  1. setup_database.py stores a lowercase copy of each breed in a breed_key field.
  2. Each breed becomes its own anchored, case-sensitive prefix pattern on breed_key, listed
     inside $in. A pattern that starts with ^ and has no options can be turned into a range of
     index keys (everything from "labrador retriever" up to the next possible prefix), so the
     compound index jumps straight to the matching breeds instead of scanning.

Anchoring still keeps mixes ("Labrador Retriever Mix", "German Shepherd/Rottweiler") and still
leaves out unrelated breeds that merely contain a word ("Australian Shepherd"). The tests in
tests/test_dashboard_queries.py check that every rescue type returns exactly the same dogs as the
original CS 340 query did.
"""

import re

from bson.regex import Regex

# Breed lists from the "Rescue Type and Preferred Dog Breeds" table in the specification.
# "Doberman Pinsch" is spelled the way it appears in the shelter data.
WATER_BREEDS = ('Labrador Retriever', 'Chesapeake Bay Retriever', 'Newfoundland')
MOUNTAIN_BREEDS = ('German Shepherd', 'Alaskan Malamute', 'Old English Sheepdog',
                   'Siberian Husky', 'Rottweiler')
DISASTER_BREEDS = ('Doberman Pinsch', 'German Shepherd', 'Golden Retriever', 'Bloodhound',
                   'Rottweiler')

# Each rescue type: (breeds, sex, minimum age in weeks, maximum age in weeks).
RESCUE_TYPES = {
    'water': (WATER_BREEDS, 'Intact Female', 26.0, 156.0),
    'mountain': (MOUNTAIN_BREEDS, 'Intact Male', 26.0, 156.0),
    'disaster': (DISASTER_BREEDS, 'Intact Male', 20.0, 300.0),
}

RESCUE_LABELS = {
    'water': 'Water Rescue',
    'mountain': 'Mountain or Wilderness Rescue',
    'disaster': 'Disaster or Individual Tracking',
    'reset': 'All animals (unfiltered)',
}


def breed_key(breed):
    """The lowercase form of a breed, as stored in the breed_key field."""
    return breed.lower()


def breed_prefix_patterns(breeds):
    """One anchored, case-sensitive prefix pattern per breed, for use inside $in.

    re.escape() makes sure a character with a special meaning in regular expressions, like the
    '/' or '.' that can appear in breed names, is matched literally.
    """
    return [Regex('^' + re.escape(breed_key(breed))) for breed in breeds]


def rescue_filter(rescue_type):
    """Return the MongoDB filter for a rescue type, or {} for 'reset' (all records).

    Only names in RESCUE_TYPES are accepted. The dashboard's radio buttons send one of these
    names, never a query, so a tampered request cannot introduce its own conditions here.

    Raises:
        KeyError: if rescue_type is not 'reset' or one of the names in RESCUE_TYPES.
    """
    if rescue_type == 'reset':
        return {}
    breeds, sex, min_weeks, max_weeks = RESCUE_TYPES[rescue_type]
    # Keys are written in the same order as the rescue_filter index, which makes the query easy
    # to compare with the index when reading explain() output.
    return {
        'animal_type': 'Dog',
        'sex_upon_outcome': sex,
        'breed_key': {'$in': breed_prefix_patterns(breeds)},
        'age_upon_outcome_in_weeks': {'$gte': min_weeks, '$lte': max_weeks},
    }


def original_rescue_filter(rescue_type):
    """The filter exactly as the CS 340 notebook built it, kept for comparison.

    benchmark_queries.py runs this beside rescue_filter() to measure the difference, and the
    tests use it to prove both return the same records. The dashboard never calls it.
    """
    if rescue_type == 'reset':
        return {}
    breeds, sex, min_weeks, max_weeks = RESCUE_TYPES[rescue_type]
    return {
        'animal_type': 'Dog',
        'breed': {'$regex': '^(' + '|'.join(breeds) + ')', '$options': 'i'},
        'sex_upon_outcome': sex,
        'age_upon_outcome_in_weeks': {'$gte': min_weeks, '$lte': max_weeks},
    }
