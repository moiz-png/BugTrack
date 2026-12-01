package com.bugtrack.exception;

/**
 * Thrown when something the caller asked for does not exist, for example a bug number that was never used.
 */
public class NotFoundException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what does not exist, for example {@code "Bug #12 does not exist."}
     */
    public NotFoundException(String message) {
        super(message);
    }
}
