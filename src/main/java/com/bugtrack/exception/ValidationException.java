package com.bugtrack.exception;

/**
 * Thrown when input fails a rule, such as a title that is too short or a missing reason (FR-10).
 */
public class ValidationException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the input and how to fix it
     */
    public ValidationException(String message) {
        super(message);
    }
}
