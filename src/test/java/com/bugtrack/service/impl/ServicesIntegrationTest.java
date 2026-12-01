package com.bugtrack.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Notification;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.factory.BugDraft;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.service.BugDetail;
import com.bugtrack.service.ProjectDraft;
import com.bugtrack.snapshot.SettingsStore;
import com.bugtrack.testsupport.DatabaseTestBase;
import com.bugtrack.workflow.LifecycleAction;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every layer together on the seed database: real repositories, the JDBC DAO, the event listeners and the services.
 * Seed users: 1 Ayesha (Admin), 2 Ali and 3 Bilal (developers), 4 Hina and 5 Usman (QA); every password is
 * "password".
 */
class ServicesIntegrationTest extends DatabaseTestBase {

    private static final long ADMIN = 1;
    private static final long ALI = 2;
    private static final long BILAL = 3;
    private static final long HINA = 4;
    private static final long USMAN = 5;

    @TempDir
    Path tempDir;

    private ServiceContainer services;

    @BeforeEach
    void wire() {
        services = ServiceContainer.create(sessionFactory, connections, new SettingsStore(tempDir),
                new PasswordHasher(4));
        for (String email : new String[] {"admin", "dev", "bilal", "qa", "usman"}) {
            services.auth().login(email + "@bugtrack.dev", "password");
        }
    }

    private BugDraft draft(String title) {
        return new BugDraft(1, 1L, "0.1.0", title, "Something is wrong with it", "1. Open it. 2. Look.",
                "It works", "It does not", "Windows 11", Severity.MAJOR, Priority.HIGH);
    }

    private Bug reportAndAssign(String title, long developer) {
        Bug bug = services.bugs().report(HINA, draft(title));
        return services.workflow().assign(ADMIN, bug.getId(), developer, Priority.HIGH, LocalDate.now().plusDays(5));
    }

    private List<String> historyActions(long bugId) {
        return services.bugs().history(ADMIN, bugId).stream().map(ActivityLog::getAction).toList();
    }

    private List<Notification> notificationsOf(long userId) {
        return services.notifications().list(userId);
    }

    // ----- login (FR-01, FR-02) -----

    @Test
    void theSeedAccountsLogInWithTheirPassword() {
        User admin = services.auth().login("ADMIN@bugtrack.dev", "password");

        assertEquals(Role.ADMIN, admin.getRole());
        assertThrows(AuthenticationException.class, () -> services.auth().login("admin@bugtrack.dev", "wrong"));
    }

    // ----- reporting (FR-09 to FR-11, FR-26) -----

    @Test
    void reportingCreatesANewBugAndNotifiesTheAdmin() {
        long unreadBefore = services.notifications().countUnread(ADMIN);

        Bug bug = services.bugs().report(HINA, draft("Search box ignores the Enter key"));

        assertNotNull(bug.getId());
        assertEquals(BugStatus.NEW, bug.getStatus());
        assertEquals(unreadBefore + 1, services.notifications().countUnread(ADMIN));
        assertEquals("New bug #" + bug.getId() + " needs triage: Search box ignores the Enter key",
                notificationsOf(ADMIN).get(0).getMessage());
        assertEquals(List.of("REPORTED"), historyActions(bug.getId()));
    }

    @Test
    void aReporterIsNotNotifiedAboutTheirOwnReport() {
        long before = services.notifications().countUnread(HINA);

        services.bugs().report(HINA, draft("Search box ignores the Enter key"));

        assertEquals(before, services.notifications().countUnread(HINA));
    }

    @Test
    void aDeveloperCannotReportBugs() {
        assertThrows(PermissionDeniedException.class, () -> services.bugs().report(ALI, draft("A valid title")));
    }

    @Test
    void anInvalidReportIsRefusedAndSavesNothing() {
        long before = services.bugs().search(ADMIN, BugSearchCriteria.all()).size();

        assertThrows(ValidationException.class, () -> services.bugs().report(HINA, draft("Bug")));

        assertEquals(before, services.bugs().search(ADMIN, BugSearchCriteria.all()).size());
    }

    @Test
    void similarOpenBugsAreSuggestedWhileTyping() {
        List<Bug> similar = services.bugs().findSimilar(HINA, 1, "Login button disabled");

        assertEquals(List.of(1L), similar.stream().map(Bug::getId).toList());
        assertTrue(services.bugs().findSimilar(HINA, 1, "zzz yyy").isEmpty());
    }

    // ----- the whole lifecycle (FR-15 to FR-24, FR-26, FR-28) -----

    @Test
    void aBugTravelsFromNewToClosedAndEverythingIsRecorded() {
        Bug bug = services.bugs().report(HINA, draft("Export dialog freezes on large reports"));
        long id = bug.getId();

        Bug assigned = services.workflow().assign(ADMIN, id, ALI, Priority.CRITICAL, LocalDate.now().plusDays(3));
        assertEquals(BugStatus.ASSIGNED, assigned.getStatus());
        assertEquals("Ali Raza", assigned.getAssignee().getName());
        assertEquals(Priority.CRITICAL, assigned.getPriority());

        assertEquals(BugStatus.IN_PROGRESS, services.workflow().startWork(ALI, id).getStatus());
        Bug resolved = services.workflow().resolve(ALI, id, "Unbounded loop", "Added a limit", "abc1234");
        assertEquals(BugStatus.QA_VERIFICATION, resolved.getStatus(), "Resolved, then QA Verification automatically");
        Bug closed = services.workflow().verify(HINA, id);
        assertEquals(BugStatus.CLOSED, closed.getStatus());
        assertEquals(0, closed.getReopenCount());

        // history: reported, assigned (DAO), status changes
        assertEquals(List.of("REPORTED", "ASSIGNED", "STATUS_CHANGED", "STATUS_CHANGED", "STATUS_CHANGED",
                "STATUS_CHANGED", "STATUS_CHANGED"), historyActions(id));
        BugDetail detail = services.bugs().get(ADMIN, id);
        assertEquals("abc1234", detail.latestFix().orElseThrow().getCommitRef());
        assertEquals("Ali Raza", detail.latestFix().orElseThrow().getResolvedBy().getName());
    }

    @Test
    void anAssignmentIsSavedOnceNotTwiceByTheDaoAndTheListeners() {
        Bug bug = reportAndAssign("Dashboard chart shows stale numbers", ALI);

        long assignedMessages = notificationsOf(ALI).stream()
                .filter(n -> n.getMessage().startsWith("You have been assigned bug #" + bug.getId() + ":")).count();
        assertEquals(1, assignedMessages, "one notification, written by the DAO transaction");
        assertEquals(1, historyActions(bug.getId()).stream().filter("ASSIGNED"::equals).count());
    }

    @Test
    void theRightPeopleAreNotifiedAtEachStep() {
        Bug bug = reportAndAssign("Dashboard chart shows stale numbers", ALI);
        long id = bug.getId();
        long hinaBefore = services.notifications().countUnread(HINA);

        services.workflow().startWork(ALI, id);
        services.workflow().resolve(ALI, id, "cause", "fix", null);

        assertEquals(hinaBefore + 1, services.notifications().countUnread(HINA));
        assertEquals("Bug #" + id + " has a fix waiting for your verification.",
                notificationsOf(HINA).get(0).getMessage());

        long aliBefore = services.notifications().countUnread(ALI);
        services.workflow().verify(HINA, id);
        assertEquals(aliBefore + 1, services.notifications().countUnread(ALI));
        assertEquals("Bug #" + id + " was verified and closed by Hina Tariq.",
                notificationsOf(ALI).get(0).getMessage());
    }

    @Test
    void reopeningSendsTheBugBackWithTheReasonKeptInHistoryAndAsAComment() {
        Bug bug = reportAndAssign("Dashboard chart shows stale numbers", ALI);
        long id = bug.getId();
        services.workflow().startWork(ALI, id);
        services.workflow().resolve(ALI, id, "cause", "fix", null);

        Bug reopened = services.workflow().reopen(HINA, id, "Still stale after refresh");

        assertEquals(BugStatus.REOPENED, reopened.getStatus());
        assertEquals(1, reopened.getReopenCount());
        assertTrue(historyActions(id).contains("REOPEN_REASON"));
        List<Comment> comments = services.comments().list(ADMIN, id);
        assertEquals("Reopened: Still stale after refresh", comments.get(comments.size() - 1).getBody());
        assertEquals("Bug #" + id + " was reopened: Still stale after refresh",
                notificationsOf(ALI).get(0).getMessage());

        // the developer fixes it again and QA closes it
        services.workflow().startWork(ALI, id);
        services.workflow().resolve(ALI, id, "cause 2", "fix 2", "def5678");
        assertEquals(BugStatus.CLOSED, services.workflow().verify(HINA, id).getStatus());
        assertEquals(2, services.bugs().get(ADMIN, id).bug().getReopenCount() + 1);
        assertEquals("def5678", services.bugs().get(ADMIN, id).latestFix().orElseThrow().getCommitRef());
    }

    @Test
    void rejectingANewBugNotifiesTheReporterWithTheReason() {
        long id = services.bugs().report(HINA, draft("Typo in the footer text")).getId();

        Bug rejected = services.workflow().reject(ADMIN, id, "Duplicate of #6");

        assertEquals(BugStatus.REJECTED, rejected.getStatus());
        assertEquals("Bug #" + id + " was rejected: Duplicate of #6", notificationsOf(HINA).get(0).getMessage());
        assertTrue(historyActions(id).contains("REJECT_REASON"));
    }

    @Test
    void illegalMovesAreRefusedAndChangeNothing() {
        long id = services.bugs().report(HINA, draft("Typo in the footer text")).getId();

        assertThrows(IllegalTransitionException.class, () -> services.workflow().verify(ADMIN, id));
        assertThrows(IllegalTransitionException.class, () -> services.workflow().startWork(ADMIN, id));

        assertEquals(BugStatus.NEW, services.bugs().get(ADMIN, id).bug().getStatus());
        assertEquals(List.of("REPORTED"), historyActions(id), "refused moves leave no history");
    }

    @Test
    void aDeveloperCanOnlyWorkOnTheirOwnBugs() {
        Bug bug = reportAndAssign("Dashboard chart shows stale numbers", ALI);

        assertThrows(PermissionDeniedException.class, () -> services.workflow().startWork(BILAL, bug.getId()));
        assertEquals(BugStatus.ASSIGNED, services.bugs().get(ADMIN, bug.getId()).bug().getStatus());
    }

    @Test
    void availableActionsFollowStatusAndRole() {
        Bug bug = reportAndAssign("Dashboard chart shows stale numbers", ALI);
        long id = bug.getId();

        assertEquals(EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.START_WORK),
                services.workflow().availableActions(ADMIN, id));
        assertEquals(EnumSet.of(LifecycleAction.START_WORK), services.workflow().availableActions(ALI, id));
        assertTrue(services.workflow().availableActions(BILAL, id).isEmpty());
        assertTrue(services.workflow().availableActions(HINA, id).isEmpty());
    }

    // ----- several bugs at once (FR-21) -----

    @Test
    void bulkAssignAssignsEveryBugInOneTransaction() {
        long a = services.bugs().report(HINA, draft("First new bug to triage")).getId();
        long b = services.bugs().report(USMAN, draft("Second new bug to triage")).getId();

        int assigned = services.workflow().bulkAssign(ADMIN, List.of(a, b), BILAL);

        assertEquals(2, assigned);
        assertEquals("Bilal Ahmed", services.bugs().get(ADMIN, a).bug().getAssignee().getName());
        assertEquals(BugStatus.ASSIGNED, services.bugs().get(ADMIN, b).bug().getStatus());
        assertEquals(2, notificationsOf(BILAL).stream().filter(n -> n.getMessage().startsWith("You have been assigned")
                && (n.getBug().getId() == a || n.getBug().getId() == b)).count());
    }

    @Test
    void bulkAssignIsAllOrNothing() {
        long fresh = services.bugs().report(HINA, draft("A bug that is fine to assign")).getId();

        // bug 4 is waiting in QA Verification, so it cannot be assigned
        IllegalTransitionException e = assertThrows(IllegalTransitionException.class,
                () -> services.workflow().bulkAssign(ADMIN, List.of(fresh, 4L), BILAL));

        assertEquals("Bug #4 cannot be assigned while it is QA Verification.", e.getMessage());
        assertEquals(BugStatus.NEW, services.bugs().get(ADMIN, fresh).bug().getStatus());
    }

    @Test
    void bulkCloseClosesEveryVerifiedBugAndNotifiesTheDevelopers() {
        long aliBefore = services.notifications().countUnread(ALI);

        int closed = services.workflow().bulkClose(ADMIN, List.of(4L, 10L));

        assertEquals(2, closed);
        assertEquals(BugStatus.CLOSED, services.bugs().get(ADMIN, 4).bug().getStatus());
        assertEquals(BugStatus.CLOSED, services.bugs().get(ADMIN, 10).bug().getStatus());
        assertEquals(aliBefore + 1, services.notifications().countUnread(ALI), "bug 4 is Ali's");
        assertEquals(1, historyActions(4).stream().filter(a -> a.equals("STATUS_CHANGED")).count() - 1,
                "the seed already had one status change; the bulk close added exactly one, not two");
    }

    @Test
    void bulkCloseCancelsEverythingIfOneBugIsNotWaitingForQa() {
        IllegalTransitionException e = assertThrows(IllegalTransitionException.class,
                () -> services.workflow().bulkClose(ADMIN, List.of(4L, 1L)));

        assertTrue(e.getMessage().startsWith("Nothing was closed"), e.getMessage());
        assertEquals(BugStatus.QA_VERIFICATION, services.bugs().get(ADMIN, 4).bug().getStatus());
    }

    // ----- editing and undo (FR-14, FR-37) -----

    @Test
    void aReporterCanEditTheirBugAndUndoItAndTheHistoryShowsBoth() {
        long id = services.bugs().report(HINA, draft("Original title of the bug")).getId();
        BugDraft edited = new BugDraft(1, 1L, "0.1.0", "A clearer title for the bug", "Something is wrong with it",
                "1. Open it. 2. Look.", "It works", "It does not", "Windows 11", Severity.CRITICAL, Priority.LOW);

        Bug updated = services.bugs().update(HINA, id, edited);

        assertEquals("A clearer title for the bug", updated.getTitle());
        assertEquals(Severity.CRITICAL, updated.getSeverity());
        assertEquals(Priority.HIGH, updated.getPriority(), "a QA tester's priority is only a suggestion (FR-12)");

        Optional<Bug> restored = services.bugs().undoLastEdit(HINA);

        assertEquals("Original title of the bug", restored.orElseThrow().getTitle());
        assertEquals(Severity.MAJOR, restored.orElseThrow().getSeverity());
        assertEquals(List.of("REPORTED", "EDITED", "EDIT_UNDONE"), historyActions(id));
        assertTrue(services.bugs().undoLastEdit(HINA).isEmpty(), "nothing more to undo");
    }

    @Test
    void anotherTesterCannotEditSomeoneElsesBug() {
        long id = services.bugs().report(HINA, draft("Original title of the bug")).getId();

        assertThrows(PermissionDeniedException.class, () -> services.bugs().update(USMAN, id, draft("Hijacked title")));
    }

    @Test
    void aClosedBugCannotBeEdited() {
        assertThrows(IllegalTransitionException.class, () -> services.bugs().update(ADMIN, 5, draft("Cannot change this")));
    }

    // ----- comments and mentions (FR-25, FR-26) -----

    @Test
    void aReplyWithAMentionNotifiesTheMentionedUserAndTheReporterButNotTheAuthor() {
        List<Comment> existing = services.comments().list(ADMIN, 2);
        long first = existing.get(0).getId();
        long bilalBefore = services.notifications().countUnread(BILAL);
        long hinaBefore = services.notifications().countUnread(HINA);
        long aliBefore = services.notifications().countUnread(ALI);

        Comment reply = services.comments().add(ALI, 2, first, "Fixed in the next build, thanks @Bilal for the review");

        assertEquals(first, reply.getParent().getId());
        assertEquals(bilalBefore + 1, services.notifications().countUnread(BILAL), "mentioned");
        assertEquals(hinaBefore + 1, services.notifications().countUnread(HINA), "the reporter");
        assertEquals(aliBefore, services.notifications().countUnread(ALI), "not the author");
        assertEquals(3, services.comments().list(ADMIN, 2).size());
    }

    // ----- attachments and history -----

    @Test
    void anAttachmentIsListedOnTheBugAndLoggedInTheHistory() {
        BugDetail detail = services.bugs().addAttachment(USMAN, 1, "C:\\Users\\usman\\Pictures\\crash.png");

        assertEquals(1, detail.attachments().size());
        assertEquals("image/png", detail.attachments().get(0).getFileType());
        assertEquals(List.of("ATTACHMENT_ADDED"), historyActions(1));
    }

    // ----- user administration (FR-02, FR-04, FR-05) -----

    @Test
    void anAdminCreatesAUserWhoCanThenLogIn() {
        User created = services.users().create(ADMIN, "Sara Noor", "Sara@Bugtrack.dev", Role.QA_TESTER,
                "a-new-password");

        assertEquals("sara@bugtrack.dev", created.getEmail());
        assertNotNull(services.auth().login("sara@bugtrack.dev", "a-new-password"));
    }

    @Test
    void resettingAPasswordLogsTheUserOutAndTheNewPasswordWorks() {
        services.users().resetPassword(ADMIN, BILAL, "brand-new-password");

        assertFalse(services.auth().isLoggedIn(BILAL));
        assertThrows(AuthenticationException.class, () -> services.auth().login("bilal@bugtrack.dev", "password"));
        assertNotNull(services.auth().login("bilal@bugtrack.dev", "brand-new-password"));
    }

    @Test
    void aDeactivatedUserCannotLogInAndLosesTheirSession() {
        services.users().setActive(ADMIN, USMAN, false);

        assertFalse(services.auth().isLoggedIn(USMAN));
        assertThrows(AuthenticationException.class, () -> services.auth().login("usman@bugtrack.dev", "password"));
        assertThrows(AuthenticationException.class, () -> services.bugs().search(USMAN, BugSearchCriteria.all()));
    }

    @Test
    void theLastAdminCannotBeDeactivatedOrDemoted() {
        assertThrows(ValidationException.class, () -> services.users().setActive(ADMIN, ADMIN, false));
        assertThrows(ValidationException.class,
                () -> services.users().update(ADMIN, ADMIN, "Ayesha Khan", "admin@bugtrack.dev", Role.DEVELOPER));
    }

    @Test
    void afterLogoutNothingWorksUntilTheUserLogsInAgain() {
        services.auth().logout(HINA);

        assertThrows(AuthenticationException.class, () -> services.bugs().report(HINA, draft("A valid title")));
        services.auth().login("qa@bugtrack.dev", "password");
        assertNotNull(services.bugs().report(HINA, draft("A valid title")));
    }

    // ----- projects (FR-06 to FR-08) -----

    @Test
    void anAdminAddsAModuleAndAMemberToAProject() {
        Project project = services.projects().get(ADMIN, 2);
        ProjectDraft draft = new ProjectDraft(2L, project.getName(), "Updated description", "2.4.0",
                List.of("Enrollment", "Fees", "Timetable", "Library"), List.of(1L, 2L, 4L, 3L));

        Project saved = services.projects().save(ADMIN, draft);

        assertEquals(4, saved.getModules().size());
        assertEquals(4, saved.getMembers().size());
        assertEquals("2.4.0", services.projects().get(HINA, 2).getVersion());
    }

    @Test
    void aNewProjectCanBeCreated() {
        Project saved = services.projects().save(ADMIN, new ProjectDraft(null, "Library App", "Book lending", "1.0",
                List.of("Catalog", "Loans"), List.of(1L, 2L)));

        assertNotNull(saved.getId());
        assertEquals(3, services.projects().listAll(HINA).size());
    }

    // ----- dashboards -----

    @Test
    void everyBugChangeTellsTheDashboards() {
        long before = services.dashboard().version();

        services.bugs().report(HINA, draft("Something that changes the numbers"));
        services.workflow().reject(ADMIN, 11, "not a bug");

        assertEquals(before + 2, services.dashboard().version());
    }
}
