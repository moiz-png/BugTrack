package com.bugtrack.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.ReportDao;
import com.bugtrack.dao.ReportDao.DeveloperWorkload;
import com.bugtrack.dao.ReportDao.ModuleDefects;
import com.bugtrack.dao.ReportDao.PriorityCount;
import com.bugtrack.dao.ReportDao.QualitySummary;
import com.bugtrack.dao.ReportDao.ReportFilter;
import com.bugtrack.dao.ReportDao.StatusCount;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.report.export.ReportExporter;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReportServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:30:00Z"), ZoneOffset.UTC);

    private ReportDao dao;
    private ReportService service;
    private User admin;
    private User developer;
    private User tester;

    @BeforeEach
    void setUp() throws Exception {
        dao = mock(ReportDao.class);
        service = new ReportService(dao, List.of(), CLOCK);
        admin = user(1, "Ayesha Khan", Role.ADMIN);
        developer = user(2, "Ali Raza", Role.DEVELOPER);
        tester = user(4, "Hina Tariq", Role.QA_TESTER);
    }

    private static User user(long id, String name, Role role) throws Exception {
        User user = new User(name, name.toLowerCase().replace(' ', '.') + "@bugtrack.dev", "hash", role);
        Field field = User.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(user, id);
        return user;
    }

    // ----- who sees what (FR-32) -----

    @Test
    void anAdminSeesEveryBug() {
        service.generate(ReportType.BUGS_BY_STATUS, admin);

        verify(dao).bugsByStatus(new ReportFilter(null, null, null));
    }

    @Test
    void aDeveloperSeesOnlyBugsAssignedToThem() {
        service.generate(ReportType.BUGS_BY_STATUS, developer);

        verify(dao).bugsByStatus(new ReportFilter(null, 2L, null));
    }

    @Test
    void aQaTesterSeesOnlyBugsTheyReported() {
        service.generate(ReportType.BUGS_BY_STATUS, tester);

        verify(dao).bugsByStatus(new ReportFilter(null, null, 4L));
    }

    @Test
    void aProjectCanBeAddedToEveryRole() {
        service.generate(ReportType.OPEN_BY_PRIORITY, admin, 7L);
        service.generate(ReportType.OPEN_BY_PRIORITY, developer, 7L);
        service.generate(ReportType.OPEN_BY_PRIORITY, tester, 7L);

        verify(dao).openBugsByPriority(new ReportFilter(7L, null, null));
        verify(dao).openBugsByPriority(new ReportFilter(7L, 2L, null));
        verify(dao).openBugsByPriority(new ReportFilter(7L, null, 4L));
    }

    @Test
    void everyReportTypeUsesTheViewersFilter() {
        when(dao.qualitySummary(any())).thenReturn(new QualitySummary(0, 0, 0, null));
        for (ReportType type : ReportType.values()) {
            service.generate(type, developer);
        }

        ReportFilter own = new ReportFilter(null, 2L, null);
        verify(dao).bugsByStatus(own);
        verify(dao).openBugsByPriority(own);
        verify(dao).developerWorkload(own);
        verify(dao).defectsPerModule(own);
        verify(dao).qualitySummary(own);
    }

    @Test
    void anUnsavedViewerIsRefusedBecauseTheirFilterWouldMatchEveryBug() {
        User unsaved = new User("New Dev", "new@bugtrack.dev", "hash", Role.DEVELOPER);

        assertThrows(IllegalArgumentException.class, () -> service.generate(ReportType.BUGS_BY_STATUS, unsaved));

        verify(dao, never()).bugsByStatus(any());
    }

    // ----- what each report contains -----

    @Test
    void bugsByStatusHasOneRowPerStatus() {
        when(dao.bugsByStatus(any())).thenReturn(List.of(
                new StatusCount(BugStatus.NEW, 2), new StatusCount(BugStatus.IN_PROGRESS, 5)));

        Report report = service.generate(ReportType.BUGS_BY_STATUS, admin);

        assertEquals(ReportType.BUGS_BY_STATUS, report.type());
        assertEquals("Bugs by status", report.title());
        assertEquals(List.of("Status", "Bugs"), report.columns());
        assertEquals(List.of(Report.Row.of("New", 2L), Report.Row.of("In Progress", 5L)), report.rows());
    }

    @Test
    void generatedAtAndGeneratedForDescribeTheRequest() {
        Report report = service.generate(ReportType.BUGS_BY_STATUS, developer);

        assertEquals(LocalDateTime.of(2026, 12, 1, 10, 30), report.generatedAt());
        assertEquals("Ali Raza (Developer)", report.generatedFor());
    }

    @Test
    void openByPriorityHasOneRowPerPriority() {
        when(dao.openBugsByPriority(any())).thenReturn(List.of(
                new PriorityCount(Priority.LOW, 2), new PriorityCount(Priority.CRITICAL, 3)));

        Report report = service.generate(ReportType.OPEN_BY_PRIORITY, admin);

        assertEquals(List.of("Priority", "Open bugs"), report.columns());
        assertEquals(List.of(Report.Row.of("Low", 2L), Report.Row.of("Critical", 3L)), report.rows());
    }

    @Test
    void developerWorkloadShowsOpenClosedAndOverdue() {
        when(dao.developerWorkload(any())).thenReturn(List.of(new DeveloperWorkload(2, "Ali Raza", 4, 1, 2)));

        Report report = service.generate(ReportType.DEVELOPER_WORKLOAD, admin);

        assertEquals(List.of("Developer", "Open bugs", "Closed bugs", "Overdue"), report.columns());
        assertEquals(List.of(Report.Row.of("Ali Raza", 4L, 1L, 2L)), report.rows());
    }

    @Test
    void defectsPerModuleNamesTheProjectAndHandlesBugsWithoutAModule() {
        when(dao.defectsPerModule(any())).thenReturn(List.of(
                new ModuleDefects("BugTrack Desktop", "Login", 5, 2),
                new ModuleDefects("Campus Portal", null, 1, 0)));

        Report report = service.generate(ReportType.DEFECTS_PER_MODULE, admin);

        assertEquals(List.of("Project / Module", "Total bugs", "Open bugs"), report.columns());
        assertEquals(List.of(Report.Row.of("BugTrack Desktop / Login", 5L, 2L),
                Report.Row.of("Campus Portal / (no module)", 1L, 0L)), report.rows());
    }

    @Test
    void qualitySummaryRoundsTheRateAndTheAverageToOneDecimal() {
        when(dao.qualitySummary(any())).thenReturn(new QualitySummary(12, 2, 1, 13.04));

        Report report = service.generate(ReportType.QUALITY_SUMMARY, admin);

        assertEquals(List.of("Measure", "Value"), report.columns());
        assertEquals(List.of(
                Report.Row.of("Total bugs", 12L),
                Report.Row.of("Closed bugs", 2L),
                Report.Row.of("Bugs reopened at least once", 1L),
                Report.Row.of("Reopen rate (%)", 8.3),
                Report.Row.of("Average resolution time (hours)", 13.0)), report.rows());
    }

    @Test
    void qualitySummaryWithNoClosedBugsHasNoAverage() {
        when(dao.qualitySummary(any())).thenReturn(new QualitySummary(0, 0, 0, null));

        Report report = service.generate(ReportType.QUALITY_SUMMARY, admin);

        assertNull(report.rows().get(4).values().get(0));
        assertEquals(0.0, report.rows().get(3).values().get(0));
    }

    // ----- export (Strategy) -----

    private static ReportExporter exporter(ExportFormat format) {
        ReportExporter exporter = mock(ReportExporter.class);
        when(exporter.format()).thenReturn(format);
        return exporter;
    }

    @Test
    void exportHandsTheReportToTheExporterForTheFormat() throws IOException {
        ReportExporter csv = exporter(ExportFormat.CSV);
        ReportExporter pdf = exporter(ExportFormat.PDF);
        ReportService withExporters = new ReportService(dao, List.of(csv, pdf), CLOCK);
        Report report = withExporters.generate(ReportType.BUGS_BY_STATUS, admin);
        File target = new File("report.pdf");

        withExporters.export(report, ExportFormat.PDF, target);

        verify(pdf).export(report, target);
        verify(csv, never()).export(any(), any());
    }

    @Test
    void exportingToAnUnsupportedFormatIsRefused() {
        ReportService csvOnly = new ReportService(dao, List.of(exporter(ExportFormat.CSV)), CLOCK);
        Report report = csvOnly.generate(ReportType.BUGS_BY_STATUS, admin);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> csvOnly.export(report, ExportFormat.PDF, new File("report.pdf")));

        assertTrue(e.getMessage().contains("PDF"), e.getMessage());
    }

    @Test
    void twoExportersForTheSameFormatAreRefused() {
        List<ReportExporter> twoCsv = List.of(exporter(ExportFormat.CSV), exporter(ExportFormat.CSV));

        assertThrows(IllegalArgumentException.class, () -> new ReportService(dao, twoCsv, CLOCK));
    }

    @Test
    void anExportFailureReachesTheCaller() throws IOException {
        ReportExporter csv = exporter(ExportFormat.CSV);
        ReportService withCsv = new ReportService(dao, List.of(csv), CLOCK);
        Report report = withCsv.generate(ReportType.BUGS_BY_STATUS, admin);
        File target = new File("report.csv");
        org.mockito.Mockito.doThrow(new IOException("disk full")).when(csv).export(report, target);

        IOException e = assertThrows(IOException.class, () -> withCsv.export(report, ExportFormat.CSV, target));

        assertEquals("disk full", e.getMessage());
    }
}
