package com.bugtrack.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.bugtrack.dao.ReportDao.DeveloperWorkload;
import com.bugtrack.dao.ReportDao.ModuleDefects;
import com.bugtrack.dao.ReportDao.PriorityCount;
import com.bugtrack.dao.ReportDao.QualitySummary;
import com.bugtrack.dao.ReportDao.ReportFilter;
import com.bugtrack.dao.ReportDao.StatusCount;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.testsupport.DatabaseTestBase;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Checks every report against the known seed data. Seed bug statuses: 1 NEW, 2 ASSIGNED, 3 IN_PROGRESS,
 * 4 QA_VERIFICATION, 5 CLOSED, 6 REOPENED, 7 IN_PROGRESS, 8 ASSIGNED, 9 REJECTED, 10 QA_VERIFICATION, 11 NEW,
 * 12 CLOSED.
 */
class JdbcReportDaoTest extends DatabaseTestBase {

    private JdbcReportDao reports;

    @BeforeEach
    void createDao() {
        reports = new JdbcReportDao(connections);
    }

    private void exec(String sql) throws SQLException {
        try (Connection c = connections.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private static Map<BugStatus, Long> byStatus(List<StatusCount> rows) {
        return rows.stream().collect(Collectors.toMap(StatusCount::status, StatusCount::count));
    }

    // ----- report 1 -----

    @Test
    void bugsByStatusListsEveryStatusInLifecycleOrder() {
        List<StatusCount> rows = reports.bugsByStatus(ReportFilter.all());

        assertEquals(List.of(BugStatus.values()), rows.stream().map(StatusCount::status).toList());
        Map<BugStatus, Long> counts = byStatus(rows);
        assertEquals(2, counts.get(BugStatus.NEW));
        assertEquals(2, counts.get(BugStatus.ASSIGNED));
        assertEquals(2, counts.get(BugStatus.IN_PROGRESS));
        assertEquals(0, counts.get(BugStatus.RESOLVED), "statuses with no bugs still appear");
        assertEquals(2, counts.get(BugStatus.QA_VERIFICATION));
        assertEquals(2, counts.get(BugStatus.CLOSED));
        assertEquals(1, counts.get(BugStatus.REOPENED));
        assertEquals(1, counts.get(BugStatus.REJECTED));
        assertEquals(12, counts.values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void bugsByStatusHonoursEachFilter() {
        Map<BugStatus, Long> project2 = byStatus(reports.bugsByStatus(ReportFilter.forProject(2)));
        assertEquals(5, project2.values().stream().mapToLong(Long::longValue).sum());
        assertEquals(1, project2.get(BugStatus.REJECTED));
        assertEquals(0, project2.get(BugStatus.CLOSED));

        Map<BugStatus, Long> ali = byStatus(reports.bugsByStatus(ReportFilter.assignedTo(2)));
        assertEquals(5, ali.values().stream().mapToLong(Long::longValue).sum());
        assertEquals(1, ali.get(BugStatus.REOPENED));

        Map<BugStatus, Long> usman = byStatus(reports.bugsByStatus(ReportFilter.reportedBy(5)));
        assertEquals(5, usman.values().stream().mapToLong(Long::longValue).sum());
        assertEquals(1, usman.get(BugStatus.NEW));
    }

    @Test
    void filtersCombine() {
        Map<BugStatus, Long> counts = byStatus(reports.bugsByStatus(new ReportFilter(1L, 2L, 4L)));

        // project 1, assigned to Ali, reported by Hina: bugs 2, 4, 6, 12
        assertEquals(4, counts.values().stream().mapToLong(Long::longValue).sum());
    }

    // ----- report 2 -----

    @Test
    void openBugsByPriorityLeavesOutClosedAndRejectedBugs() {
        List<PriorityCount> rows = reports.openBugsByPriority(ReportFilter.all());

        assertEquals(List.of(Priority.values()), rows.stream().map(PriorityCount::priority).toList());
        assertEquals(List.of(2L, 2L, 3L, 2L), rows.stream().map(PriorityCount::count).toList());
    }

    @Test
    void openBugsByPriorityHonoursTheFilter() {
        List<PriorityCount> rows = reports.openBugsByPriority(ReportFilter.forProject(2));

        // open bugs of project 2: 7 CRITICAL, 8 CRITICAL, 10 HIGH, 11 MEDIUM
        assertEquals(List.of(0L, 1L, 1L, 2L), rows.stream().map(PriorityCount::count).toList());
    }

    // ----- report 3 -----

    @Test
    void developerWorkloadCountsOpenClosedAndOverdueBugs() {
        List<DeveloperWorkload> rows = reports.developerWorkload(ReportFilter.all());

        assertEquals(2, rows.size());
        DeveloperWorkload ali = rows.get(0);
        assertEquals("Ali Raza", ali.name());
        assertEquals(2L, ali.developerId());
        assertEquals(4, ali.openBugs());
        assertEquals(1, ali.closedBugs());
        assertEquals(0, ali.overdue());
        DeveloperWorkload bilal = rows.get(1);
        assertEquals("Bilal Ahmed", bilal.name());
        assertEquals(3, bilal.openBugs());
        assertEquals(1, bilal.closedBugs());
    }

    @Test
    void aBugPastItsDueDateIsOverdueOnlyWhileItIsOpen() throws SQLException {
        exec("UPDATE bugs SET due_date = DATEADD('DAY', -3, CURRENT_DATE) WHERE bug_id IN (7, 12)");

        DeveloperWorkload ali = reports.developerWorkload(ReportFilter.all()).get(0);

        assertEquals(1, ali.overdue(), "bug 7 is open and late; bug 12 is closed, so it does not count");
    }

    @Test
    void developerWorkloadCanBeLimitedToOneDeveloperOrProject() {
        List<DeveloperWorkload> bilalOnly = reports.developerWorkload(ReportFilter.assignedTo(3));
        assertEquals(1, bilalOnly.size());
        assertEquals("Bilal Ahmed", bilalOnly.get(0).name());

        List<DeveloperWorkload> project2 = reports.developerWorkload(ReportFilter.forProject(2));
        assertEquals(2, project2.size());
    }

    // ----- report 4 -----

    @Test
    void defectsPerModuleCountsTotalAndOpenBugs() {
        List<ModuleDefects> rows = reports.defectsPerModule(ReportFilter.all());

        assertEquals(7, rows.size());
        assertEquals(new ModuleDefects("BugTrack Desktop", "Bug Board", 2, 2), rows.get(0));
        assertEquals(new ModuleDefects("BugTrack Desktop", "Login", 2, 1), rows.get(1));
        assertEquals(new ModuleDefects("BugTrack Desktop", "Reports", 2, 1), rows.get(2));
        assertEquals(new ModuleDefects("Campus Portal", "Timetable", 1, 0), rows.get(6));
        assertEquals(12, rows.stream().mapToLong(ModuleDefects::totalBugs).sum());
    }

    @Test
    void defectsPerModuleCanBeLimitedToAProject() {
        List<ModuleDefects> rows = reports.defectsPerModule(ReportFilter.forProject(2));

        assertEquals(3, rows.size());
        assertEquals(List.of("Enrollment", "Fees", "Timetable"), rows.stream().map(ModuleDefects::moduleName).toList());
    }

    @Test
    void bugsWithoutAModuleAppearAsTheirOwnRow() throws SQLException {
        exec("UPDATE bugs SET module_id = NULL WHERE bug_id = 9");

        List<ModuleDefects> rows = reports.defectsPerModule(ReportFilter.forProject(2));

        assertEquals(new ModuleDefects("Campus Portal", null, 1, 0),
                rows.stream().filter(r -> r.moduleName() == null).findFirst().orElseThrow());
    }

    // ----- report 5 -----

    @Test
    void qualitySummaryHasTheTotalsReopenRateAndAverageResolutionTime() {
        QualitySummary summary = reports.qualitySummary(ReportFilter.all());

        assertEquals(12, summary.totalBugs());
        assertEquals(2, summary.closedBugs());
        assertEquals(1, summary.reopenedBugs());
        assertEquals(1.0 / 12, summary.reopenRate(), 1e-9);
        // both closed bugs were fixed 13 hours after they were reported
        assertEquals(13.0, summary.averageResolutionHours(), 0.05);
    }

    @Test
    void qualitySummaryHasNoAverageWhenNothingWasClosed() {
        QualitySummary summary = reports.qualitySummary(ReportFilter.forProject(2));

        assertEquals(5, summary.totalBugs());
        assertEquals(0, summary.closedBugs());
        assertEquals(0, summary.reopenedBugs());
        assertNull(summary.averageResolutionHours());
    }

    @Test
    void qualitySummaryOfNothingIsAllZeros() {
        QualitySummary summary = reports.qualitySummary(ReportFilter.assignedTo(5));

        assertEquals(0, summary.totalBugs());
        assertEquals(0, summary.closedBugs());
        assertEquals(0, summary.reopenedBugs());
        assertEquals(0.0, summary.reopenRate());
        assertNull(summary.averageResolutionHours());
    }

    @Test
    void theAverageUsesTheLastFixOfAReopenedThenClosedBug() throws SQLException {
        // bug 6 was fixed (230 h ago), reopened, fixed again just now, then closed
        exec("UPDATE bugs SET status = 'CLOSED' WHERE bug_id = 6");
        exec("INSERT INTO resolutions (bug_id, resolved_by, root_cause, fix_description, commit_ref)"
                + " VALUES (6, 2, 'again', 'fixed again', 'zzz9999')");

        QualitySummary summary = reports.qualitySummary(ReportFilter.assignedTo(2));

        // Ali's closed bugs: 12 (13 h) and 6 (reported 243 h ago, last fix now => about 243 h)
        assertEquals(2, summary.closedBugs());
        assertEquals((13.0 + 243.0) / 2, summary.averageResolutionHours(), 0.1);
    }
}
