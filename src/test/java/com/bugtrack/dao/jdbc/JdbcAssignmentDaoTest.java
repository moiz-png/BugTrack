package com.bugtrack.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.AssignmentRequest;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.exception.ConcurrentUpdateException;
import com.bugtrack.exception.DataAccessException;
import com.bugtrack.testsupport.DatabaseTestBase;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcAssignmentDaoTest extends DatabaseTestBase {

    private static final LocalDate DUE = LocalDate.of(2026, 12, 20);

    private JdbcAssignmentDao dao;

    @BeforeEach
    void createDao() {
        dao = new JdbcAssignmentDao(connections);
    }

    private static AssignmentRequest assign(long bug, long developer, BugStatus status) {
        return new AssignmentRequest(bug, developer, 1, Priority.HIGH, DUE, status);
    }

    private long logRows(long bugId) throws SQLException {
        return scalar("SELECT COUNT(*) FROM activity_log WHERE bug_id = " + bugId);
    }

    private void exec(String sql) throws SQLException {
        try (Connection c = connections.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    /** Asserts that bug 1 is exactly as the seed data left it. */
    private void assertBug1Untouched() throws SQLException {
        assertEquals(0, scalar("SELECT COUNT(*) FROM bugs WHERE bug_id = 1 AND assignee_id IS NOT NULL"));
        assertEquals("NEW", text("SELECT status FROM bugs WHERE bug_id = 1"));
        assertEquals("HIGH", text("SELECT priority FROM bugs WHERE bug_id = 1"));
        assertNull(text("SELECT due_date FROM bugs WHERE bug_id = 1"));
        assertEquals(0, logRows(1));
    }

    // ----- one assignment -----

    @Test
    void assignWritesTheBugTheHistoryAndTheNotificationTogether() throws SQLException {
        dao.assign(new AssignmentRequest(1, 3, 1, Priority.CRITICAL, DUE, BugStatus.ASSIGNED));

        assertEquals(3, scalar("SELECT assignee_id FROM bugs WHERE bug_id = 1"));
        assertEquals("ASSIGNED", text("SELECT status FROM bugs WHERE bug_id = 1"));
        assertEquals("CRITICAL", text("SELECT priority FROM bugs WHERE bug_id = 1"));
        assertEquals("2026-12-20", text("SELECT due_date FROM bugs WHERE bug_id = 1"));

        assertEquals(2, logRows(1));
        assertEquals("ASSIGNED", text("SELECT action FROM activity_log WHERE bug_id = 1 ORDER BY log_id LIMIT 1"));
        assertNull(text("SELECT old_value FROM activity_log WHERE bug_id = 1 ORDER BY log_id LIMIT 1"));
        assertEquals("Bilal Ahmed", text("SELECT new_value FROM activity_log WHERE bug_id = 1 ORDER BY log_id LIMIT 1"));
        assertEquals("1", text("SELECT user_id FROM activity_log WHERE bug_id = 1 ORDER BY log_id LIMIT 1"));
        assertEquals("STATUS_CHANGED",
                text("SELECT action FROM activity_log WHERE bug_id = 1 ORDER BY log_id DESC LIMIT 1"));
        assertEquals("NEW", text("SELECT old_value FROM activity_log WHERE bug_id = 1 ORDER BY log_id DESC LIMIT 1"));
        assertEquals("ASSIGNED",
                text("SELECT new_value FROM activity_log WHERE bug_id = 1 ORDER BY log_id DESC LIMIT 1"));

        assertEquals(1, scalar("SELECT COUNT(*) FROM notifications WHERE user_id = 3 AND bug_id = 1"
                + " AND is_read = FALSE"));
        assertEquals("You have been assigned bug #1: Login button stays disabled after a failed attempt",
                text("SELECT message FROM notifications WHERE user_id = 3 AND bug_id = 1"));
    }

    @Test
    void reassigningRecordsTheOldAndNewDeveloperAndKeepsTheStatus() throws SQLException {
        long logsBefore = logRows(2);

        dao.assign(assign(2, 3, BugStatus.ASSIGNED));

        assertEquals(3, scalar("SELECT assignee_id FROM bugs WHERE bug_id = 2"));
        assertEquals(logsBefore + 1, logRows(2), "no status change, so only one new history entry");
        assertEquals("REASSIGNED", text("SELECT action FROM activity_log WHERE bug_id = 2 ORDER BY log_id DESC LIMIT 1"));
        assertEquals("Ali Raza", text("SELECT old_value FROM activity_log WHERE bug_id = 2 ORDER BY log_id DESC LIMIT 1"));
        assertEquals("Bilal Ahmed", text("SELECT new_value FROM activity_log WHERE bug_id = 2 ORDER BY log_id DESC LIMIT 1"));
    }

    @Test
    void reassigningAReopenedBugCanKeepItReopened() throws SQLException {
        dao.assign(assign(6, 3, BugStatus.REOPENED));

        assertEquals("REOPENED", text("SELECT status FROM bugs WHERE bug_id = 6"));
        assertEquals(3, scalar("SELECT assignee_id FROM bugs WHERE bug_id = 6"));
    }

    // ----- all or nothing (FR-16, NFR-10) -----

    @Test
    void ifTheNotificationFailsTheBugAndTheHistoryAreRolledBack() throws SQLException {
        exec("DROP TABLE notifications");

        assertThrows(DataAccessException.class, () -> dao.assign(assign(1, 3, BugStatus.ASSIGNED)));

        assertBug1Untouched();
    }

    @Test
    void ifTheHistoryFailsTheBugChangeIsRolledBack() throws SQLException {
        long unknownActor = 9999;

        assertThrows(DataAccessException.class,
                () -> dao.assign(new AssignmentRequest(1, 3, unknownActor, Priority.HIGH, DUE, BugStatus.ASSIGNED)));

        assertBug1Untouched();
        assertEquals(0, scalar("SELECT COUNT(*) FROM notifications WHERE bug_id = 1 AND user_id = 3"));
    }

    @Test
    void aFailedAssignmentDoesNotLeakConnectionsAndLeavesAutoCommitOn() throws SQLException {
        for (int i = 0; i < 10; i++) {
            assertThrows(DataAccessException.class, () -> dao.assign(assign(9999, 3, BugStatus.ASSIGNED)));
        }

        dao.assign(assign(1, 3, BugStatus.ASSIGNED));   // the pool has only 4 connections
        try (Connection c = connections.getConnection()) {
            assertTrue(c.getAutoCommit());
        }
    }

    // ----- refusals -----

    @Test
    void refusesToAssignToSomeoneWhoIsNotADeveloper() throws SQLException {
        DataAccessException e = assertThrows(DataAccessException.class,
                () -> dao.assign(assign(1, 4, BugStatus.ASSIGNED)));

        assertTrue(e.getMessage().contains("Hina Tariq"), e.getMessage());
        assertBug1Untouched();
    }

    @Test
    void refusesToAssignToAnInactiveDeveloper() throws SQLException {
        exec("UPDATE users SET is_active = FALSE WHERE user_id = 3");

        assertThrows(DataAccessException.class, () -> dao.assign(assign(1, 3, BugStatus.ASSIGNED)));

        assertBug1Untouched();
    }

    @Test
    void refusesAMissingDeveloperOrBug() throws SQLException {
        assertThrows(DataAccessException.class, () -> dao.assign(assign(1, 9999, BugStatus.ASSIGNED)));
        assertThrows(DataAccessException.class, () -> dao.assign(assign(9999, 3, BugStatus.ASSIGNED)));

        assertBug1Untouched();
    }

    @Test
    void aRequestNeedsAPriorityAndAStatus() {
        assertThrows(IllegalArgumentException.class,
                () -> new AssignmentRequest(1, 3, 1, null, DUE, BugStatus.ASSIGNED));
        assertThrows(IllegalArgumentException.class,
                () -> new AssignmentRequest(1, 3, 1, Priority.LOW, DUE, null));
    }

    @Test
    void aDueDateIsOptional() throws SQLException {
        dao.assign(new AssignmentRequest(1, 3, 1, Priority.LOW, null, BugStatus.ASSIGNED));

        assertNull(text("SELECT due_date FROM bugs WHERE bug_id = 1"));
        assertEquals("LOW", text("SELECT priority FROM bugs WHERE bug_id = 1"));
    }

    // ----- several bugs at once (FR-21) -----

    @Test
    void assignAllAssignsEveryBug() throws SQLException {
        dao.assignAll(List.of(assign(1, 3, BugStatus.ASSIGNED), assign(11, 2, BugStatus.ASSIGNED)));

        assertEquals(3, scalar("SELECT assignee_id FROM bugs WHERE bug_id = 1"));
        assertEquals(2, scalar("SELECT assignee_id FROM bugs WHERE bug_id = 11"));
        assertEquals(1, scalar("SELECT COUNT(*) FROM notifications WHERE bug_id = 1 AND user_id = 3"));
        assertEquals(1, scalar("SELECT COUNT(*) FROM notifications WHERE bug_id = 11 AND user_id = 2"));
        assertEquals(2, logRows(11));
    }

    @Test
    void assignAllIsAllOrNothing() throws SQLException {
        assertThrows(DataAccessException.class,
                () -> dao.assignAll(List.of(assign(1, 3, BugStatus.ASSIGNED), assign(9999, 3, BugStatus.ASSIGNED))));

        assertBug1Untouched();
        assertEquals(0, scalar("SELECT COUNT(*) FROM notifications WHERE bug_id = 1 AND user_id = 3"));
    }

    @Test
    void assignAllNeedsAtLeastOneRequest() {
        assertThrows(IllegalArgumentException.class, () -> dao.assignAll(List.of()));
        assertThrows(IllegalArgumentException.class, () -> dao.assignAll(null));
    }

    // ----- bulk status change (FR-21) -----

    @Test
    void bulkUpdateStatusMovesEveryBugAndRecordsHistory() throws SQLException {
        int changed = dao.bulkUpdateStatus(List.of(4L, 10L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1);

        assertEquals(2, changed);
        assertEquals(2, scalar("SELECT COUNT(*) FROM bugs WHERE bug_id IN (4, 10) AND status = 'CLOSED'"));
        assertEquals(1, scalar("SELECT COUNT(*) FROM activity_log WHERE bug_id = 4 AND action = 'STATUS_CHANGED'"
                + " AND old_value = 'QA_VERIFICATION' AND new_value = 'CLOSED' AND user_id = 1"));
        assertEquals(1, scalar("SELECT COUNT(*) FROM activity_log WHERE bug_id = 10 AND action = 'STATUS_CHANGED'"));
    }

    @Test
    void bulkUpdateStatusIgnoresDuplicateIds() throws SQLException {
        int changed = dao.bulkUpdateStatus(List.of(4L, 4L, 10L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1);

        assertEquals(2, changed);
        assertEquals(1, scalar("SELECT COUNT(*) FROM activity_log WHERE bug_id = 4 AND action = 'STATUS_CHANGED'"
                + " AND new_value = 'CLOSED'"));
    }

    @Test
    void bulkUpdateStatusCancelsTheWholeBatchIfOneBugIsInTheWrongStatus() throws SQLException {
        // bug 1 is NEW, so it cannot be closed from QA_VERIFICATION
        ConcurrentUpdateException e = assertThrows(ConcurrentUpdateException.class,
                () -> dao.bulkUpdateStatus(List.of(4L, 1L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1));

        assertTrue(e.getMessage().contains("#1"), e.getMessage());
        assertEquals("QA_VERIFICATION", text("SELECT status FROM bugs WHERE bug_id = 4"), "bug 4 was rolled back");
        assertEquals("NEW", text("SELECT status FROM bugs WHERE bug_id = 1"));
        assertEquals(0, scalar("SELECT COUNT(*) FROM activity_log WHERE action = 'STATUS_CHANGED'"
                + " AND new_value = 'CLOSED'"));
    }

    @Test
    void bulkUpdateStatusCancelsTheBatchIfABugDoesNotExist() throws SQLException {
        assertThrows(ConcurrentUpdateException.class,
                () -> dao.bulkUpdateStatus(List.of(4L, 9999L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1));

        assertEquals("QA_VERIFICATION", text("SELECT status FROM bugs WHERE bug_id = 4"));
    }

    @Test
    void bulkUpdateStatusRollsBackIfTheHistoryFails() throws SQLException {
        long unknownActor = 9999;

        assertThrows(DataAccessException.class,
                () -> dao.bulkUpdateStatus(List.of(4L, 10L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, unknownActor));

        assertEquals(2, scalar("SELECT COUNT(*) FROM bugs WHERE bug_id IN (4, 10) AND status = 'QA_VERIFICATION'"));
    }

    @Test
    void bulkUpdateStatusNeedsAtLeastOneBug() {
        assertThrows(IllegalArgumentException.class,
                () -> dao.bulkUpdateStatus(List.of(), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1));
    }

    @Test
    void whenTwoUsersCloseTheSameBugOnlyOneWins() throws Exception {
        ExecutorService users = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(users.submit(() -> {
                    go.await();
                    try {
                        dao.bulkUpdateStatus(List.of(4L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1);
                        return true;
                    } catch (ConcurrentUpdateException e) {
                        return false;
                    }
                }));
            }
            go.countDown();

            int winners = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    winners++;
                }
            }
            assertEquals(1, winners);
            assertEquals("CLOSED", text("SELECT status FROM bugs WHERE bug_id = 4"));
            assertEquals(1, scalar("SELECT COUNT(*) FROM activity_log WHERE bug_id = 4"
                    + " AND action = 'STATUS_CHANGED' AND new_value = 'CLOSED'"), "the history has one entry, not two");
        } finally {
            users.shutdownNow();
        }
    }
}
