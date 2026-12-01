package com.bugtrack.security;

import com.bugtrack.exception.ValidationException;
import java.nio.charset.StandardCharsets;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Hashes and checks passwords with BCrypt and a fresh random salt per password (FR-01, NFR-01). A password is never
 * stored, logged or shown; only its hash is.
 *
 * <p>BCrypt reads at most 72 bytes and silently ignores the rest, so {@link #validate(String)} refuses longer
 * passwords instead of accepting a password that is only partly checked.</p>
 */
public class PasswordHasher {

    /** The shortest password accepted. */
    public static final int MIN_LENGTH = 8;
    /** BCrypt's limit in bytes (UTF-8). */
    public static final int MAX_BYTES = 72;

    private static final int DEFAULT_ROUNDS = 10;

    private final int rounds;

    /** Creates a hasher with the standard work factor, 2<sup>10</sup> rounds. */
    public PasswordHasher() {
        this(DEFAULT_ROUNDS);
    }

    /**
     * Creates a hasher with a chosen work factor. Higher is slower and harder to guess; tests use a low value to
     * stay fast.
     *
     * @param rounds the base-2 logarithm of the number of rounds, from 4 to 31
     * @throws IllegalArgumentException if the value is outside that range
     */
    public PasswordHasher(int rounds) {
        if (rounds < 4 || rounds > 31) {
            throw new IllegalArgumentException("rounds must be between 4 and 31, but was " + rounds);
        }
        this.rounds = rounds;
    }

    /**
     * Checks that a password is acceptable.
     *
     * @param password the plain password
     * @throws ValidationException if it is missing, too short or too long
     */
    public void validate(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new ValidationException("The password must be at least " + MIN_LENGTH + " characters long.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new ValidationException("The password is too long (at most " + MAX_BYTES + " bytes).");
        }
    }

    /**
     * Turns a password into a salted BCrypt hash.
     *
     * @param password the plain password
     * @return the hash, about 60 characters long
     * @throws ValidationException if the password is not acceptable
     */
    public String hash(String password) {
        validate(password);
        return BCrypt.hashpw(password, BCrypt.gensalt(rounds));
    }

    /**
     * Checks a password against a stored hash. It answers {@code false}, never an exception, for a missing or
     * malformed hash.
     *
     * @param password the plain password as typed
     * @param hash     the stored hash
     * @return {@code true} if the password belongs to the hash
     */
    public boolean matches(String password, String hash) {
        if (password == null || hash == null) {
            return false;
        }
        try {
            return BCrypt.checkpw(password, hash);
        } catch (RuntimeException e) {
            // jBCrypt throws several different exceptions for a malformed hash; none of them is a match
            return false;
        }
    }
}
