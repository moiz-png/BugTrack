package com.bugtrack.exception;

/**
 * Thrown when a write is refused because someone else changed the data first, for example a bulk close that finds
 * one of the bugs is no longer in the expected status. The whole transaction is rolled back, so nothing was saved.
 * The UI can ask the user to reload and try again (NFR-12).
 */
public class ConcurrentUpdateException extends DataAccessException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what changed underneath the caller
     */
    public ConcurrentUpdateException(String message) {
        super(message);
    }
}
