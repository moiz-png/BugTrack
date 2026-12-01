package com.bugtrack.exception;

/**
 * Thrown when the user's role does not allow an action (FR-03, NFR-03). The check happens in the service layer, so
 * it cannot be bypassed by the user interface.
 */
public class PermissionDeniedException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message why the action is not allowed
     */
    public PermissionDeniedException(String message) {
        super(message);
    }
}
