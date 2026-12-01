package com.bugtrack.service;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import java.util.List;

/**
 * User accounts (FR-04, FR-05). Anyone logged in can list users, because every screen needs developer and tester
 * names; only the Admin / PM can create, change, deactivate or reset a password.
 *
 * <p>Every method takes the id of the user who acts and checks their session and role first.</p>
 */
public interface UserService {

    /**
     * Lists every user, active or not, ordered by name.
     *
     * @param actorId the logged-in user
     * @return all users
     * @throws AuthenticationException if the actor is not logged in
     */
    List<User> listAll(long actorId);

    /**
     * Lists the users with a role, ordered by name.
     *
     * @param actorId the logged-in user
     * @param role    the role
     * @return the users with that role, active or not
     * @throws AuthenticationException if the actor is not logged in
     */
    List<User> listByRole(long actorId, Role role);

    /**
     * Finds one user.
     *
     * @param actorId the logged-in user
     * @param userId  the user to find
     * @return the user
     * @throws AuthenticationException if the actor is not logged in
     * @throws NotFoundException       if there is no such user
     */
    User get(long actorId, long userId);

    /**
     * Creates a user account. The password is stored only as a BCrypt hash.
     *
     * @param actorId  the Admin / PM creating it
     * @param name     the full name
     * @param email    the login email; must not be used by another user
     * @param role     the new user's role
     * @param password the initial password in plain text
     * @return the created user
     * @throws PermissionDeniedException if the actor is not an Admin / PM
     * @throws ValidationException       if the name, email, role or password is invalid, or the email is taken
     */
    User create(long actorId, String name, String email, Role role, String password);

    /**
     * Changes a user's name, email and role.
     *
     * @param actorId the Admin / PM making the change
     * @param userId  the user to change
     * @param name    the new name
     * @param email   the new email; must not be used by another user
     * @param role    the new role; the last active Admin / PM cannot be given another role
     * @return the updated user
     * @throws PermissionDeniedException if the actor is not an Admin / PM
     * @throws NotFoundException         if there is no such user
     * @throws ValidationException       if a value is invalid, the email is taken, or no Admin / PM would remain
     */
    User update(long actorId, long userId, String name, String email, Role role);

    /**
     * Activates or deactivates an account. A deactivated user cannot log in and loses their session at once
     * (FR-02). An Admin / PM cannot deactivate themselves or the last active Admin / PM.
     *
     * @param actorId the Admin / PM making the change
     * @param userId  the user
     * @param active  {@code true} to activate, {@code false} to deactivate
     * @throws PermissionDeniedException if the actor is not an Admin / PM
     * @throws NotFoundException         if there is no such user
     * @throws ValidationException       if it would lock everybody out
     */
    void setActive(long actorId, long userId, boolean active);

    /**
     * Sets a new password for a user and ends their sessions (FR-05).
     *
     * @param actorId     the Admin / PM resetting it
     * @param userId      the user
     * @param newPassword the new password in plain text
     * @throws PermissionDeniedException if the actor is not an Admin / PM
     * @throws NotFoundException         if there is no such user
     * @throws ValidationException       if the password is not acceptable
     */
    void resetPassword(long actorId, long userId, String newPassword);
}
