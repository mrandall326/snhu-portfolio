"""
File:        shelter_schema.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: The single definition of what a shelter record looks like: its fields, the
             MongoDB $jsonSchema validator the collection enforces, and the indexes built for
             the dashboard's queries.

Keeping these in one file means the database rules (setup_database.py), the query allow-list
(query_validator.py) and the tests all agree on the same field names, so adding a field is a
change in one place instead of three.
"""

# Every field a shelter record can have. The QueryValidator rejects any other field name, so a
# query can only ever touch data that is supposed to be there.
STRING_FIELDS = (
    'age_upon_outcome', 'animal_id', 'animal_type', 'breed', 'breed_key', 'color',
    'date_of_birth', 'datetime', 'monthyear', 'name', 'outcome_subtype', 'outcome_type',
    'sex_upon_outcome',
)
NUMBER_FIELDS = ('rec_num', 'location_lat', 'location_long', 'age_upon_outcome_in_weeks')
FIELDS = frozenset(STRING_FIELDS + NUMBER_FIELDS)

# The fields shown in the dashboard's table, in the order the original notebook used.
# breed_key and rec_num are for the database's use and stay hidden.
DISPLAY_COLUMNS = (
    'animal_id', 'name', 'animal_type', 'breed', 'color', 'sex_upon_outcome',
    'age_upon_outcome', 'age_upon_outcome_in_weeks', 'date_of_birth', 'datetime',
    'outcome_type', 'outcome_subtype', 'location_lat', 'location_long',
)

# The five shelters are around Austin, Texas. The bounds are generous (roughly the Austin metro
# area) so that real records always fit, while a swapped latitude and longitude, or a value typed
# in the wrong units, is caught.
LAT_RANGE = (29.5, 31.5)
LONG_RANGE = (-98.5, -96.5)

# The oldest animal in the data set is about 20 years old. 1,500 weeks (about 29 years) allows
# for any real animal while still rejecting obviously broken values.
MAX_AGE_WEEKS = 1500

JSON_SCHEMA = {
    'bsonType': 'object',
    'required': ['animal_id', 'animal_type', 'breed', 'breed_key', 'sex_upon_outcome',
                 'age_upon_outcome_in_weeks', 'location_lat', 'location_long'],
    'properties': {
        **{name: {'bsonType': 'string'} for name in STRING_FIELDS},
        'animal_id': {'bsonType': 'string', 'pattern': '^A[0-9]{6}$',
                      'description': 'Shelter IDs are the letter A followed by six digits.'},
        'animal_type': {'enum': ['Dog', 'Cat', 'Bird', 'Livestock', 'Other']},
        'breed_key': {'bsonType': 'string', 'pattern': '^[^A-Z]*$',
                      'description': 'The breed in lowercase, used by the indexed breed search.'},
        'rec_num': {'bsonType': ['int', 'long']},
        'location_lat': {'bsonType': ['double', 'int'],
                         'minimum': LAT_RANGE[0], 'maximum': LAT_RANGE[1]},
        'location_long': {'bsonType': ['double', 'int'],
                          'minimum': LONG_RANGE[0], 'maximum': LONG_RANGE[1]},
        # An animal cannot be a negative number of weeks old when it leaves the shelter.
        'age_upon_outcome_in_weeks': {'bsonType': ['double', 'int'],
                                      'minimum': 0, 'maximum': MAX_AGE_WEEKS},
    },
}

# Indexes, as (name, keys, options). The reasoning behind each one is explained in
# setup_database.py, where they are created, and measured in benchmark_queries.py.
INDEXES = (
    # Equality fields first (animal_type, sex_upon_outcome), then the range fields (breed prefix,
    # age). This follows MongoDB's Equality, Sort, Range guideline for compound indexes.
    ('rescue_filter',
     [('animal_type', 1), ('sex_upon_outcome', 1), ('breed_key', 1),
      ('age_upon_outcome_in_weeks', 1)], {}),
    # Gives the table a stable order for paging through all 10,000 records without sorting them
    # in memory each time. animal_id is not unique in the shelter data (an animal that comes back
    # to the shelter has a second outcome record), so rec_num breaks ties.
    ('table_order', [('animal_id', 1), ('rec_num', 1)], {}),
    # rec_num is the row number from the original CSV file and is unique.
    ('rec_num_unique', [('rec_num', 1)], {'unique': True}),
)
