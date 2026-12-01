package com.bugtrack.ui.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.infra.ConnectionManager;
import com.bugtrack.infra.HibernateUtil;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.service.impl.ServiceContainer;
import com.bugtrack.snapshot.SettingsStore;
import com.bugtrack.snapshot.TableLayout;
import com.bugtrack.testsupport.DatabaseTestBase;
import com.bugtrack.ui.model.ActivityView;
import com.bugtrack.ui.model.BugDraft;
import com.bugtrack.ui.model.BugFilter;
import com.bugtrack.ui.model.BugStatus;
import com.bugtrack.ui.model.BugView;
import com.bugtrack.ui.model.CommentView;
import com.bugtrack.ui.model.ExportFormat;
import com.bugtrack.ui.model.NotificationView;
import com.bugtrack.ui.model.Priority;
import com.bugtrack.ui.model.ProjectView;
import com.bugtrack.ui.model.ReportType;
import com.bugtrack.ui.model.ReportView;
import com.bugtrack.ui.model.Role;
import com.bugtrack.ui.model.SettingsView;
import com.bugtrack.ui.model.Severity;
import com.bugtrack.ui.model.UserView;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The whole {@link UiBackend} contract, as the screens use it, on the real services and the seed database. It checks
 * what the screens depend on: the views are filled in, the errors are the two the screens expect, and the same
 * rules apply as in the services.
 */
class ServiceBackendTest extends DatabaseTestBase {

    @TempDir
    Path tempDir;

    private ServiceBackend backend;
    private UserView admin;
    private UserView developer;
    private UserView tester;

    @BeforeEach
    void connect() {
        ServiceContainer services = ServiceContainer.create(sessionFactory, connections,
                new SettingsStore(tempDir.resolve("settings")), new PasswordHasher(4));
        backend = new ServiceBackend(services);
        tester = login("qa@bugtrack.dev");
        developer = login("dev@bugtrack.dev");
        login("bilal@bugtrack.dev");
        admin = login("admin@bugtrack.dev");      // the last login is the user the adapter acts as
    }

    private UserView login(String email) {
        return backend.login(email, "password").orElseThrow();
    }

    private BugDraft draft(String module, String title) {
        return new BugDraft(1, module, "0.1.0", title, "Something is wrong", "1. Open it. 2. Look.", "It works",
                "It does not", "Windows 11", Severity.MAJOR, Priority.HIGH, List.of());
    }

    // ===== authentication =====

    @Test
    void aValidLoginReturnsTheUserView() {
        UserView user = backend.login("ADMIN@bugtrack.dev", "password").orElseThrow();

        assertEquals("Ayesha Khan", user.getName());
        assertEquals(Role.ADMIN, user.getRole());
        assertTrue(user.isActive());
    }

    @Test
    void aWrongPasswordAnUnknownEmailAndADeactivatedAccountAllGiveEmpty() {
        assertTrue(backend.login("admin@bugtrack.dev", "nope").isEmpty());
        assertTrue(backend.login("nobody@bugtrack.dev", "password").isEmpty());
        backend.setUserActive(tester.getId(), false);
        assertTrue(backend.login("qa@bugtrack.dev", "password").isEmpty());
    }

    @Test
    void callsBeforeLoginAreRefusedWithAMessage() {
        ServiceBackend fresh = new ServiceBackend(ServiceContainer.create(sessionFactory, connections,
                new SettingsStore(tempDir), new PasswordHasher(4)));

        IllegalStateException e = assertThrows(IllegalStateException.class, fresh::listUsers);

        assertEquals("You are not logged in. Please log in.", e.getMessage());
    }

    @Test
    void afterLogoutNothingWorks() {
        backend.logout(admin);

        assertThrows(IllegalStateException.class, () -> backend.listUsers());
        assertThrows(IllegalStateException.class, () -> backend.findBugs(BugFilter.all()));
    }

    // ===== users =====

    @Test
    void usersAreListedByRoleAndManaged() {
        assertEquals(5, backend.listUsers().size());
        assertEquals(2, backend.listUsersByRole(Role.DEVELOPER).size());

        UserView created = backend.createUser("Sara Noor", "sara@bugtrack.dev", Role.QA_TESTER, "a-good-password");
        assertEquals("Sara Noor", created.getName());
        assertTrue(backend.login("sara@bugtrack.dev", "a-good-password").isPresent());
        login("admin@bugtrack.dev");              // the adapter acts as whoever logged in last

        created.setName("Sara N. Noor");
        created.setRole(Role.DEVELOPER);
        UserView updated = backend.updateUser(created);
        assertEquals(Role.DEVELOPER, updated.getRole());
        assertEquals("Sara N. Noor", updated.getName());

        backend.resetPassword(created.getId(), "another-password");
        assertTrue(backend.login("sara@bugtrack.dev", "another-password").isPresent());
        login("admin@bugtrack.dev");
        backend.setUserActive(created.getId(), false);
        assertFalse(backend.listUsers().stream().filter(u -> u.getId() == created.getId()).findFirst().orElseThrow().isActive());
    }

    @Test
    void aDuplicateEmailIsRefusedAsAnIllegalState() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> backend.createUser("Clone", "admin@bugtrack.dev", Role.ADMIN, "a-good-password"));

        assertEquals("A user with the email admin@bugtrack.dev already exists.", e.getMessage());
    }

    // ===== projects =====

    @Test
    void projectsAreListedWithTheirModulesAndMembers() {
        List<ProjectView> projects = backend.listProjects();

        assertEquals(2, projects.size());
        ProjectView desktop = projects.get(0);
        assertEquals("BugTrack Desktop", desktop.getName());
        assertEquals(4, desktop.getModules().size());
        assertTrue(desktop.getModules().contains("Bug Board"));
        assertEquals(5, desktop.getMemberIds().size());
    }

    @Test
    void aNewProjectIsSavedAndItsIdIsSetOnTheViewTheScreenHolds() {
        ProjectView view = new ProjectView(0, "Library App", "Book lending", "1.0");
        view.getModules().addAll(List.of("Catalog", "Loans"));
        view.getMemberIds().addAll(List.of(2L, 4L));

        ProjectView saved = backend.saveProject(view);

        assertTrue(saved.getId() > 0);
        assertEquals(saved.getId(), view.getId());
        assertEquals(List.of("Catalog", "Loans"), saved.getModules());
        assertEquals(3, backend.listProjects().size());
    }

    @Test
    void aProjectNeedsAName() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> backend.saveProject(new ProjectView(0, " ", null, null)));

        assertEquals("A project needs a name.", e.getMessage());
    }

    // ===== bugs =====

    @Test
    void findBugsReturnsFilledInViewsMostRecentlyUpdatedFirst() {
        List<BugView> bugs = backend.findBugs(BugFilter.all());

        assertEquals(12, bugs.size());
        assertEquals(11, bugs.get(0).getId(), "bug 11 was updated most recently");
        BugView first = bugs.get(0);
        assertEquals("Course search ignores lowercase input", first.getTitle());
        assertEquals("Campus Portal", first.getProjectName());
        assertEquals("Enrollment", first.getModule());
        assertEquals(BugStatus.NEW, first.getStatus());
        assertEquals(Priority.MEDIUM, first.getPriority());
        assertEquals("Usman Ali", first.getReporter().getName());
        assertNull(first.getAssignee());
        assertNotNull(first.getCreatedAt());
    }

    @Test
    void filtersWorkIncludingTheModuleNameAndText() {
        assertEquals(2, backend.findBugs(BugFilter.byStatus(BugStatus.NEW)).size());
        assertEquals(5, backend.findBugs(BugFilter.assignedTo(2)).size());
        assertEquals(5, backend.findBugs(BugFilter.reportedBy(5)).size());
        BugFilter module = new BugFilter(null, null, "Fees", null, null, null, null, null, null, null);
        assertEquals(2, backend.findBugs(module).size());
        BugFilter text = new BugFilter("csv", 1L, null, null, null, null, null, null, null, null);
        assertEquals(List.of(3L), backend.findBugs(text).stream().map(BugView::getId).toList());
        BugFilter range = new BugFilter(null, null, null, null, null, null, null, null,
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));
        assertTrue(backend.findBugs(range).isEmpty());
        assertEquals(12, backend.findBugs(null).size(), "no filter means everything");
    }

    @Test
    void getBugIncludesTheFixAndTheAttachmentsButAListDoesNot() {
        backend.addAttachment(6, "C:\\logs\\crash.log", admin);

        BugView detail = backend.getBug(6);

        assertEquals(BugStatus.REOPENED, detail.getStatus());
        assertEquals(1, detail.getReopenCount());
        assertEquals("Ali Raza", detail.getAssignee().getName());
        assertEquals("c3d4e5f", detail.getResolution().commitRef());
        assertEquals("Ali Raza", detail.getResolution().resolvedBy());
        assertEquals(List.of("C:\\logs\\crash.log"), detail.getAttachments());
        BugView inList = backend.findBugs(BugFilter.all()).stream().filter(b -> b.getId() == 6).findFirst().orElseThrow();
        assertNull(inList.getResolution());
        assertTrue(inList.getAttachments().isEmpty());
    }

    @Test
    void aMissingBugIsAnIllegalArgument() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> backend.getBug(999));

        assertEquals("Bug #999 does not exist.", e.getMessage());
    }

    @Test
    void reportingResolvesTheModuleByNameAndAddsTheAttachments() {
        BugDraft draft = new BugDraft(1, "login", "0.1.0", "Remember-me checkbox is ignored", "Description here",
                "1. Tick it. 2. Log in.", null, null, null, Severity.MINOR, Priority.LOW,
                List.of("C:\\shots\\one.png", "C:\\shots\\two.png"));

        BugView bug = backend.reportBug(draft, tester);

        assertTrue(bug.getId() > 12);
        assertEquals(BugStatus.NEW, bug.getStatus());
        assertEquals("Login", bug.getModule());
        assertEquals(Priority.LOW, bug.getPriority());
        assertEquals("Hina Tariq", bug.getReporter().getName());
        assertEquals(2, bug.getAttachments().size());
    }

    @Test
    void anUnknownModuleNameIsAnIllegalArgument() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> backend.reportBug(draft("Billing", "A valid title for the bug"), tester));

        assertEquals("The module \"Billing\" does not exist in the project BugTrack Desktop.", e.getMessage());
    }

    @Test
    void validationAndPermissionFailuresAreIllegalStates() {
        assertEquals("The title must be at least 5 characters.", assertThrows(IllegalStateException.class,
                () -> backend.reportBug(draft(null, "Bug"), tester)).getMessage());
        assertEquals("Your role (Developer) is not allowed to do this.", assertThrows(IllegalStateException.class,
                () -> backend.reportBug(draft(null, "A valid title for the bug"), developer)).getMessage());
    }

    @Test
    void aReporterEditsTheirBugAndSeesTheNewDetails() {
        BugView bug = backend.reportBug(draft(null, "Original title of the bug"), tester);
        BugDraft edited = new BugDraft(1, null, "0.1.0", "A clearer title for the bug", "Something is wrong",
                "1. Open it. 2. Look.", "It works", "It does not", "Windows 11", Severity.CRITICAL, Priority.LOW,
                List.of());

        BugView updated = backend.updateBug(bug.getId(), edited, tester);

        assertEquals("A clearer title for the bug", updated.getTitle());
        assertEquals(Severity.CRITICAL, updated.getSeverity());
        assertEquals(Priority.HIGH, updated.getPriority(), "a tester's priority is only a suggestion");
    }

    @Test
    void similarBugsAreSuggestedByTitle() {
        List<BugView> similar = backend.findSimilarBugs(1, "Login button disabled");

        assertEquals(List.of(1L), similar.stream().map(BugView::getId).toList());
    }

    // ===== workflow =====

    @Test
    void aBugTravelsTheWholeLifecycleThroughTheAdapter() {
        BugView bug = backend.reportBug(draft(null, "Export dialog freezes on big reports"), tester);
        long id = bug.getId();

        BugView assigned = backend.assignBug(id, developer.getId(), Priority.CRITICAL, LocalDate.now().plusDays(3), admin);
        assertEquals(BugStatus.ASSIGNED, assigned.getStatus());
        assertEquals("Ali Raza", assigned.getAssignee().getName());
        assertEquals(Priority.CRITICAL, assigned.getPriority());

        assertEquals(BugStatus.IN_PROGRESS, backend.startWork(id, developer).getStatus());
        BugView resolved = backend.resolveBug(id, "Unbounded loop", "Added a limit", "abc1234", developer);
        assertEquals(BugStatus.QA_VERIFICATION, resolved.getStatus());
        assertEquals("abc1234", resolved.getResolution().commitRef());

        BugView reopened = backend.reopenBug(id, "Still freezes at 10,000 rows", tester);
        assertEquals(BugStatus.REOPENED, reopened.getStatus());
        assertEquals(1, reopened.getReopenCount());

        backend.startWork(id, developer);
        backend.resolveBug(id, "Second cause", "Second fix", null, developer);
        assertEquals(BugStatus.CLOSED, backend.verifyFix(id, tester).getStatus());
    }

    @Test
    void rejectingANewBugWorks() {
        BugView bug = backend.reportBug(draft(null, "Typo in the footer text"), tester);

        assertEquals(BugStatus.REJECTED, backend.rejectBug(bug.getId(), "Duplicate of #6", admin).getStatus());
    }

    @Test
    void illegalMovesAndWrongRolesAreIllegalStatesWithTheServicesMessage() {
        BugView bug = backend.reportBug(draft(null, "Typo in the footer text"), tester);

        assertEquals("Only bugs waiting in QA Verification can be closed.", assertThrows(IllegalStateException.class,
                () -> backend.verifyFix(bug.getId(), admin)).getMessage());
        assertEquals("Only an Admin / PM can assign bugs.", assertThrows(IllegalStateException.class,
                () -> backend.assignBug(bug.getId(), developer.getId(), Priority.LOW, null, tester)).getMessage());
        assertEquals("Only the assigned developer can start work on this bug.", assertThrows(IllegalStateException.class,
                () -> backend.startWork(1, developer)).getMessage());
    }

    @Test
    void bulkAssignAndBulkCloseReturnHowManyChanged() {
        long a = backend.reportBug(draft(null, "First new bug to triage"), tester).getId();
        long b = backend.reportBug(draft(null, "Second new bug to triage"), tester).getId();

        assertEquals(2, backend.bulkAssign(List.of(a, b), developer.getId(), admin));
        assertEquals(2, backend.bulkClose(List.of(4L, 10L), admin));
        assertEquals(BugStatus.CLOSED, backend.getBug(4).getStatus());
    }

    // ===== comments, history, notifications =====

    @Test
    void commentsHaveAuthorsAndRepliesAndMentionsNotifyThePerson() {
        List<CommentView> before = backend.listComments(2);
        assertEquals(2, before.size());
        assertNull(before.get(0).parentId());
        assertEquals(before.get(0).id(), before.get(1).parentId());
        long bilalBefore = backend.countUnread(3);

        CommentView reply = backend.addComment(2, before.get(0).id(), "Thanks @Bilal for the review", developer);

        assertEquals("Ali Raza", reply.authorName());
        assertTrue(reply.isReply());
        assertEquals(2, reply.bugId());
        assertEquals(bilalBefore + 1, backend.countUnread(3));
        assertEquals(3, backend.listComments(2).size());
    }

    @Test
    void historyShowsNewestFirstWithSentencesAndStatusNames() {
        BugView bug = backend.reportBug(draft(null, "Export dialog freezes on big reports"), tester);
        backend.assignBug(bug.getId(), developer.getId(), Priority.HIGH, null, admin);
        backend.startWork(bug.getId(), developer);

        List<ActivityView> history = backend.listActivity(bug.getId());

        assertEquals("Changed status", history.get(0).action());
        assertEquals("Assigned", history.get(0).oldValue());
        assertEquals("In Progress", history.get(0).newValue());
        assertEquals("Ali Raza", history.get(0).userName());
        ActivityView assigned = history.stream().filter(h -> h.action().equals("Assigned the bug")).findFirst().orElseThrow();
        assertEquals("Unassigned", assigned.oldValue());
        assertEquals("Ali Raza", assigned.newValue());
        ActivityView reported = history.get(history.size() - 1);
        assertEquals("Reported the bug", reported.action());
        assertEquals("New", reported.newValue());
    }

    @Test
    void notificationsCanBeListedCountedAndMarkedRead() {
        List<NotificationView> list = backend.listNotifications(1);

        assertEquals(2, list.size());
        assertFalse(list.get(0).read());
        assertEquals(2, backend.countUnread(1));
        backend.markNotificationRead(list.get(0).id());
        assertEquals(1, backend.countUnread(1));
        backend.markAllRead(1);
        assertEquals(0, backend.countUnread(1));
    }

    @Test
    void markingSomeoneElsesNotificationAsReadIsRefused() {
        long aliNotification = backend.listNotifications(2).get(0).id();

        assertThrows(IllegalStateException.class, () -> backend.markNotificationRead(aliNotification));
    }

    // ===== reports and snapshots =====

    @Test
    void everyReportCanBeBuiltForTheAdmin() {
        for (ReportType type : ReportType.values()) {
            ReportView report = backend.buildReport(type, admin);

            assertEquals(type, report.type());
            assertFalse(report.values().isEmpty(), type.name());
            assertEquals("Ayesha Khan (Admin / PM)", report.generatedFor());
        }
    }

    @Test
    void aDeveloperGetsOnlyTheirOwnNumbers() {
        ReportView report = backend.buildReport(ReportType.BUGS_BY_STATUS, developer);

        assertEquals(5, report.values().values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void exportingAReportWritesAllItsColumnsNotJustTheOnesTheScreenShows() throws IOException {
        ReportView workload = backend.buildReport(ReportType.DEVELOPER_WORKLOAD, admin);
        File csv = tempDir.resolve("workload.csv").toFile();

        backend.exportReport(workload, ExportFormat.CSV, csv);

        List<String> lines = Files.readAllLines(csv.toPath(), StandardCharsets.UTF_8);
        assertEquals("Developer,Open bugs,Closed bugs,Overdue", lines.get(0));
        assertTrue(lines.get(1).startsWith("Ali Raza,4,1,"), lines.get(1));
    }

    @Test
    void aReportCanBeExportedAsPdf() throws IOException {
        File pdf = tempDir.resolve("status.pdf").toFile();

        backend.exportReport(backend.buildReport(ReportType.BUGS_BY_STATUS, admin), ExportFormat.PDF, pdf);

        assertTrue(pdf.length() > 500);
    }

    @Test
    void aSnapshotReopensExactlyAndCanStillBeExported() throws IOException {
        ReportView original = backend.buildReport(ReportType.OPEN_BY_PRIORITY, admin);
        File snapshot = tempDir.resolve("priority.ser").toFile();

        backend.saveSnapshot(original, snapshot);
        ReportView reopened = backend.loadSnapshot(snapshot);

        assertEquals(original, reopened);
        File csv = tempDir.resolve("fromSnapshot.csv").toFile();
        backend.exportReport(reopened, ExportFormat.CSV, csv);
        assertEquals("Priority,Open bugs", Files.readAllLines(csv.toPath()).get(0));
    }

    @Test
    void aViewThatWasNeverBuiltHereIsStillExportedFromItsVisibleColumns() throws IOException {
        ReportView foreign = new ReportView(ReportType.BUGS_BY_STATUS, "Bugs by status",
                new java.util.LinkedHashMap<>(java.util.Map.of("New", 3L)), java.time.LocalDateTime.now(), "someone");
        File csv = tempDir.resolve("foreign.csv").toFile();

        backend.exportReport(foreign, ExportFormat.CSV, csv);

        assertEquals(List.of("Status,Bugs", "New,3"), Files.readAllLines(csv.toPath()));
    }

    @Test
    void aFileThatIsNotASnapshotIsRefusedWithAReadableMessage() throws IOException {
        File junk = tempDir.resolve("junk.ser").toFile();
        Files.writeString(junk.toPath(), "this is not a snapshot");

        IOException e = assertThrows(IOException.class, () -> backend.loadSnapshot(junk));

        assertEquals("This file is not a BugTrack report snapshot.", e.getMessage());
    }

    // ===== settings =====

    @Test
    void settingsAreSavedAndRestoredAndTheTableLayoutSurvives() {
        SettingsView defaults = backend.loadSettings(1);
        assertEquals(SettingsView.LIGHT, defaults.getTheme());
        assertEquals(20, defaults.getPageSize());
        assertTrue(defaults.getSavedSearches().isEmpty());

        SettingsView settings = new SettingsView();
        settings.setTheme(SettingsView.DARK);
        settings.setDefaultProjectId(2L);
        settings.setPageSize(50);
        settings.getSavedSearches().put("Fee bugs", new BugFilter("fee", 2L, "Fees", BugStatus.IN_PROGRESS,
                Priority.HIGH, Severity.MAJOR, 2L, null, LocalDate.of(2026, 11, 1), null));
        backend.saveSettings(1, settings);

        SettingsView restored = backend.loadSettings(1);
        assertEquals(SettingsView.DARK, restored.getTheme());
        assertEquals(2L, restored.getDefaultProjectId());
        assertEquals(50, restored.getPageSize());
        BugFilter saved = restored.getSavedSearches().get("Fee bugs");
        assertEquals("Fees", saved.module());
        assertEquals(BugStatus.IN_PROGRESS, saved.status());
        assertEquals(Priority.HIGH, saved.priority());
        assertEquals(LocalDate.of(2026, 11, 1), saved.createdFrom());
    }

    @Test
    void savingSettingsKeepsWhatTheScreenDoesNotEdit() throws IOException {
        SettingsStore store = new SettingsStore(tempDir.resolve("settings"));
        var layoutSettings = store.load(1);
        layoutSettings.setTableLayout(new TableLayout(List.of("Title", "Status"), java.util.Set.of(),
                java.util.Map.of(), "Status", false));
        store.save(1, layoutSettings);

        SettingsView view = backend.loadSettings(1);
        view.setPageSize(75);
        backend.saveSettings(1, view);

        assertEquals(List.of("Title", "Status"), store.load(1).getTableLayout().columnOrder());
        assertEquals(75, store.load(1).getPageSize());
    }

    // ===== a database failure =====

    @Test
    void aDatabaseFailureReachesTheScreenAsAnIllegalStateWithAMessage() {
        HibernateUtil.shutdown();
        ConnectionManager.shutdown();

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> backend.findBugs(BugFilter.all()));

        assertTrue(e.getMessage().startsWith("The database could not complete the request"), e.getMessage());
    }

    @Test
    void theScreensGetTheSameBugsAsTheServicesFind() {
        assertEquals(12, backend.findBugs(BugFilter.all()).size());
        assertEquals(Optional.of("Ayesha Khan"), backend.listUsers().stream().filter(u -> u.getId() == 1)
                .map(UserView::getName).findFirst());
        assertNotNull(BugSearchCriteria.all());
    }

    // ===== offline export (FR-35) and undo (FR-37) =====

    @Test
    void offlineExportOpensReadOnlyWithCommentsAndHistory() throws IOException {
        BugView bug = backend.reportBug(draft(null, "Export screen freezes"), tester);
        backend.addComment(bug.getId(), null, "Seen on two machines", tester);
        File file = tempDir.resolve("bugs.ser").toFile();

        backend.exportOfflineBugs(List.of(bug.getId()), admin, file);
        var export = backend.openOfflineExport(file);

        assertEquals(1, export.bugs().size());
        assertEquals(bug.getId(), export.bugs().get(0).id());
        assertEquals("New", export.bugs().get(0).status());
        assertTrue(export.bugs().get(0).details().contains("Seen on two machines"));
        assertTrue(export.bugs().get(0).details().contains("HISTORY"));
        assertTrue(export.exportedBy().contains("Admin"));
    }

    @Test
    void anOfflineExportOpensWithoutTheDatabaseBackend() throws IOException {
        BugView bug = backend.reportBug(draft(null, "Export from the real database"), tester);
        File file = tempDir.resolve("portable.ser").toFile();
        backend.exportOfflineBugs(List.of(bug.getId()), admin, file);

        var export = new FakeBackend().openOfflineExport(file);

        assertEquals("Export from the real database", export.bugs().get(0).title());
    }

    @Test
    void aReportSnapshotIsNotAcceptedAsAnOfflineExport() throws IOException {
        File snapshot = tempDir.resolve("report.ser").toFile();
        backend.saveSnapshot(backend.buildReport(ReportType.BUGS_BY_STATUS, admin), snapshot);

        assertThrows(IOException.class, () -> backend.openOfflineExport(snapshot));
    }

    @Test
    void undoRestoresTheBugAsItWasBeforeTheLastEdit() {
        BugView bug = backend.reportBug(draft(null, "Original title here"), tester);
        backend.updateBug(bug.getId(), draft(null, "Edited title here"), tester);

        BugView restored = backend.undoLastEdit(tester).orElseThrow();

        assertEquals("Original title here", restored.getTitle());
        assertEquals("Original title here", backend.getBug(bug.getId()).getTitle());
        assertTrue(backend.undoLastEdit(tester).isEmpty());
    }

    @Test
    void undoWithNoEditReturnsEmpty() {
        assertTrue(backend.undoLastEdit(admin).isEmpty());
    }
}
