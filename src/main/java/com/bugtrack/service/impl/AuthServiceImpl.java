package com.bugtrack.service.impl;

import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.security.PermissionPolicy;
import com.bugtrack.service.AuthService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link AuthService} that keeps sessions in memory (NFR-05): they live only as long as the application runs and
 * are gone after logout.
 *
 * <p>A session ends by itself after a period without activity. Each successful {@link #authenticate} call counts
 * as activity.</p>
 */
public class AuthServiceImpl implements AuthService {

    static final String LOGIN_FAILED = "Invalid email or password.";

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final Clock clock;
    private final Duration idleTimeout;
    /** A real hash that matches no password, so a login for an unknown email takes as long as a real one. */
    private final String unknownUserHash;
    private final Map<Long, Instant> lastActivity = new ConcurrentHashMap<>();

    /**
     * Creates the service with an eight-hour idle timeout and the system clock.
     *
     * @param users  where users are read from
     * @param hasher checks passwords
     */
    public AuthServiceImpl(UserRepository users, PasswordHasher hasher) {
        this(users, hasher, Clock.systemDefaultZone(), Duration.ofHours(8));
    }

    /**
     * Creates the service.
     *
     * @param users       where users are read from
     * @param hasher      checks passwords
     * @param clock       the source of the current time; tests pass a controllable clock
     * @param idleTimeout how long a session may stay unused before it ends
     */
    public AuthServiceImpl(UserRepository users, PasswordHasher hasher, Clock clock, Duration idleTimeout) {
        if (users == null || hasher == null || clock == null || idleTimeout == null || idleTimeout.isNegative()
                || idleTimeout.isZero()) {
            throw new IllegalArgumentException("users, hasher, clock and a positive idleTimeout are required");
        }
        this.users = users;
        this.hasher = hasher;
        this.clock = clock;
        this.idleTimeout = idleTimeout;
        this.unknownUserHash = hasher.hash("no-account-has-this-password");
    }

    @Override
    public User login(String email, String password) {
        User user = email == null ? null : users.findByEmail(email).orElse(null);
        // always compute a BCrypt check, so timing does not reveal whether the email exists
        boolean passwordOk = hasher.matches(password, user == null ? unknownUserHash : user.getPasswordHash());
        if (user == null || !passwordOk || !user.isActive()) {
            throw new AuthenticationException(LOGIN_FAILED);
        }
        lastActivity.put(user.getId(), clock.instant());
        return user;
    }

    @Override
    public void logout(long userId) {
        lastActivity.remove(userId);
    }

    @Override
    public boolean isLoggedIn(long userId) {
        Instant last = lastActivity.get(userId);
        return last != null && !expired(last);
    }

    @Override
    public User authenticate(long userId) {
        Instant last = lastActivity.get(userId);
        if (last == null) {
            throw new AuthenticationException("You are not logged in. Please log in.");
        }
        if (expired(last)) {
            lastActivity.remove(userId);
            throw new AuthenticationException("Your session has expired. Please log in again.");
        }
        User user = users.findById(userId).orElse(null);
        if (user == null || !user.isActive()) {
            lastActivity.remove(userId);
            throw new AuthenticationException("This account is no longer active.");
        }
        lastActivity.put(userId, clock.instant());
        return user;
    }

    @Override
    public User authorize(long userId, Role... allowed) {
        User user = authenticate(userId);
        if (allowed != null && allowed.length > 0) {
            PermissionPolicy.requireRole(user, allowed);
        }
        return user;
    }

    private boolean expired(Instant last) {
        return Duration.between(last, clock.instant()).compareTo(idleTimeout) > 0;
    }
}
