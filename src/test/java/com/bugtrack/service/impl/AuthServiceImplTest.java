package com.bugtrack.service.impl;

import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.testsupport.MutableClock;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthServiceImplTest {

    private static final PasswordHasher HASHER = new PasswordHasher(4);

    private UserRepository users;
    private MutableClock clock;
    private AuthServiceImpl auth;
    private User admin;
    private User developer;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        clock = new MutableClock();
        auth = new AuthServiceImpl(users, HASHER, clock, Duration.ofMinutes(30));
        admin = withPassword(user(1, "Ayesha Khan", Role.ADMIN), "admin-password");
        developer = withPassword(user(2, "Ali Raza", Role.DEVELOPER), "dev-password");
        when(users.findByEmail("admin@bugtrack.dev")).thenReturn(Optional.of(admin));
        when(users.findById(1)).thenReturn(Optional.of(admin));
        when(users.findByEmail("ali.raza@bugtrack.dev")).thenReturn(Optional.of(developer));
        when(users.findById(2)).thenReturn(Optional.of(developer));
        when(users.findByEmail("nobody@bugtrack.dev")).thenReturn(Optional.empty());
    }

    private static User withPassword(User user, String password) {
        user.setPasswordHash(HASHER.hash(password));
        user.setEmail(user.getRole() == Role.ADMIN ? "admin@bugtrack.dev" : "ali.raza@bugtrack.dev");
        return user;
    }

    // ----- login (FR-01, FR-02) -----

    @Test
    void logsInWithTheRightPassword() {
        User loggedIn = auth.login("admin@bugtrack.dev", "admin-password");

        assertSame(admin, loggedIn);
        assertTrue(auth.isLoggedIn(1));
    }

    @Test
    void refusesAWrongPassword() {
        AuthenticationException e = assertThrows(AuthenticationException.class,
                () -> auth.login("admin@bugtrack.dev", "wrong-password"));

        assertEquals("Invalid email or password.", e.getMessage());
        assertFalse(auth.isLoggedIn(1));
    }

    @Test
    void refusesAnUnknownEmailWithTheSameMessage() {
        AuthenticationException e = assertThrows(AuthenticationException.class,
                () -> auth.login("nobody@bugtrack.dev", "whatever-password"));

        assertEquals("Invalid email or password.", e.getMessage());
    }

    @Test
    void refusesADeactivatedAccountEvenWithTheRightPassword() {
        admin.setActive(false);

        AuthenticationException e = assertThrows(AuthenticationException.class,
                () -> auth.login("admin@bugtrack.dev", "admin-password"));

        assertEquals("Invalid email or password.", e.getMessage(), "the message does not reveal why");
        assertFalse(auth.isLoggedIn(1));
    }

    @Test
    void refusesMissingDetails() {
        assertThrows(AuthenticationException.class, () -> auth.login(null, "admin-password"));
        assertThrows(AuthenticationException.class, () -> auth.login("admin@bugtrack.dev", null));
        assertThrows(AuthenticationException.class, () -> auth.login("admin@bugtrack.dev", ""));
    }

    @Test
    void theFailureMessageNeverSaysWhetherTheEmailExists() {
        String wrongPassword = assertThrows(AuthenticationException.class,
                () -> auth.login("admin@bugtrack.dev", "nope-nope-nope")).getMessage();
        String unknownEmail = assertThrows(AuthenticationException.class,
                () -> auth.login("nobody@bugtrack.dev", "nope-nope-nope")).getMessage();

        assertEquals(wrongPassword, unknownEmail);
    }

    // ----- sessions (NFR-05) -----

    @Test
    void aUserWhoNeverLoggedInIsNotAuthenticated() {
        AuthenticationException e = assertThrows(AuthenticationException.class, () -> auth.authenticate(1));

        assertTrue(e.getMessage().contains("not logged in"), e.getMessage());
    }

    @Test
    void aLoggedInUserIsAuthenticatedWithAFreshRecord() {
        auth.login("admin@bugtrack.dev", "admin-password");

        assertSame(admin, auth.authenticate(1));
    }

    @Test
    void afterLogoutTheSessionIsGone() {
        auth.login("admin@bugtrack.dev", "admin-password");

        auth.logout(1);

        assertFalse(auth.isLoggedIn(1));
        assertThrows(AuthenticationException.class, () -> auth.authenticate(1));
    }

    @Test
    void loggingOutSomeoneWhoIsNotLoggedInIsHarmless() {
        auth.logout(99);

        assertFalse(auth.isLoggedIn(99));
    }

    @Test
    void sessionsAreIndependent() {
        auth.login("admin@bugtrack.dev", "admin-password");
        auth.login("ali.raza@bugtrack.dev", "dev-password");

        auth.logout(1);

        assertFalse(auth.isLoggedIn(1));
        assertTrue(auth.isLoggedIn(2));
    }

    @Test
    void aSessionExpiresAfterTheIdleTimeout() {
        auth.login("admin@bugtrack.dev", "admin-password");

        clock.advance(Duration.ofMinutes(31));

        assertFalse(auth.isLoggedIn(1));
        AuthenticationException e = assertThrows(AuthenticationException.class, () -> auth.authenticate(1));
        assertTrue(e.getMessage().contains("expired"), e.getMessage());
        assertThrows(AuthenticationException.class, () -> auth.authenticate(1), "and it stays ended");
    }

    @Test
    void activityKeepsASessionAlive() {
        auth.login("admin@bugtrack.dev", "admin-password");

        for (int i = 0; i < 5; i++) {
            clock.advance(Duration.ofMinutes(20));
            assertSame(admin, auth.authenticate(1));
        }

        assertTrue(auth.isLoggedIn(1), "100 minutes in total, but never 30 minutes idle");
    }

    @Test
    void aDeactivatedAccountLosesItsSessionAtOnce() {
        auth.login("admin@bugtrack.dev", "admin-password");
        admin.setActive(false);

        AuthenticationException e = assertThrows(AuthenticationException.class, () -> auth.authenticate(1));

        assertTrue(e.getMessage().contains("no longer active"), e.getMessage());
        assertFalse(auth.isLoggedIn(1));
    }

    @Test
    void aDeletedAccountLosesItsSession() {
        auth.login("admin@bugtrack.dev", "admin-password");
        when(users.findById(1)).thenReturn(Optional.empty());

        assertThrows(AuthenticationException.class, () -> auth.authenticate(1));
    }

    // ----- roles (FR-03) -----

    @Test
    void authorizeAcceptsAnAllowedRole() {
        auth.login("admin@bugtrack.dev", "admin-password");

        assertSame(admin, auth.authorize(1, Role.ADMIN));
        assertSame(admin, auth.authorize(1, Role.QA_TESTER, Role.ADMIN));
    }

    @Test
    void authorizeRefusesARoleThatIsNotAllowed() {
        auth.login("ali.raza@bugtrack.dev", "dev-password");

        PermissionDeniedException e = assertThrows(PermissionDeniedException.class,
                () -> auth.authorize(2, Role.ADMIN, Role.QA_TESTER));

        assertEquals("Your role (Developer) is not allowed to do this.", e.getMessage());
    }

    @Test
    void authorizeWithNoRolesAcceptsAnyLoggedInUser() {
        auth.login("ali.raza@bugtrack.dev", "dev-password");

        assertSame(developer, auth.authorize(2));
    }

    @Test
    void authorizeStillRequiresALogin() {
        assertThrows(AuthenticationException.class, () -> auth.authorize(1, Role.ADMIN));
    }

    @Test
    void aRoleChangeTakesEffectOnTheNextCallBecauseTheUserIsReadAgain() {
        auth.login("ali.raza@bugtrack.dev", "dev-password");
        developer.setRole(Role.QA_TESTER);

        assertThrows(PermissionDeniedException.class, () -> auth.authorize(2, Role.DEVELOPER));
        assertSame(developer, auth.authorize(2, Role.QA_TESTER));
    }

    @Test
    void theConstructorRequiresEverything() {
        assertThrows(IllegalArgumentException.class, () -> new AuthServiceImpl(null, HASHER));
        assertThrows(IllegalArgumentException.class,
                () -> new AuthServiceImpl(users, HASHER, clock, Duration.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new AuthServiceImpl(users, HASHER, null, Duration.ofMinutes(1)));
    }
}
