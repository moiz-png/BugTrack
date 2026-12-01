package com.bugtrack.service.impl;

import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.factory.UserFactory;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.UserService;
import java.util.List;

/**
 * {@link UserService} on a {@link UserRepository}. It never lets the last active Admin / PM be removed, because
 * then nobody could manage users any more.
 */
public class UserServiceImpl implements UserService {

    private final AuthService auth;
    private final UserRepository users;
    private final PasswordHasher hasher;
    private final UserFactory factory;

    /**
     * Creates the service.
     *
     * @param auth   checks who is acting
     * @param users  where users are read and saved
     * @param hasher hashes passwords
     */
    public UserServiceImpl(AuthService auth, UserRepository users, PasswordHasher hasher) {
        if (auth == null || users == null || hasher == null) {
            throw new IllegalArgumentException("auth, users and hasher are required");
        }
        this.auth = auth;
        this.users = users;
        this.hasher = hasher;
        this.factory = new UserFactory(hasher);
    }

    @Override
    public List<User> listAll(long actorId) {
        auth.authenticate(actorId);
        return users.findAll();
    }

    @Override
    public List<User> listByRole(long actorId, Role role) {
        auth.authenticate(actorId);
        return users.findByRole(role);
    }

    @Override
    public User get(long actorId, long userId) {
        auth.authenticate(actorId);
        return Lookups.user(users, userId);
    }

    @Override
    public User create(long actorId, String name, String email, Role role, String password) {
        auth.authorize(actorId, Role.ADMIN);
        requireEmailFree(UserFactory.validEmail(email), null);
        return users.save(factory.create(name, email, role, password));
    }

    @Override
    public User update(long actorId, long userId, String name, String email, Role role) {
        auth.authorize(actorId, Role.ADMIN);
        User user = Lookups.user(users, userId);
        String cleanName = UserFactory.validName(name);
        String cleanEmail = UserFactory.validEmail(email);
        if (role == null) {
            throw new ValidationException("Choose a role for the user.");
        }
        requireEmailFree(cleanEmail, user.getId());
        if (user.getRole() == Role.ADMIN && role != Role.ADMIN && user.isActive()) {
            requireAnotherActiveAdmin(user);
        }
        user.setName(cleanName);
        user.setEmail(cleanEmail);
        user.setRole(role);
        return users.save(user);
    }

    @Override
    public void setActive(long actorId, long userId, boolean active) {
        auth.authorize(actorId, Role.ADMIN);
        User user = Lookups.user(users, userId);
        if (!active) {
            if (actorId == userId) {
                throw new ValidationException("You cannot deactivate your own account.");
            }
            if (user.getRole() == Role.ADMIN && user.isActive()) {
                requireAnotherActiveAdmin(user);
            }
        }
        user.setActive(active);
        users.save(user);
        if (!active) {
            auth.logout(userId);
        }
    }

    @Override
    public void resetPassword(long actorId, long userId, String newPassword) {
        auth.authorize(actorId, Role.ADMIN);
        User user = Lookups.user(users, userId);
        user.setPasswordHash(hasher.hash(newPassword));
        users.save(user);
        if (actorId != userId) {
            auth.logout(userId);      // whoever had the old password is signed out; an Admin keeps their own session
        }
    }

    private void requireEmailFree(String email, Long ignoreUserId) {
        users.findByEmail(email)
                .filter(other -> !other.getId().equals(ignoreUserId))
                .ifPresent(other -> {
                    throw new ValidationException("A user with the email " + email + " already exists.");
                });
    }

    private void requireAnotherActiveAdmin(User admin) {
        boolean another = users.findActiveByRole(Role.ADMIN).stream()
                .anyMatch(other -> !other.getId().equals(admin.getId()));
        if (!another) {
            throw new ValidationException("At least one active Admin / PM must remain.");
        }
    }
}
