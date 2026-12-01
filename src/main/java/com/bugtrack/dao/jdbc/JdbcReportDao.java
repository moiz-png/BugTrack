package com.bugtrack.dao.jdbc;

import com.bugtrack.dao.ReportDao;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.infra.ConnectionManager;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * {@link ReportDao} on plain JDBC. All counting happens in SQL with {@link PreparedStatement}s; the only text
 * joined into a query is a fixed WHERE fragment chosen by the code, never a caller-supplied value (NFR-02).
 */
public class JdbcReportDao extends JdbcSupport implements ReportDao {

    private static final List<BugStatus> FINISHED = List.of(BugStatus.CLOSED, BugStatus.REJECTED);

    /**
     * Creates the DAO.
     *
     * @param connections the pool to borrow connections from
     */
    public JdbcReportDao(ConnectionManager connections) {
        super(connections);
    }

    @Override
    public List<StatusCount> bugsByStatus(ReportFilter filter) {
        Where where = Where.of(filter);
        Map<BugStatus, Long> counts = new EnumMap<>(BugStatus.class);
        query(connection -> {
            String sql = "SELECT b.status, COUNT(*) FROM bugs b" + where.sql + " GROUP BY b.status";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                where.bind(ps, 1);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        counts.put(BugStatus.valueOf(rs.getString(1)), rs.getLong(2));
                    }
                }
            }
            return null;
        });
        List<StatusCount> rows = new ArrayList<>();
        for (BugStatus status : BugStatus.values()) {
            rows.add(new StatusCount(status, counts.getOrDefault(status, 0L)));
        }
        return rows;
    }

    @Override
    public List<PriorityCount> openBugsByPriority(ReportFilter filter) {
        Where where = Where.of(filter);
        Map<Priority, Long> counts = new EnumMap<>(Priority.class);
        query(connection -> {
            String sql = "SELECT b.priority, COUNT(*) FROM bugs b" + where.sql
                    + (where.sql.isEmpty() ? " WHERE" : " AND") + " b.status NOT IN (?, ?) GROUP BY b.priority";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                int next = where.bind(ps, 1);
                bindFinished(ps, next);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        counts.put(Priority.valueOf(rs.getString(1)), rs.getLong(2));
                    }
                }
            }
            return null;
        });
        List<PriorityCount> rows = new ArrayList<>();
        for (Priority priority : Priority.values()) {
            rows.add(new PriorityCount(priority, counts.getOrDefault(priority, 0L)));
        }
        return rows;
    }

    @Override
    public List<DeveloperWorkload> developerWorkload(ReportFilter filter) {
        Where where = Where.of(filter);
        // an unassigned bug has no developer, so only bugs with an assignee count here
        String sql = "SELECT u.user_id, u.name,"
                + " SUM(CASE WHEN b.status NOT IN (?, ?) THEN 1 ELSE 0 END) AS open_bugs,"
                + " SUM(CASE WHEN b.status = ? THEN 1 ELSE 0 END) AS closed_bugs,"
                + " SUM(CASE WHEN b.status NOT IN (?, ?) AND b.due_date < ? THEN 1 ELSE 0 END) AS overdue"
                + " FROM users u JOIN bugs b ON b.assignee_id = u.user_id" + where.sql
                + " GROUP BY u.user_id, u.name"
                + " ORDER BY open_bugs DESC, u.name, u.user_id";
        return query(connection -> {
            List<DeveloperWorkload> rows = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                int i = bindFinished(ps, 1);
                ps.setString(i++, BugStatus.CLOSED.name());
                i = bindFinished(ps, i);
                ps.setObject(i++, LocalDate.now());
                where.bind(ps, i);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new DeveloperWorkload(rs.getLong("user_id"), rs.getString("name"),
                                rs.getLong("open_bugs"), rs.getLong("closed_bugs"), rs.getLong("overdue")));
                    }
                }
            }
            return rows;
        });
    }

    @Override
    public List<ModuleDefects> defectsPerModule(ReportFilter filter) {
        Where where = Where.of(filter);
        String sql = "SELECT p.name AS project_name, m.name AS module_name, COUNT(*) AS total,"
                + " SUM(CASE WHEN b.status NOT IN (?, ?) THEN 1 ELSE 0 END) AS open_bugs"
                + " FROM bugs b JOIN projects p ON p.project_id = b.project_id"
                + " LEFT JOIN modules m ON m.module_id = b.module_id" + where.sql
                + " GROUP BY p.project_id, p.name, m.module_id, m.name"
                + " ORDER BY total DESC, p.name, m.name";
        return query(connection -> {
            List<ModuleDefects> rows = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                int i = bindFinished(ps, 1);
                where.bind(ps, i);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new ModuleDefects(rs.getString("project_name"), rs.getString("module_name"),
                                rs.getLong("total"), rs.getLong("open_bugs")));
                    }
                }
            }
            return rows;
        });
    }

    @Override
    public QualitySummary qualitySummary(ReportFilter filter) {
        Where where = Where.of(filter);
        String counts = "SELECT COUNT(*),"
                + " SUM(CASE WHEN b.status = ? THEN 1 ELSE 0 END),"
                + " SUM(CASE WHEN b.reopen_count > 0 THEN 1 ELSE 0 END)"
                + " FROM bugs b" + where.sql;
        // time from reporting to the last fix, for closed bugs; the average is taken by the database
        String resolution = "SELECT AVG(TIMESTAMPDIFF(MINUTE, b.created_at, r.last_resolved)) / 60.0"
                + " FROM bugs b JOIN (SELECT bug_id, MAX(resolved_at) AS last_resolved FROM resolutions"
                + " GROUP BY bug_id) r ON r.bug_id = b.bug_id" + where.sql
                + (where.sql.isEmpty() ? " WHERE" : " AND") + " b.status = ?";
        return query(connection -> {
            long total;
            long closed;
            long reopened;
            try (PreparedStatement ps = connection.prepareStatement(counts)) {
                ps.setString(1, BugStatus.CLOSED.name());
                where.bind(ps, 2);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getLong(1);
                    closed = rs.getLong(2);     // SUM over no rows is NULL, which getLong reads as 0
                    reopened = rs.getLong(3);
                }
            }
            Double averageHours = null;
            try (PreparedStatement ps = connection.prepareStatement(resolution)) {
                int next = where.bind(ps, 1);
                ps.setString(next, BugStatus.CLOSED.name());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    double value = rs.getDouble(1);
                    averageHours = rs.wasNull() ? null : value;
                }
            }
            return new QualitySummary(total, closed, reopened, averageHours);
        });
    }

    /** Binds the two "finished" statuses (closed, rejected) at the given position and returns the next one. */
    private static int bindFinished(PreparedStatement ps, int index) throws SQLException {
        for (BugStatus status : FINISHED) {
            ps.setString(index++, status.name());
        }
        return index;
    }

    /** A WHERE clause built from fixed fragments, with the values kept separate to be bound. */
    private static final class Where {
        private final String sql;
        private final List<Long> values;

        private Where(String sql, List<Long> values) {
            this.sql = sql;
            this.values = values;
        }

        static Where of(ReportFilter filter) {
            List<String> conditions = new ArrayList<>();
            List<Long> values = new ArrayList<>();
            if (filter.projectId() != null) {
                conditions.add("b.project_id = ?");
                values.add(filter.projectId());
            }
            if (filter.assigneeId() != null) {
                conditions.add("b.assignee_id = ?");
                values.add(filter.assigneeId());
            }
            if (filter.reporterId() != null) {
                conditions.add("b.reporter_id = ?");
                values.add(filter.reporterId());
            }
            String sql = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
            return new Where(sql, values);
        }

        /** Binds the filter values starting at {@code index}; returns the next free parameter index. */
        int bind(PreparedStatement ps, int index) throws SQLException {
            for (Long value : values) {
                ps.setLong(index++, value);
            }
            return index;
        }
    }
}
