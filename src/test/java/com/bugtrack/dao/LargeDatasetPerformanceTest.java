package com.bugtrack.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.ReportDao.ReportFilter;
import com.bugtrack.dao.hibernate.HibernateBugRepository;
import com.bugtrack.dao.jdbc.JdbcReportDao;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.testsupport.DatabaseTestBase;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * NFR-07: searches, filtered lists and dashboards stay under one second with 10,000 bugs. The database is H2 in
 * memory, so this catches queries that fetch or loop too much; the real MySQL indexes are in schema.sql.
 */
class LargeDatasetPerformanceTest extends DatabaseTestBase {

    private static final int EXTRA_BUGS = 10_000;
    private static final long LIMIT_MILLIS = 1_000;

    private HibernateBugRepository bugs;
    private JdbcReportDao reports;

    @BeforeEach
    void seedTenThousandBugs() throws SQLException {
        String sql = "INSERT INTO bugs (project_id, module_id, reporter_id, assignee_id, title, description, steps,"
                + " severity, priority, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        String[] severities = {"COSMETIC", "MINOR", "MAJOR", "CRITICAL", "BLOCKER"};
        String[] priorities = {"LOW", "MEDIUM", "HIGH", "CRITICAL"};
        BugStatus[] statuses = BugStatus.values();
        LocalDateTime start = LocalDateTime.now().minusDays(365);
        try (Connection c = connections.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (int i = 0; i < EXTRA_BUGS; i++) {
                    boolean desktop = i % 2 == 0;
                    ps.setLong(1, desktop ? 1 : 2);
                    ps.setLong(2, desktop ? 1 + i % 4 : 5 + i % 3);      // modules 1-4 belong to project 1, 5-7 to 2
                    ps.setLong(3, i % 2 == 0 ? 4 : 5);                    // reporters: the two QA testers
                    ps.setObject(4, i % 5 == 0 ? null : (Object) (2L + i % 2));   // developers 2 and 3
                    ps.setString(5, "Generated bug number " + i + (i % 50 == 0 ? " with a rare keyword" : ""));
                    ps.setString(6, "Description of generated bug " + i);
                    ps.setString(7, "1. Do something. 2. Observe.");
                    ps.setString(8, severities[i % severities.length]);
                    ps.setString(9, priorities[i % priorities.length]);
                    ps.setString(10, statuses[i % statuses.length].name());
                    ps.setObject(11, start.plusMinutes(i * 52L));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            c.commit();
        }
        bugs = new HibernateBugRepository(sessionFactory);
        reports = new JdbcReportDao(connections);
        assertEquals(EXTRA_BUGS + 12, bugs.count(BugSearchCriteria.all()));
    }

    /** Runs the work once to warm up, then times a second run. */
    private static <T> long timeMillis(Supplier<T> work) {
        work.get();
        long start = System.nanoTime();
        work.get();
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static void assertFast(String what, long millis) {
        assertTrue(millis < LIMIT_MILLIS, what + " took " + millis + " ms, the limit is " + LIMIT_MILLIS + " ms");
    }

    @Test
    void pagedBugListIsFast() {
        assertFast("first page of all bugs", timeMillis(
                () -> bugs.search(BugSearchCriteria.all(), PageRequest.of(0, 25))));
        assertFast("a deep page", timeMillis(
                () -> bugs.search(BugSearchCriteria.all(), PageRequest.of(300, 25))));
    }

    @Test
    void filteredAndSortedSearchesAreFast() {
        BugSearchCriteria filtered = BugSearchCriteria.builder()
                .projectId(1L).status(BugStatus.IN_PROGRESS).priority(Priority.HIGH)
                .sortBy(BugSearchCriteria.SortField.PRIORITY, false).build();
        assertFast("project + status + priority filter, sorted by priority", timeMillis(
                () -> bugs.search(filtered, PageRequest.of(0, 25))));

        BugSearchCriteria assigned = BugSearchCriteria.builder().assigneeId(2L).openOnly(true).build();
        assertFast("a developer's open bugs", timeMillis(() -> bugs.search(assigned, PageRequest.of(0, 25))));
    }

    @Test
    void textSearchIsFast() {
        BugSearchCriteria text = BugSearchCriteria.builder().text("rare keyword").build();
        Page<Bug> page = bugs.search(text, PageRequest.of(0, 25));
        assertEquals(EXTRA_BUGS / 50, page.totalItems());

        assertFast("text search", timeMillis(() -> bugs.search(text, PageRequest.of(0, 25))));
    }

    @Test
    void dashboardAndReportQueriesAreFast() {
        assertFast("bugs by status", timeMillis(() -> reports.bugsByStatus(ReportFilter.all())));
        assertFast("open bugs by priority", timeMillis(() -> reports.openBugsByPriority(ReportFilter.all())));
        assertFast("developer workload", timeMillis(() -> reports.developerWorkload(ReportFilter.all())));
        assertFast("defects per module", timeMillis(() -> reports.defectsPerModule(ReportFilter.all())));
        assertFast("quality summary", timeMillis(() -> reports.qualitySummary(ReportFilter.all())));
        assertFast("a developer's own dashboard", timeMillis(() -> reports.bugsByStatus(ReportFilter.assignedTo(2))));
    }
}
