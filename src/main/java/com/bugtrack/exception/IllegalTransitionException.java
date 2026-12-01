package com.bugtrack.exception;

/**
 * Thrown when a bug is asked to make a lifecycle move that its current status does not allow, such as closing a bug
 * that nobody has verified (FR-17).
 */
public class IllegalTransitionException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message which move is not possible and why
     */
    public IllegalTransitionException(String message) {
        super(message);
    }
}
