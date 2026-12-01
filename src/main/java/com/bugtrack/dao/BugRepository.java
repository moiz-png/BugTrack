package com.bugtrack.dao;

/**
 * Reads and writes {@link com.bugtrack.domain.Bug bugs}. Services depend on this interface, so tests can replace
 * it with a mock instead of a database.
 */
public interface BugRepository extends BugReader, BugWriter {
}
