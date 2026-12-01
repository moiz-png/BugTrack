package com.bugtrack.exception;

/**
 * Thrown when someone cannot be identified: the login details are wrong, the account is deactivated, or the
 * session has ended or expired (FR-01, FR-02, NFR-05).
 */
public class AuthenticationException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message why the person could not be identified. For a failed login it never says whether the email or
     *                the password was wrong.
     */
    public AuthenticationException(String message) {
        super(message);
    }
}
