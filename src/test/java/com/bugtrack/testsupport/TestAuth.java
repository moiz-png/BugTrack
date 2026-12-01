package com.bugtrack.testsupport;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.security.PermissionPolicy;
import com.bugtrack.service.AuthService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An {@link AuthService} for service unit tests: whoever the test marks as logged in is authenticated, and the
 * role check is the real {@link PermissionPolicy}, so tests see the same refusals as production.
 */
public final class TestAuth implements AuthService {

    private final Map<Long, User> loggedIn = new HashMap<>();
    private final List<Long> loggedOut = new ArrayList<>();

    /**
     * Marks users as logged in.
     *
     * @param users the users
     * @return this, for chaining
     */
    public TestAuth loggedIn(User... users) {
        for (User user : users) {
            loggedIn.put(user.getId(), user);
        }
        return this;
    }

    /**
     * Returns the ids passed to {@link #logout(long)}, in order.
     *
     * @return the ids of the users who were logged out
     */
    public List<Long> loggedOut() {
        return loggedOut;
    }

    @Override
    public User login(String email, String password) {
        throw new UnsupportedOperationException("TestAuth does not log in; mark users with loggedIn(...)");
    }

    @Override
    public void logout(long userId) {
        loggedIn.remove(userId);
        loggedOut.add(userId);
    }

    @Override
    public boolean isLoggedIn(long userId) {
        return loggedIn.containsKey(userId);
    }

    @Override
    public User authenticate(long userId) {
        User user = loggedIn.get(userId);
        if (user == null) {
            throw new AuthenticationException("You are not logged in. Please log in.");
        }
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
}
