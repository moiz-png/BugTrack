package com.bugtrack.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.dao.hibernate.HibernateActivityLogRepository;
import com.bugtrack.dao.hibernate.HibernateAttachmentRepository;
import com.bugtrack.dao.hibernate.HibernateBugRepository;
import com.bugtrack.dao.hibernate.HibernateCommentRepository;
import com.bugtrack.dao.hibernate.HibernateResolutionRepository;
import com.bugtrack.dao.hibernate.HibernateUserRepository;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.infra.ConnectionManager;
import com.bugtrack.infra.HibernateUtil;
import com.bugtrack.report.Report;
import com.bugtrack.report.ReportType;
import com.bugtrack.snapshot.OfflineBugExport.OfflineBug;
import com.bugtrack.snapshot.OfflineBugExport.OfflineComment;
import com.bugtrack.testsupport.DatabaseTestBase;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Report snapshots and the offline bug export, on the seed database. */
class SnapshotServiceTest extends DatabaseTestBase {

    @TempDir
    Path tempDir;

    private SnapshotService service;
    private HibernateBugRepository bugs;
    private User admin;

    @BeforeEach
    void createService() {
        bugs = new HibernateBugRepository(sessionFactory);
        service = new SnapshotService(bugs, new HibernateCommentRepository(sessionFactory),
                new HibernateResolutionRepository(sessionFactory), new HibernateActivityLogRepository(sessionFactory),
                new HibernateAttachmentRepository(sessionFactory));
        admin = new HibernateUserRepository(sessionFactory).findById(1).orElseThrow();
    }

    /** A service that has no database at all, like BugTrack on another computer. */
    private static SnapshotService serviceWithoutDatabase() {
        return new SnapshotService(mock(BugRepository.class), mock(CommentRepository.class),
                mock(ResolutionRepository.class), mock(ActivityLogRepository.class),
                mock(AttachmentRepository.class));
    }

    private File file(String name) {
        return tempDir.resolve(name).toFile();
    }

    // ----- report snapshots (FR-34) -----

    @Test
    void aReportSnapshotReopensExactlyAsItWasSaved() throws IOException {
        Report report = new Report(ReportType.QUALITY_SUMMARY, "Quality summary", List.of("Measure", "Value"),
                List.of(Report.Row.of("Total bugs", 12L), Report.Row.of("Reopen rate (%)", 8.3),
                        Report.Row.of("Average resolution time (hours)", (Number) null)),
                LocalDateTime.of(2026, 12, 1, 10, 30), "Ayesha Khan (Admin / PM)");

        service.saveReport(report, file("quality.ser"));

        assertEquals(report, serviceWithoutDatabase().loadReport(file("quality.ser")));
    }

    @Test
    void aSnapshotKeepsTheNumbersEvenAfterTheLiveDataChanges() throws Exception {
        Report before = new com.bugtrack.report.ReportService(new com.bugtrack.dao.jdbc.JdbcReportDao(connections),
                List.of()).generate(ReportType.BUGS_BY_STATUS, admin);
        service.saveReport(before, file("status.ser"));

        bugs.delete(bugs.findById(1).orElseThrow());

        Report reopened = service.loadReport(file("status.ser"));
        assertEquals(12, reopened.chartValues().values().stream().mapToLong(Long::longValue).sum());
        Report now = new com.bugtrack.report.ReportService(new com.bugtrack.dao.jdbc.JdbcReportDao(connections),
                List.of()).generate(ReportType.BUGS_BY_STATUS, admin);
        assertEquals(11, now.chartValues().values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void aBugExportIsNotAReportSnapshot() throws IOException {
        service.exportBugs(List.of(1L), admin, file("bugs.ser"));

        InvalidSnapshotException e = assertThrows(InvalidSnapshotException.class,
                () -> service.loadReport(file("bugs.ser")));

        assertEquals("This file is a offline bug export, not a report snapshot.", e.getMessage());
    }

    // ----- offline bug export (FR-35) -----

    @Test
    void exportsTheSelectedBugsInTheOrderTheyWereSelected() throws IOException {
        OfflineBugExport export = service.exportBugs(List.of(6L, 2L), admin, file("bugs.ser"));

        assertEquals(List.of(6L, 2L), export.bugs().stream().map(OfflineBug::id).toList());
        assertEquals("Ayesha Khan (Admin / PM)", export.exportedBy());
    }

    @Test
    void theExportCarriesTheBugDetails() throws IOException {
        OfflineBug bug = service.exportBugs(List.of(2L), admin, file("bugs.ser")).bugs().get(0);

        assertEquals("Bug table does not refresh after assigning a bug", bug.title());
        assertEquals("BugTrack Desktop", bug.projectName());
        assertEquals("Bug Board", bug.moduleName());
        assertEquals("Hina Tariq", bug.reporterName());
        assertEquals("Ali Raza", bug.assigneeName());
        assertEquals(BugStatus.ASSIGNED, bug.status());
        assertEquals(Severity.MINOR, bug.severity());
        assertEquals(Priority.MEDIUM, bug.priority());
        assertEquals("0.1.0", bug.affectedVersion());
        assertEquals(0, bug.reopenCount());
        assertTrue(bug.stepsToReproduce().startsWith("1. Open the Bug Board"));
    }

    @Test
    void theExportCarriesCommentsWithTheirRepliesAndTheHistory() throws IOException {
        OfflineBug bug = service.exportBugs(List.of(2L), admin, file("bugs.ser")).bugs().get(0);

        assertEquals(2, bug.comments().size());
        OfflineComment first = bug.comments().get(0);
        OfflineComment reply = bug.comments().get(1);
        assertEquals("Hina Tariq", first.author());
        assertNull(first.parentId());
        assertEquals("Ali Raza", reply.author());
        assertEquals(first.id(), reply.parentId());
        assertEquals(1, bug.history().size());
        assertEquals("ASSIGNED", bug.history().get(0).action());
        assertEquals("Ayesha Khan", bug.history().get(0).actor());
        assertEquals("Ali Raza", bug.history().get(0).newValue());
    }

    @Test
    void theExportCarriesFixesAndTheReopenCount() throws IOException {
        OfflineBug bug = service.exportBugs(List.of(6L), admin, file("bugs.ser")).bugs().get(0);

        assertEquals(BugStatus.REOPENED, bug.status());
        assertEquals(1, bug.reopenCount());
        assertEquals(1, bug.fixes().size());
        assertEquals("Ali Raza", bug.fixes().get(0).resolvedBy());
        assertEquals("c3d4e5f", bug.fixes().get(0).commitRef());
        assertEquals(2, bug.history().size());
        assertEquals("REOPENED", bug.history().get(1).action());
    }

    @Test
    void anUnassignedBugHasNoAssignee() throws IOException {
        OfflineBug bug = service.exportBugs(List.of(1L), admin, file("bugs.ser")).bugs().get(0);

        assertNull(bug.assigneeName());
        assertTrue(bug.comments().isEmpty());
        assertTrue(bug.fixes().isEmpty());
        assertNull(bug.dueDate());
    }

    @Test
    void attachmentsAreListedByFileNameOnlyNotByFullPath() throws IOException {
        Bug bug = bugs.findById(1).orElseThrow();
        Attachment attachment = new Attachment(admin, "C:\\Users\\hina\\Pictures\\screenshot.png", "image/png");
        attachment.setBug(bug);
        new HibernateAttachmentRepository(sessionFactory).save(attachment);

        OfflineBug exported = service.exportBugs(List.of(1L), admin, file("bugs.ser")).bugs().get(0);

        assertEquals(1, exported.attachments().size());
        assertEquals("screenshot.png", exported.attachments().get(0).fileName());
        assertEquals("image/png", exported.attachments().get(0).fileType());
        assertEquals("Ayesha Khan", exported.attachments().get(0).uploadedBy());
    }

    @Test
    void theFileOpensOnAnotherComputerWithoutADatabase() throws Exception {
        OfflineBugExport written = service.exportBugs(List.of(2L, 6L, 11L), admin, file("offline.ser"));
        HibernateUtil.shutdown();
        ConnectionManager.shutdown();      // from here on there is no database at all

        OfflineBugExport opened = serviceWithoutDatabase().openBugExport(file("offline.ser"));

        assertEquals(written, opened);
        assertEquals(3, opened.bugs().size());
        assertEquals(2, opened.bugs().get(0).comments().size());
        assertEquals(LocalDate.now().plusDays(2), opened.bugs().get(1).dueDate());
    }

    @Test
    void anOpenedExportIsReadOnly() throws IOException {
        service.exportBugs(List.of(2L), admin, file("offline.ser"));
        OfflineBugExport opened = service.openBugExport(file("offline.ser"));

        assertThrows(UnsupportedOperationException.class, () -> opened.bugs().clear());
        assertThrows(UnsupportedOperationException.class, () -> opened.bugs().get(0).comments().clear());
        assertThrows(UnsupportedOperationException.class, () -> opened.bugs().get(0).history().add(null));
    }

    @Test
    void duplicateSelectionsAreExportedOnce() throws IOException {
        OfflineBugExport export = service.exportBugs(List.of(2L, 2L, 6L), admin, file("bugs.ser"));

        assertEquals(2, export.bugs().size());
    }

    @Test
    void exportingNothingOrAMissingBugIsRefusedAndWritesNoFile() {
        assertThrows(IllegalArgumentException.class, () -> service.exportBugs(List.of(), admin, file("a.ser")));
        assertThrows(IllegalArgumentException.class, () -> service.exportBugs(null, admin, file("a.ser")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.exportBugs(List.of(2L, 9999L), admin, file("b.ser")));

        assertTrue(e.getMessage().contains("9999"), e.getMessage());
        assertFalse(Files.exists(file("a.ser").toPath()));
        assertFalse(Files.exists(file("b.ser").toPath()));
    }

    @Test
    void aReportSnapshotIsNotABugExport() throws IOException {
        Report report = new Report(ReportType.BUGS_BY_STATUS, "Bugs by status", List.of("Status", "Bugs"),
                List.of(Report.Row.of("New", 2L)), LocalDateTime.now(), "x");
        service.saveReport(report, file("report.ser"));

        InvalidSnapshotException e = assertThrows(InvalidSnapshotException.class,
                () -> service.openBugExport(file("report.ser")));

        assertEquals("This file is a report snapshot, not a offline bug export.", e.getMessage());
    }

    @Test
    void aGarbageFileIsRefusedWithAClearMessage() throws IOException {
        Files.writeString(file("garbage.ser").toPath(), "not a snapshot");

        InvalidSnapshotException e = assertThrows(InvalidSnapshotException.class,
                () -> service.openBugExport(file("garbage.ser")));

        assertEquals("This file is not a BugTrack offline bug export.", e.getMessage());
    }

    @Test
    void theRepositoriesAreRequired() {
        assertThrows(IllegalArgumentException.class, () -> new SnapshotService(null,
                mock(CommentRepository.class), mock(ResolutionRepository.class), mock(ActivityLogRepository.class),
                mock(AttachmentRepository.class)));
    }
}
