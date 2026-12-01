package com.bugtrack.exception;

/**
 * Thrown when the data layer fails: the database configuration is missing or invalid, the connection pool or
 * Hibernate cannot start, or a query or transaction fails. It is unchecked so that service code does not have
 * to declare it, and it always carries the original cause.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message what went wrong, written so a developer knows what to fix
     */
    public DataAccessException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a message and the underlying cause.
     *
     * @param message what went wrong, written so a developer knows what to fix
     * @param cause   the original exception, such as a {@link java.sql.SQLException}
     */
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
