package com.bugtrack.event;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Notification;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificationListenerTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User otherAdmin = user(6, "Zainab Malik", Role.ADMIN);
    private final User developer = user(2, "Ali Raza", Role.DEVELOPER);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);

    private NotificationRepository notifications;
    private UserRepository users;
    private NotificationListener listener;

    @BeforeEach
    void setUp() {
        notifications = mock(NotificationRepository.class);
        users = mock(UserRepository.class);
        when(users.findActiveByRole(Role.ADMIN)).thenReturn(List.of(admin, otherAdmin));
        listener = new NotificationListener(notifications, users);
    }

    private Bug bugIn(BugStatus status) {
        return bug(7, project(10, "Desktop", admin), tester, developer, status);
    }

    private List<Notification> sent() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, atLeast(0)).save(captor.capture());
        return captor.getAllValues();
    }

    private static List<String> recipients(List<Notification> list) {
        return list.stream().map(n -> n.getRecipient().getName()).toList();
    }

    @Test
    void aNewBugNotifiesEveryAdminExceptTheReporter() {
        Bug bug = bugIn(BugStatus.NEW);

        listener.onEvent(BugEvent.of(BugEventType.REPORTED, bug, admin));

        List<Notification> list = sent();
        assertEquals(List.of("Zainab Malik"), recipients(list), "Ayesha reported it herself");
        assertEquals("New bug #7 needs triage: " + bug.getTitle(), list.get(0).getMessage());
    }

    @Test
    void aNewBugFromATesterNotifiesAllAdmins() {
        listener.onEvent(BugEvent.of(BugEventType.REPORTED, bugIn(BugStatus.NEW), tester));

        assertEquals(List.of("Ayesha Khan", "Zainab Malik"), recipients(sent()));
    }

    @Test
    void anAssignmentNotSavedElsewhereNotifiesTheDeveloper() {
        Bug bug = bugIn(BugStatus.ASSIGNED);

        listener.onEvent(BugEvent.of(BugEventType.ASSIGNED, bug, admin).withTarget(developer));

        List<Notification> list = sent();
        assertEquals(List.of("Ali Raza"), recipients(list));
        assertEquals("You have been assigned bug #7: " + bug.getTitle(), list.get(0).getMessage());
    }

    @Test
    void anAssignmentAlreadyNotifiedByTheDaoIsNotNotifiedTwice() {
        listener.onEvent(BugEvent.of(BugEventType.ASSIGNED, bugIn(BugStatus.ASSIGNED), admin)
                .withTarget(developer).withRecorded(true, true));

        verify(notifications, never()).save(any());
    }

    @Test
    void aSubmittedFixNotifiesTheReporter() {
        listener.onEvent(BugEvent.of(BugEventType.RESOLVED, bugIn(BugStatus.QA_VERIFICATION), developer));

        List<Notification> list = sent();
        assertEquals(List.of("Hina Tariq"), recipients(list));
        assertEquals("Bug #7 has a fix waiting for your verification.", list.get(0).getMessage());
    }

    @Test
    void closingNotifiesTheReporterAndTheDeveloperButNotWhoClosedIt() {
        listener.onEvent(BugEvent.of(BugEventType.VERIFIED, bugIn(BugStatus.CLOSED), tester));

        List<Notification> list = sent();
        assertEquals(List.of("Ali Raza"), recipients(list), "Hina closed it herself");
        assertEquals("Bug #7 was verified and closed by Hina Tariq.", list.get(0).getMessage());
    }

    @Test
    void closingByAnAdminNotifiesBothReporterAndDeveloper() {
        listener.onEvent(BugEvent.of(BugEventType.VERIFIED, bugIn(BugStatus.CLOSED), admin));

        assertEquals(List.of("Hina Tariq", "Ali Raza"), recipients(sent()));
    }

    @Test
    void reopeningNotifiesTheDeveloperWithTheReason() {
        listener.onEvent(BugEvent.of(BugEventType.REOPENED, bugIn(BugStatus.REOPENED), tester)
                .withDetail("still fails"));

        List<Notification> list = sent();
        assertEquals(List.of("Ali Raza"), recipients(list));
        assertEquals("Bug #7 was reopened: still fails", list.get(0).getMessage());
    }

    @Test
    void reopeningAnUnassignedBugNotifiesNobody() {
        Bug unassigned = bug(7, project(10, "Desktop", admin), tester, BugStatus.REOPENED);

        listener.onEvent(BugEvent.of(BugEventType.REOPENED, unassigned, tester).withDetail("x"));

        verify(notifications, never()).save(any());
    }

    @Test
    void rejectingNotifiesTheReporterWithTheReason() {
        listener.onEvent(BugEvent.of(BugEventType.REJECTED, bugIn(BugStatus.REJECTED), admin)
                .withDetail("duplicate of #3"));

        List<Notification> list = sent();
        assertEquals(List.of("Hina Tariq"), recipients(list));
        assertEquals("Bug #7 was rejected: duplicate of #3", list.get(0).getMessage());
    }

    @Test
    void aCommentNotifiesTheReporterAndTheDeveloperButNotTheAuthor() {
        listener.onEvent(BugEvent.of(BugEventType.COMMENTED, bugIn(BugStatus.IN_PROGRESS), developer));

        List<Notification> list = sent();
        assertEquals(List.of("Hina Tariq"), recipients(list));
        assertEquals("Ali Raza commented on bug #7.", list.get(0).getMessage());
    }

    @Test
    void aMentionNotifiesOnlyTheMentionedUser() {
        listener.onEvent(BugEvent.of(BugEventType.MENTIONED, bugIn(BugStatus.IN_PROGRESS), developer)
                .withTarget(admin));

        List<Notification> list = sent();
        assertEquals(List.of("Ayesha Khan"), recipients(list));
        assertEquals("Ali Raza mentioned you on bug #7.", list.get(0).getMessage());
    }

    @Test
    void nobodyIsNotifiedAboutTheirOwnAction() {
        listener.onEvent(BugEvent.of(BugEventType.MENTIONED, bugIn(BugStatus.IN_PROGRESS), developer)
                .withTarget(developer));

        verify(notifications, never()).save(any());
    }

    @Test
    void deactivatedUsersAreSkipped() {
        tester.setActive(false);

        listener.onEvent(BugEvent.of(BugEventType.RESOLVED, bugIn(BugStatus.QA_VERIFICATION), developer));

        verify(notifications, never()).save(any());
    }

    @Test
    void quietEventsSendNothing() {
        for (BugEventType type : new BugEventType[] {BugEventType.EDITED, BugEventType.EDIT_UNDONE,
                BugEventType.ATTACHED, BugEventType.WORK_STARTED}) {
            listener.onEvent(BugEvent.of(type, bugIn(BugStatus.IN_PROGRESS), developer));
        }

        verify(notifications, never()).save(any());
    }

    @Test
    void theRepositoriesAreRequired() {
        assertThrows(IllegalArgumentException.class, () -> new NotificationListener(null, users));
        assertThrows(IllegalArgumentException.class, () -> new NotificationListener(notifications, null));
    }
}
