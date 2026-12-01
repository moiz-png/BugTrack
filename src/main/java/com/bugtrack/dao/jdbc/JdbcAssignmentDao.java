package com.bugtrack.dao.jdbc;

import com.bugtrack.dao.AssignmentDao;
import com.bugtrack.dao.AssignmentRequest;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Role;
import com.bugtrack.exception.ConcurrentUpdateException;
import com.bugtrack.exception.DataAccessException;
import com.bugtrack.infra.ConnectionManager;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@link AssignmentDao} on plain JDBC. Every statement is a {@link PreparedStatement}; values are always bound,
 * never concatenated into the SQL (NFR-02).
 *
 * <p>The bug row is locked with {@code SELECT ... FOR UPDATE} before it is changed, so two admins assigning the
 * same bug at the same moment are handled one after the other.</p>
 */
public class JdbcAssignmentDao extends JdbcSupport implements AssignmentDao {

    private static final String LOCK_BUG =
            "SELECT title, status, assignee_id FROM bugs WHERE bug_id = ? FOR UPDATE";
    private static final String FIND_USER = "SELECT name, role, is_active FROM users WHERE user_id = ?";
    private static final String UPDATE_ASSIGNMENT =
            "UPDATE bugs SET assignee_id = ?, priority = ?, due_date = ?, status = ? WHERE bug_id = ?";
    private static final String INSERT_LOG =
            "INSERT INTO activity_log (bug_id, user_id, action, old_value, new_value) VALUES (?, ?, ?, ?, ?)";
    private static final String INSERT_NOTIFICATION =
            "INSERT INTO notifications (user_id, bug_id, message) VALUES (?, ?, ?)";
    private static final String UPDATE_STATUS = "UPDATE bugs SET status = ? WHERE bug_id = ? AND status = ?";

    /**
     * Creates the DAO.
     *
     * @param connections the pool to borrow connections from
     */
    public JdbcAssignmentDao(ConnectionManager connections) {
        super(connections);
    }

    @Override
    public void assign(AssignmentRequest request) {
        inTransaction(connection -> {
            assignOne(connection, request);
            return null;
        });
    }

    @Override
    public void assignAll(List<AssignmentRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("requests must not be empty");
        }
        inTransaction(connection -> {
            for (AssignmentRequest request : requests) {
                assignOne(connection, request);
            }
            return null;
        });
    }

    @Override
    public int bulkUpdateStatus(List<Long> bugIds, BugStatus from, BugStatus to, long actorId) {
        if (bugIds == null || bugIds.isEmpty()) {
            throw new IllegalArgumentException("bugIds must not be empty");
        }
        Set<Long> unique = new LinkedHashSet<>(bugIds);
        return inTransaction(connection -> {
            try (PreparedStatement update = connection.prepareStatement(UPDATE_STATUS);
                 PreparedStatement log = connection.prepareStatement(INSERT_LOG)) {
                for (long bugId : unique) {
                    update.setString(1, to.name());
                    update.setLong(2, bugId);
                    update.setString(3, from.name());
                    if (update.executeUpdate() != 1) {
                        throw new ConcurrentUpdateException("Bug #" + bugId + " is no longer in status " + from
                                + " (or does not exist), so the whole batch was cancelled.");
                    }
                    bindLog(log, bugId, actorId, "STATUS_CHANGED", from.name(), to.name());
                    log.executeUpdate();
                }
            }
            return unique.size();
        });
    }

    /** Does the three writes of one assignment on a connection that is already inside a transaction. */
    private void assignOne(Connection connection, AssignmentRequest request) throws SQLException {
        BugRow bug = lockBug(connection, request.bugId());
        UserRow developer = findUser(connection, request.developerId());
        if (developer == null) {
            throw new DataAccessException("Developer #" + request.developerId() + " does not exist.");
        }
        if (developer.role != Role.DEVELOPER || !developer.active) {
            throw new DataAccessException(developer.name + " is not an active developer, so bug #"
                    + request.bugId() + " was not assigned.");
        }
        String previousAssignee = null;
        if (bug.assigneeId != null) {
            UserRow previous = findUser(connection, bug.assigneeId);
            previousAssignee = previous == null ? "#" + bug.assigneeId : previous.name;
        }

        // 1. the bug
        try (PreparedStatement update = connection.prepareStatement(UPDATE_ASSIGNMENT)) {
            update.setLong(1, request.developerId());
            update.setString(2, request.priority().name());
            update.setObject(3, request.dueDate());
            update.setString(4, request.newStatus().name());
            update.setLong(5, request.bugId());
            update.executeUpdate();
        }

        // 2. the history
        try (PreparedStatement log = connection.prepareStatement(INSERT_LOG)) {
            String action = bug.assigneeId == null ? "ASSIGNED" : "REASSIGNED";
            bindLog(log, request.bugId(), request.actorId(), action, previousAssignee, developer.name);
            log.executeUpdate();
            if (bug.status != request.newStatus()) {
                bindLog(log, request.bugId(), request.actorId(), "STATUS_CHANGED", bug.status.name(),
                        request.newStatus().name());
                log.executeUpdate();
            }
        }

        // 3. the developer's notification
        try (PreparedStatement notification = connection.prepareStatement(INSERT_NOTIFICATION)) {
            notification.setLong(1, request.developerId());
            notification.setLong(2, request.bugId());
            notification.setString(3, "You have been assigned bug #" + request.bugId() + ": " + bug.title);
            notification.executeUpdate();
        }
    }

    private static BugRow lockBug(Connection connection, long bugId) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(LOCK_BUG)) {
            select.setLong(1, bugId);
            try (ResultSet rs = select.executeQuery()) {
                if (!rs.next()) {
                    throw new DataAccessException("Bug #" + bugId + " does not exist.");
                }
                long assignee = rs.getLong("assignee_id");
                Long assigneeId = rs.wasNull() ? null : assignee;   // wasNull() refers to the column read just before
                return new BugRow(rs.getString("title"), BugStatus.valueOf(rs.getString("status")), assigneeId);
            }
        }
    }

    private static UserRow findUser(Connection connection, long userId) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(FIND_USER)) {
            select.setLong(1, userId);
            try (ResultSet rs = select.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new UserRow(rs.getString("name"), Role.valueOf(rs.getString("role")),
                        rs.getBoolean("is_active"));
            }
        }
    }

    private static void bindLog(PreparedStatement log, long bugId, long actorId, String action, String oldValue,
                                String newValue) throws SQLException {
        log.setLong(1, bugId);
        log.setLong(2, actorId);
        log.setString(3, action);
        log.setString(4, oldValue);
        log.setString(5, newValue);
    }

    private record BugRow(String title, BugStatus status, Long assigneeId) {
    }

    private record UserRow(String name, Role role, boolean active) {
    }
}
