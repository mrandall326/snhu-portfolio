/*
 * File:        MutableClock.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 9, 2026
 * Version:     1.0
 *
 * Description: A clock for unit tests that only moves when a test tells it to.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * A test clock that starts at a fixed moment and moves forward only when advance() is called.
 * Classes that take a Clock, like LoginThrottle, can be tested against minutes or hours of
 * time passing without the test actually waiting.
 *
 * @author Matthew Randall
 * @version 1.0
 */
final class MutableClock extends Clock {

    private Instant now;

    /** Starts the clock at noon UTC on November 9, 2026. */
    MutableClock() {
        this(Instant.parse("2026-11-09T12:00:00Z"));
    }

    MutableClock(Instant start) {
        this.now = start;
    }

    /** Moves the clock forward by the given amount. */
    void advance(Duration amount) {
        now = now.plus(amount);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        // Tests only use UTC, so the same clock is returned.
        return this;
    }

    @Override
    public Instant instant() {
        return now;
    }
}
