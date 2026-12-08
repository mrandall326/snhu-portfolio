"""
File:        config.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 25, 2026
Version:     1.0

Description: Reads the connection settings and account credentials from environment variables,
             with a .env file in the project folder as the usual source.

The original notebook typed the aacuser password straight into the code, which meant anyone who
could read the notebook, or the GitHub repository it was pushed to, could log in to the database.
Every setting now comes from the environment instead. The .env file holding the real values is
listed in .gitignore, and .env.example shows which names are expected without containing any
secrets.

Three accounts are used, each with only the access its job needs:

  * admin      - used once by setup_database.py to create the collection, indexes, roles and
                 the other two accounts. The dashboard never uses it.
  * editor     - can read and change shelter records (create, update, delete). Used by the
                 tests and by anyone maintaining the data, never by the dashboard.
  * dashboard  - can only read. If the dashboard were ever tricked into running a write, MongoDB
                 itself would refuse it.
"""

import os
from dataclasses import dataclass
from pathlib import Path

try:
    # python-dotenv copies the KEY=value lines from .env into os.environ. It is optional so the
    # tests can also run with variables set some other way, such as in a CI pipeline.
    from dotenv import load_dotenv
except ImportError:  # pragma: no cover - only hit when python-dotenv is not installed
    load_dotenv = None

PROJECT_DIR = Path(__file__).resolve().parent

if load_dotenv is not None:
    # override=False means a variable already set in the shell wins over the file, which lets a
    # single command point the app at a different server without editing .env.
    load_dotenv(PROJECT_DIR / '.env', override=False)


class ConfigurationError(RuntimeError):
    """Raised when a required setting is missing, with a message naming the variable."""


def _required(name):
    """Return an environment variable's value, or explain exactly which one is missing."""
    value = os.environ.get(name, '').strip()
    if not value:
        raise ConfigurationError(
            f'{name} is not set. Copy .env.example to .env and fill in the value.')
    return value


@dataclass(frozen=True)
class Account:
    """A username and password pair for one of the three database accounts."""
    username: str
    password: str


@dataclass(frozen=True)
class Settings:
    """Where the database lives and what it is called."""
    host: str
    port: int
    database: str
    collection: str
    auth_source: str

    @classmethod
    def from_environment(cls):
        """Build the settings from the environment, falling back to the project defaults."""
        return cls(
            host=os.environ.get('MONGO_HOST', 'localhost'),
            # 27018 rather than MongoDB's default 27017, so this project's server, which requires
            # a login, can run beside the one the CS 465 Travlr project uses without a login.
            port=int(os.environ.get('MONGO_PORT', '27018')),
            database=os.environ.get('MONGO_DB', 'aac'),
            collection=os.environ.get('MONGO_COLLECTION', 'animals'),
            # The accounts are created in the admin database, so MongoDB has to be told to look
            # them up there. Missing this was what broke my first login in CS 340.
            auth_source=os.environ.get('MONGO_AUTH_SOURCE', 'admin'),
        )


def admin_account():
    """The administrator account, used only by setup_database.py."""
    return Account(_required('MONGO_ADMIN_USER'), _required('MONGO_ADMIN_PASSWORD'))


def editor_account():
    """The read/write account for maintaining shelter records."""
    return Account(_required('MONGO_EDITOR_USER'), _required('MONGO_EDITOR_PASSWORD'))


def dashboard_account():
    """The read-only account the dashboard connects with."""
    return Account(_required('MONGO_DASHBOARD_USER'), _required('MONGO_DASHBOARD_PASSWORD'))
