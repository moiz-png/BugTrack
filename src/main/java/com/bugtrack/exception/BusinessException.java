package com.bugtrack.exception;

/**
 * A business rule stopped an action: the user is not allowed to do it, the bug is in the wrong stage for it, the
 * input is invalid, or something does not exist. The message is written for the person who triggered the action and
 * can be shown to them as it is.
 *
 * <p>This is different from {@link DataAccessException}, which means the database or the data layer failed.</p>
 */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what went wrong, in plain words for the user
     */
    public BusinessException(String message) {
        super(message);
    }
}
