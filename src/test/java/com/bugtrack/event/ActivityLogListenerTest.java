package com.bugtrack.event;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ActivityLogListenerTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User developer = user(2, "Ali Raza", Role.DEVELOPER);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);

    private ActivityLogRepository history;
    private ActivityLogListener listener;

    @BeforeEach
    void setUp() {
        history = mock(ActivityLogRepository.class);
        listener = new ActivityLogListener(history);
    }

    private Bug bugIn(BugStatus status) {
        return bug(7, project(10, "Desktop", admin), tester, developer, status);
    }

    private List<ActivityLog> saved() {
        ArgumentCaptor<ActivityLog> captor = ArgumentCaptor.forClass(ActivityLog.class);
        verify(history, org.mockito.Mockito.atLeast(0)).save(captor.capture());
        return captor.getAllValues();
    }

    private static void assertEntry(ActivityLog entry, String action, String oldValue, String newValue, User actor) {
        assertEquals(action, entry.getAction());
        assertEquals(oldValue, entry.getOldValue());
        assertEquals(newValue, entry.getNewValue());
        assertSame(actor, entry.getActor());
    }

    @Test
    void aReportedBugIsLoggedWithItsFirstStatus() {
        listener.onEvent(BugEvent.of(BugEventType.REPORTED, bugIn(BugStatus.NEW), tester));

        List<ActivityLog> entries = saved();
        assertEquals(1, entries.size());
        assertEntry(entries.get(0), "REPORTED", null, "NEW", tester);
    }

    @Test
    void anEditIsLoggedWithTheChangedFields() {
        listener.onEvent(BugEvent.of(BugEventType.EDITED, bugIn(BugStatus.NEW), tester).withDetail("title, severity"));

        assertEntry(saved().get(0), "EDITED", null, "title, severity", tester);
    }

    @Test
    void anUndoneEditIsLogged() {
        listener.onEvent(BugEvent.of(BugEventType.EDIT_UNDONE, bugIn(BugStatus.NEW), tester).withDetail("title"));

        assertEntry(saved().get(0), "EDIT_UNDONE", null, "title", tester);
    }

    @Test
    void anAttachmentIsLoggedWithItsFileName() {
        listener.onEvent(BugEvent.of(BugEventType.ATTACHED, bugIn(BugStatus.NEW), tester).withDetail("shot.png"));

        assertEntry(saved().get(0), "ATTACHMENT_ADDED", null, "shot.png", tester);
    }

    @Test
    void startingWorkLogsTheStatusChange() {
        listener.onEvent(BugEvent.of(BugEventType.WORK_STARTED, bugIn(BugStatus.IN_PROGRESS), developer)
                .withPreviousStatus(BugStatus.ASSIGNED));

        List<ActivityLog> entries = saved();
        assertEquals(1, entries.size());
        assertEntry(entries.get(0), "STATUS_CHANGED", "ASSIGNED", "IN_PROGRESS", developer);
    }

    @Test
    void resolvingLogsBothStepsBecauseTheBugMovesOnToQaAtOnce() {
        listener.onEvent(BugEvent.of(BugEventType.RESOLVED, bugIn(BugStatus.QA_VERIFICATION), developer)
                .withPreviousStatus(BugStatus.IN_PROGRESS));

        List<ActivityLog> entries = saved();
        assertEquals(2, entries.size());
        assertEntry(entries.get(0), "STATUS_CHANGED", "IN_PROGRESS", "RESOLVED", developer);
        assertEntry(entries.get(1), "STATUS_CHANGED", "RESOLVED", "QA_VERIFICATION", developer);
    }

    @Test
    void closingLogsTheStatusChange() {
        listener.onEvent(BugEvent.of(BugEventType.VERIFIED, bugIn(BugStatus.CLOSED), tester)
                .withPreviousStatus(BugStatus.QA_VERIFICATION));

        assertEntry(saved().get(0), "STATUS_CHANGED", "QA_VERIFICATION", "CLOSED", tester);
    }

    @Test
    void reopeningLogsTheStatusChangeAndTheReason() {
        listener.onEvent(BugEvent.of(BugEventType.REOPENED, bugIn(BugStatus.REOPENED), tester)
                .withPreviousStatus(BugStatus.QA_VERIFICATION).withDetail("still fails"));

        List<ActivityLog> entries = saved();
        assertEquals(2, entries.size());
        assertEntry(entries.get(0), "STATUS_CHANGED", "QA_VERIFICATION", "REOPENED", tester);
        assertEntry(entries.get(1), "REOPEN_REASON", null, "still fails", tester);
    }

    @Test
    void rejectingLogsTheStatusChangeAndTheReason() {
        listener.onEvent(BugEvent.of(BugEventType.REJECTED, bugIn(BugStatus.REJECTED), admin)
                .withPreviousStatus(BugStatus.NEW).withDetail("duplicate of #3"));

        List<ActivityLog> entries = saved();
        assertEquals(2, entries.size());
        assertEntry(entries.get(0), "STATUS_CHANGED", "NEW", "REJECTED", admin);
        assertEntry(entries.get(1), "REJECT_REASON", null, "duplicate of #3", admin);
    }

    @Test
    void anAssignmentNotSavedElsewhereIsLoggedWithTheDeveloper() {
        listener.onEvent(BugEvent.of(BugEventType.ASSIGNED, bugIn(BugStatus.ASSIGNED), admin).withTarget(developer));

        assertEntry(saved().get(0), "ASSIGNED", null, "Ali Raza", admin);
    }

    @Test
    void aStatusEventWithoutAPreviousStatusStillLogs() {
        listener.onEvent(BugEvent.of(BugEventType.WORK_STARTED, bugIn(BugStatus.IN_PROGRESS), developer));

        assertNull(saved().get(0).getOldValue());
    }

    @Test
    void eventsAlreadyRecordedWithTheChangeAreNotLoggedTwice() {
        // the assignment DAO writes the history in the same transaction as the assignment (FR-16)
        listener.onEvent(BugEvent.of(BugEventType.ASSIGNED, bugIn(BugStatus.ASSIGNED), admin)
                .withTarget(developer).withRecorded(true, true));
        listener.onEvent(BugEvent.of(BugEventType.VERIFIED, bugIn(BugStatus.CLOSED), admin)
                .withPreviousStatus(BugStatus.QA_VERIFICATION).withRecorded(true, false));

        verify(history, never()).save(any());
    }

    @Test
    void commentsAndMentionsAreNotPartOfTheChangeHistory() {
        listener.onEvent(BugEvent.of(BugEventType.COMMENTED, bugIn(BugStatus.NEW), tester));
        listener.onEvent(BugEvent.of(BugEventType.MENTIONED, bugIn(BugStatus.NEW), tester).withTarget(admin));

        verify(history, never()).save(any());
    }

    @Test
    void theHistoryRepositoryIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> new ActivityLogListener(null));
    }
}
