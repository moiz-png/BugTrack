package com.bugtrack.service;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.PermissionDeniedException;

/**
 * Logging in and out, the session of each logged-in user, and the check that sits in front of every other service
 * method (FR-01 to FR-03, NFR-05).
 *
 * <p>Every other service takes the id of the user who wants to act and calls {@link #authorize} first. It looks the
 * user up again in the database each time, so a role or account change takes effect immediately and a role claimed
 * by the user interface is never trusted.</p>
 */
public interface AuthService {

    /**
     * Logs a user in and starts their session. The password is checked against its BCrypt hash.
     *
     * @param email    the login email; case does not matter
     * @param password the plain password as typed
     * @return the logged-in user
     * @throws AuthenticationException if the email or password is wrong or the account is deactivated; the message
     *                                 never says which, so it cannot be used to find out who has an account
     */
    User login(String email, String password);

    /**
     * Ends a user's session. Afterwards {@link #authenticate} fails for them until they log in again.
     *
     * @param userId the user's id; nothing happens if they are not logged in
     */
    void logout(long userId);

    /**
     * Tells whether a user has a live session.
     *
     * @param userId the user's id
     * @return {@code true} if they are logged in and the session has not expired
     */
    boolean isLoggedIn(long userId);

    /**
     * Confirms that a user is logged in and returns them, freshly read from the database.
     *
     * @param userId the user's id
     * @return the user
     * @throws AuthenticationException if there is no live session, it has expired, or the account has since been
     *                                 deactivated or deleted
     */
    User authenticate(long userId);

    /**
     * Confirms that a user is logged in and has one of the given roles.
     *
     * @param userId  the user's id
     * @param allowed the roles that may continue; if none are given, any logged-in user may
     * @return the user
     * @throws AuthenticationException   if the user is not logged in, as for {@link #authenticate}
     * @throws PermissionDeniedException if the user's role is not one of the allowed roles
     */
    User authorize(long userId, Role... allowed);
}
