package com.bugtrack.factory;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.security.PasswordHasher;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds users and is the one place that knows the rules for a user's fields (Factory pattern, FR-04): a name, a
 * well-formed email, a role, and a password that is turned into a BCrypt hash before it goes anywhere. The plain
 * password is never kept in the {@link User}.
 */
public class UserFactory {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final PasswordHasher hasher;

    /**
     * Creates the factory.
     *
     * @param hasher turns passwords into hashes
     */
    public UserFactory(PasswordHasher hasher) {
        if (hasher == null) {
            throw new IllegalArgumentException("hasher must not be null");
        }
        this.hasher = hasher;
    }

    /**
     * Creates a new active user.
     *
     * @param name     the full name
     * @param email    the login email
     * @param role     the role
     * @param password the initial password in plain text
     * @return a new, unsaved user whose password is stored only as a hash
     * @throws ValidationException if the name, email, role or password is invalid
     */
    public User create(String name, String email, Role role, String password) {
        String cleanName = validName(name);
        String cleanEmail = validEmail(email);
        if (role == null) {
            throw new ValidationException("Choose a role for the user.");
        }
        return new User(cleanName, cleanEmail, hasher.hash(password), role);
    }

    /**
     * Checks and cleans a name.
     *
     * @param name the name as typed
     * @return the name without surrounding spaces
     * @throws ValidationException if it is empty or longer than 100 characters
     */
    public static String validName(String name) {
        String text = name == null ? "" : name.trim();
        if (text.isEmpty()) {
            throw new ValidationException("A user needs a name.");
        }
        if (text.length() > 100) {
            throw new ValidationException("The name must be at most 100 characters.");
        }
        return text;
    }

    /**
     * Checks and cleans an email address. Emails are stored in lower case.
     *
     * @param email the email as typed
     * @return the email in lower case without surrounding spaces
     * @throws ValidationException if it is empty, too long or not shaped like an email
     */
    public static String validEmail(String email) {
        String text = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) {
            throw new ValidationException("A user needs an email.");
        }
        if (text.length() > 150 || !EMAIL.matcher(text).matches()) {
            throw new ValidationException("\"" + email.trim() + "\" is not a valid email address.");
        }
        return text;
    }
}
