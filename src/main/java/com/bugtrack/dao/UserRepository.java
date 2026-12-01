package com.bugtrack.dao;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes {@link User users}.
 */
public interface UserRepository {

    /**
     * Finds a user by id.
     *
     * @param id the user's id
     * @return the user, or empty if there is none
     */
    Optional<User> findById(long id);

    /**
     * Finds a user by login email. The match ignores upper and lower case.
     *
     * @param email the email address
     * @return the user, or empty if there is none
     */
    Optional<User> findByEmail(String email);

    /**
     * Checks whether an email is already taken. The match ignores upper and lower case.
     *
     * @param email the email address
     * @return {@code true} if a user has this email
     */
    boolean existsByEmail(String email);

    /**
     * Lists all users, ordered by name.
     *
     * @return every user, active or not
     */
    List<User> findAll();

    /**
     * Lists the users with a role, ordered by name.
     *
     * @param role the role
     * @return the users, active or not
     */
    List<User> findByRole(Role role);

    /**
     * Lists the active users with a role, ordered by name. Used for the "assign to developer" list (FR-15).
     *
     * @param role the role
     * @return the active users
     */
    List<User> findActiveByRole(Role role);

    /**
     * Saves a user: inserts it if it is new, otherwise updates the stored one.
     *
     * @param user the user to save
     * @return the saved user, with its id filled in. Use the returned object from now on.
     */
    User save(User user);
}
