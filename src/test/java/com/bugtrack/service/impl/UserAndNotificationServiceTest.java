package com.bugtrack.service.impl;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static com.bugtrack.testsupport.Entities.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Notification;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.testsupport.TestAuth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The rules of user administration and notifications, with mocked repositories. */
class UserAndNotificationServiceTest {

    private static final PasswordHasher HASHER = new PasswordHasher(4);

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User secondAdmin = user(6, "Zainab Malik", Role.ADMIN);
    private final User developer = user(2, "Ali Raza", Role.DEVELOPER);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);

    private TestAuth auth;
    private UserRepository users;
    private UserServiceImpl userService;
    private NotificationRepository notifications;
    private NotificationServiceImpl notificationService;

    @BeforeEach
    void setUp() {
        auth = new TestAuth().loggedIn(admin, secondAdmin, developer, tester);
        users = mock(UserRepository.class);
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        when(users.findById(1)).thenReturn(Optional.of(admin));
        when(users.findById(6)).thenReturn(Optional.of(secondAdmin));
        when(users.findById(2)).thenReturn(Optional.of(developer));
        when(users.findById(4)).thenReturn(Optional.of(tester));
        when(users.findActiveByRole(Role.ADMIN)).thenReturn(List.of(admin, secondAdmin));
        userService = new UserServiceImpl(auth, users, HASHER);
        notifications = mock(NotificationRepository.class);
        notificationService = new NotificationServiceImpl(auth, notifications);
    }

    // ----- listing -----

    @Test
    void anyLoggedInUserCanListAndFindUsers() {
        when(users.findAll()).thenReturn(List.of(admin, developer));
        when(users.findByRole(Role.DEVELOPER)).thenReturn(List.of(developer));

        assertEquals(2, userService.listAll(4).size());
        assertEquals(List.of(developer), userService.listByRole(4, Role.DEVELOPER));
        assertSame(developer, userService.get(4, 2));
        assertThrows(NotFoundException.class, () -> userService.get(4, 99));
        assertThrows(AuthenticationException.class, () -> userService.listAll(99));
    }

    // ----- create -----

    @Test
    void createSavesAUserWithAHashedPassword() {
        User created = userService.create(1, "Sara Noor", "SARA@bugtrack.dev", Role.QA_TESTER, "a-good-password");

        assertEquals("sara@bugtrack.dev", created.getEmail());
        assertTrue(HASHER.matches("a-good-password", created.getPasswordHash()));
        verify(users).save(created);
    }

    @Test
    void createRefusesAnEmailThatIsAlreadyUsedInAnyCase() {
        when(users.findByEmail("ali.raza@bugtrack.dev")).thenReturn(Optional.of(developer));

        ValidationException e = assertThrows(ValidationException.class, () -> userService.create(1, "Another Ali",
                "Ali.Raza@bugtrack.dev", Role.DEVELOPER, "a-good-password"));

        assertEquals("A user with the email ali.raza@bugtrack.dev already exists.", e.getMessage());
        verify(users, never()).save(any());
    }

    // ----- update -----

    @Test
    void updateChangesNameEmailAndRole() {
        User updated = userService.update(1, 2, " Ali R. Raza ", "ali@bugtrack.dev", Role.QA_TESTER);

        assertEquals("Ali R. Raza", updated.getName());
        assertEquals("ali@bugtrack.dev", updated.getEmail());
        assertEquals(Role.QA_TESTER, updated.getRole());
    }

    @Test
    void updateMayKeepTheUsersOwnEmail() {
        when(users.findByEmail("ali.raza@bugtrack.dev")).thenReturn(Optional.of(developer));

        assertEquals("Ali Raza", userService.update(1, 2, "Ali Raza", "ali.raza@bugtrack.dev", Role.DEVELOPER).getName());
    }

    @Test
    void updateRefusesSomeoneElsesEmailAndAMissingRole() {
        when(users.findByEmail("hina.tariq@bugtrack.dev")).thenReturn(Optional.of(tester));

        assertThrows(ValidationException.class,
                () -> userService.update(1, 2, "Ali Raza", "hina.tariq@bugtrack.dev", Role.DEVELOPER));
        assertThrows(ValidationException.class,
                () -> userService.update(1, 2, "Ali Raza", "ali@bugtrack.dev", null));
        assertThrows(NotFoundException.class,
                () -> userService.update(1, 99, "Ali Raza", "ali@bugtrack.dev", Role.DEVELOPER));
    }

    @Test
    void anAdminCanBeDemotedWhileAnotherActiveAdminRemains() {
        assertEquals(Role.DEVELOPER, userService.update(1, 6, "Zainab Malik", "z@bugtrack.dev", Role.DEVELOPER).getRole());
    }

    @Test
    void theLastActiveAdminCannotBeDemoted() {
        when(users.findActiveByRole(Role.ADMIN)).thenReturn(List.of(admin));

        ValidationException e = assertThrows(ValidationException.class,
                () -> userService.update(1, 1, "Ayesha Khan", "admin@bugtrack.dev", Role.DEVELOPER));

        assertEquals("At least one active Admin / PM must remain.", e.getMessage());
    }

    // ----- activate and deactivate -----

    @Test
    void deactivatingEndsTheirSessionAndActivatingDoesNot() {
        userService.setActive(1, 2, false);
        assertFalse(developer.isActive());
        assertEquals(List.of(2L), auth.loggedOut());

        userService.setActive(1, 2, true);
        assertTrue(developer.isActive());
        assertEquals(List.of(2L), auth.loggedOut(), "activating logs nobody out");
    }

    @Test
    void anAdminCannotDeactivateThemselves() {
        ValidationException e = assertThrows(ValidationException.class, () -> userService.setActive(1, 1, false));

        assertEquals("You cannot deactivate your own account.", e.getMessage());
        assertTrue(admin.isActive());
    }

    @Test
    void theLastActiveAdminCannotBeDeactivated() {
        when(users.findActiveByRole(Role.ADMIN)).thenReturn(List.of(secondAdmin));

        assertThrows(ValidationException.class, () -> userService.setActive(1, 6, false));
        assertTrue(secondAdmin.isActive());
    }

    @Test
    void anotherAdminCanBeDeactivatedWhenOneRemains() {
        userService.setActive(1, 6, false);

        assertFalse(secondAdmin.isActive());
    }

    // ----- passwords -----

    @Test
    void resetPasswordStoresTheNewHashAndEndsTheUsersSessions() {
        userService.resetPassword(1, 2, "a-new-password");

        assertTrue(HASHER.matches("a-new-password", developer.getPasswordHash()));
        assertEquals(List.of(2L), auth.loggedOut());
    }

    @Test
    void anAdminResettingTheirOwnPasswordKeepsTheirSession() {
        userService.resetPassword(1, 1, "a-new-password");

        assertTrue(auth.loggedOut().isEmpty());
        assertTrue(auth.isLoggedIn(1));
    }

    @Test
    void resetPasswordRefusesAWeakPasswordAndAMissingUser() {
        assertThrows(ValidationException.class, () -> userService.resetPassword(1, 2, "short"));
        assertThrows(NotFoundException.class, () -> userService.resetPassword(1, 99, "a-new-password"));
        verify(users, never()).save(any());
    }

    @Test
    void onlyAnAdminMayChangeUsers() {
        assertThrows(PermissionDeniedException.class, () -> userService.setActive(2, 4, false));
        assertThrows(PermissionDeniedException.class, () -> userService.resetPassword(4, 2, "a-new-password"));
        assertThrows(PermissionDeniedException.class,
                () -> userService.update(2, 4, "Hina", "h@bugtrack.dev", Role.ADMIN));
    }

    @Test
    void theConstructorsRequireTheirCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new UserServiceImpl(null, users, HASHER));
        assertThrows(IllegalArgumentException.class, () -> new UserServiceImpl(auth, null, HASHER));
        assertThrows(IllegalArgumentException.class, () -> new UserServiceImpl(auth, users, null));
        assertThrows(IllegalArgumentException.class, () -> new NotificationServiceImpl(null, notifications));
        assertThrows(IllegalArgumentException.class, () -> new NotificationServiceImpl(auth, null));
    }

    // ----- notifications -----

    private Notification notificationFor(User recipient, long id) {
        Notification notification = new Notification(recipient, bug(7, project(10, "Desktop", admin), tester,
                BugStatus.NEW), "hello");
        return withId(notification, id);
    }

    @Test
    void aUserListsAndCountsTheirOwnNotifications() {
        when(notifications.findByUser(2)).thenReturn(List.of(notificationFor(developer, 5)));
        when(notifications.countUnread(2)).thenReturn(3L);

        assertEquals(1, notificationService.list(2).size());
        assertEquals(3, notificationService.countUnread(2));
        assertThrows(AuthenticationException.class, () -> notificationService.list(99));
        assertThrows(AuthenticationException.class, () -> notificationService.countUnread(99));
    }

    @Test
    void aUserMarksTheirOwnNotificationAsRead() {
        when(notifications.findById(5)).thenReturn(Optional.of(notificationFor(developer, 5)));

        notificationService.markRead(2, 5);

        verify(notifications).markRead(5);
    }

    @Test
    void aUserCannotMarkSomeoneElsesNotificationAsRead() {
        when(notifications.findById(5)).thenReturn(Optional.of(notificationFor(developer, 5)));

        PermissionDeniedException e = assertThrows(PermissionDeniedException.class,
                () -> notificationService.markRead(4, 5));

        assertEquals("You can only mark your own notifications as read.", e.getMessage());
        verify(notifications, never()).markRead(5);
    }

    @Test
    void markingAMissingNotificationAsReadIsRefused() {
        when(notifications.findById(9)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> notificationService.markRead(2, 9));
    }

    @Test
    void markAllReadReturnsHowManyChanged() {
        when(notifications.markAllRead(2)).thenReturn(4);

        assertEquals(4, notificationService.markAllRead(2));
        assertThrows(AuthenticationException.class, () -> notificationService.markAllRead(99));
    }
}
