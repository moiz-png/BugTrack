package com.bugtrack.testsupport;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * A clock a test can move forward, for testing timeouts and timestamps without waiting.
 */
public final class MutableClock extends Clock {

    private Instant now;

    /**
     * Creates a clock that starts at a fixed moment: 1 December 2026, 09:00 UTC.
     */
    public MutableClock() {
        this(Instant.parse("2026-12-01T09:00:00Z"));
    }

    /**
     * Creates a clock that starts at a given moment.
     *
     * @param start the first time the clock shows
     */
    public MutableClock(Instant start) {
        this.now = start;
    }

    /**
     * Moves the clock forward.
     *
     * @param amount how far to move it
     */
    public void advance(Duration amount) {
        now = now.plus(amount);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return now;
    }
}
