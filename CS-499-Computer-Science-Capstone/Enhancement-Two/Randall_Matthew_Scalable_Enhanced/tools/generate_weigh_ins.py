"""
File:        generate_weigh_ins.py
Project:     Scalable, a weight-tracking app (Option 3)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     November 19, 2026
Version:     1.0

Description: Builds the large data set of ten years of one user's daily weigh-ins. It is
             written to two places: app/src/test/resources, for LookupBenchmarkTest and
             WeightTrendTest, and app/src/debug/assets, for the demo account that debug
             builds create (DemoAccountLoader).

The numbers follow the pattern of a real person's log rather than random noise, so the benchmark
and the trend tests see the kind of history the app would actually hold:

  * a steady loss over the first year and a half, a slow regain, and a second, smaller loss
  * a few pounds gained over each Thanksgiving-to-New-Year stretch and lost again by spring
  * a weekly swing, heavier after the weekend and lighter by Friday
  * day-to-day water-weight noise of about a pound either way
  * missed days, plus a few week-long gaps for vacations
  * a small share of weigh-ins typed in a day or more late, so their IDs are out of date order,
    the same way they would be in the daily_weight table

The random seed is fixed, so running the script again produces the same file.

Run from the project folder:  python tools/generate_weigh_ins.py
"""

import csv
import math
import os
import random
from datetime import date, timedelta

SEED = 499
FIRST_DAY = date(2016, 11, 19)
LAST_DAY = date(2026, 11, 18)
START_WEIGHT = 238.0

PROJECT = os.path.join(os.path.dirname(__file__), "..")
OUTPUTS = [
    os.path.join(PROJECT, "app", "src", "test", "resources", "weigh_ins_ten_years.csv"),
    os.path.join(PROJECT, "app", "src", "debug", "assets", "weigh_ins_ten_years.csv"),
]


def long_term_weight(days_in):
    """The underlying weight on a given day, before the seasonal, weekly and daily swings."""
    if days_in < 540:                       # first loss, about 40 lb over 18 months
        return START_WEIGHT - 40.0 * (1 - math.exp(-days_in / 220.0)) / (1 - math.exp(-540 / 220.0))
    low = START_WEIGHT - 40.0
    if days_in < 1640:                      # slow regain of about 14 lb over three years
        return low + 14.0 * (days_in - 540) / 1100.0
    if days_in < 2100:                      # second, smaller loss
        return low + 14.0 - 17.0 * (days_in - 1640) / 460.0
    # holding steady, drifting a little
    return low - 3.0 + 2.5 * math.sin((days_in - 2100) / 400.0)


def holiday_bump(day):
    """Extra pounds carried from Thanksgiving through the end of winter."""
    # Days since November 20 of the current holiday season.
    season_start = date(day.year if day.month >= 11 else day.year - 1, 11, 20)
    since = (day - season_start).days
    if since < 0 or since > 130:
        return 0.0
    if since <= 45:                         # gaining through New Year
        return 4.0 * since / 45.0
    return 4.0 * (1 - (since - 45) / 85.0)  # losing it again by spring


def weekly_swing(day):
    """Heavier on Monday after the weekend, lightest on Friday."""
    return [0.9, 0.5, 0.2, -0.2, -0.5, -0.1, 0.4][day.weekday()]


def main():
    rng = random.Random(SEED)
    vacations = set()
    for _ in range(14):                     # about one or two trips a year
        start = FIRST_DAY + timedelta(days=rng.randrange((LAST_DAY - FIRST_DAY).days))
        for d in range(rng.randint(5, 10)):
            vacations.add(start + timedelta(days=d))

    rows = []                               # (date, weight) in date order
    day = FIRST_DAY
    while day <= LAST_DAY:
        if day not in vacations and rng.random() > 0.07:
            days_in = (day - FIRST_DAY).days
            weight = (long_term_weight(days_in) + holiday_bump(day) + weekly_swing(day)
                      + rng.gauss(0, 0.8))
            rows.append((day, round(weight, 1)))
        day += timedelta(days=1)

    # Hand out IDs in the order the weigh-ins were typed in. Most are entered the same day, but
    # about 3% are entered late, after a few newer ones, so their IDs come out of date order.
    late = [r for r in rows if rng.random() < 0.03]
    late_set = set(late)
    order = []
    held = []
    for r in rows:
        if r in late_set:
            held.append((r, rng.randint(1, 4)))
        else:
            order.append(r)
        still_held = []
        for item, wait in held:
            if wait <= 0:
                order.append(item)
            else:
                still_held.append((item, wait - 1))
        held = still_held
    order.extend(item for item, _ in held)

    for output in OUTPUTS:
        os.makedirs(os.path.dirname(output), exist_ok=True)
        with open(output, "w", newline="") as f:
            writer = csv.writer(f, lineterminator="\n")
            writer.writerow(["id", "entry_date", "weight"])
            for new_id, (d, w) in enumerate(order, start=1):
                writer.writerow([new_id, d.isoformat(), f"{w:.1f}"])
        print(f"Wrote {len(order)} weigh-ins to {os.path.normpath(output)}")


if __name__ == "__main__":
    main()
