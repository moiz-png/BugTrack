package com.bugtrack.service.impl;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static com.bugtrack.testsupport.Entities.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.dao.AssignmentDao;
import com.bugtrack.dao.AssignmentRequest;
import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.Page;
import com.bugtrack.dao.PageRequest;
import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.event.BugEvent;
import com.bugtrack.event.BugEventPublisher;
import com.bugtrack.event.BugEventType;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.factory.BugDraft;
import com.bugtrack.service.BugDetail;
import com.bugtrack.testsupport.TestAuth;
import com.bugtrack.workflow.LifecycleAction;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** The edge cases of the bug, workflow and comment services that the end-to-end tests do not reach. */
class BugAndWorkflowEdgeCasesTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User developer = user(2, "Ali Raza", Role.DEVELOPER);
    private final User otherDeveloper = user(3, "Bilal Ahmed", Role.DEVELOPER);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);
    private final Project project = project(10, "Desktop", admin);

    private TestAuth auth;
    private BugRepository bugs;
    private ProjectRepository projects;
    private AttachmentRepository attachments;
    private ResolutionRepository resolutions;
    private ActivityLogRepository history;
    private UserRepository users;
    private CommentRepository comments;
    private AssignmentDao assignments;
    private BugEventPublisher events;
    private final List<BugEvent> published = new ArrayList<>();
    private BugServiceImpl bugService;
    private WorkflowServiceImpl workflow;
    private CommentServiceImpl commentService;

    @BeforeEach
    void setUp() {
        auth = new TestAuth().loggedIn(admin, developer, otherDeveloper, tester);
        bugs = mock(BugRepository.class);
        projects = mock(ProjectRepository.class);
        attachments = mock(AttachmentRepository.class);
        resolutions = mock(ResolutionRepository.class);
        history = mock(ActivityLogRepository.class);
        users = mock(UserRepository.class);
        comments = mock(CommentRepository.class);
        assignments = mock(AssignmentDao.class);
        events = new BugEventPublisher();
        events.subscribe(published::add);
        when(bugs.save(any(Bug.class))).thenAnswer(call -> call.getArgument(0));
        when(projects.findById(10)).thenReturn(Optional.of(project));
        when(users.findById(2)).thenReturn(Optional.of(developer));
        when(users.findById(3)).thenReturn(Optional.of(otherDeveloper));
        when(users.findById(4)).thenReturn(Optional.of(tester));
        when(users.findAll()).thenReturn(List.of(admin, developer, otherDeveloper, tester));
        when(comments.save(any(Comment.class))).thenAnswer(call -> call.getArgument(0));
        bugService = new BugServiceImpl(auth, bugs, projects, attachments, resolutions, history, events);
        workflow = new WorkflowServiceImpl(auth, bugs, users, resolutions, comments, assignments, events);
        commentService = new CommentServiceImpl(auth, bugs, comments, users, events);
    }

    private Bug stored(long id, BugStatus status) {
        Bug bug = bug(id, project, tester, developer, status);
        when(bugs.findById(id)).thenReturn(Optional.of(bug));
        return bug;
    }

    private BugDraft draft(String title) {
        return new BugDraft(10, null, "1.0", title, "description", "steps", null, null, null, Severity.MAJOR, null);
    }

    // ===== BugService =====

    @Test
    void reportingIntoAMissingProjectOrModuleIsRefused() {
        assertThrows(NotFoundException.class, () -> bugService.report(4, new BugDraft(99, null, null, "A valid title",
                "d", "s", null, null, null, Severity.MAJOR, null)));
        when(projects.findModuleById(77)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> bugService.report(4, new BugDraft(10, 77L, null, "A valid title",
                "d", "s", null, null, null, Severity.MAJOR, null)));
    }

    @Test
    void reportingWithAModuleOfTheProjectSavesAndPublishes() {
        Module login = withId(new Module("Login"), 3);
        project.addModule(login);
        when(projects.findModuleById(3)).thenReturn(Optional.of(login));

        Bug saved = bugService.report(4, new BugDraft(10, 3L, null, "A valid title", "d", "s", null, null, null,
                Severity.MAJOR, Priority.HIGH));

        assertSame(login, saved.getModule());
        assertEquals(BugEventType.REPORTED, published.get(0).type());
    }

    @Test
    void editingWithNoChangeSavesNothingAndPublishesNothing() {
        Bug bug = stored(7, BugStatus.NEW);
        BugDraft same = new BugDraft(10, null, bug.getAffectedVersion(), bug.getTitle(), bug.getDescription(),
                bug.getStepsToReproduce(), bug.getExpectedResult(), bug.getActualResult(), bug.getEnvironment(),
                bug.getSeverity(), null);

        assertSame(bug, bugService.update(4, 7, same));

        verify(bugs, never()).save(any());
        assertTrue(published.isEmpty());
        assertTrue(bugService.undoLastEdit(4).isEmpty(), "a no-op edit is not undoable");
    }

    @Test
    void editingIntoAMissingProjectOrModuleIsRefused() {
        stored(7, BugStatus.NEW);

        assertThrows(NotFoundException.class, () -> bugService.update(4, 7,
                new BugDraft(99, null, null, "A new valid title", "d", "s", null, null, null, Severity.MAJOR, null)));
        assertThrows(NotFoundException.class, () -> bugService.update(4, 7,
                new BugDraft(10, 55L, null, "A new valid title", "d", "s", null, null, null, Severity.MAJOR, null)));
        assertThrows(NotFoundException.class, () -> bugService.update(4, 999, draft("A new valid title")));
    }

    @Test
    void undoWithNothingToUndoReturnsEmpty() {
        assertTrue(bugService.undoLastEdit(4).isEmpty());
        stored(7, BugStatus.NEW);
        bugService.update(4, 7, draft("Another valid title"));
        bugService.clearUndoHistory(4);
        assertTrue(bugService.undoLastEdit(4).isEmpty(), "logging out forgets the history");
        bugService.clearUndoHistory(99);            // clearing for someone with no history is harmless
    }

    @Test
    void anEditCannotBeUndoneOnceTheBugIsClosedAndIsDroppedFromTheHistory() {
        Bug bug = stored(7, BugStatus.NEW);
        bugService.update(4, 7, draft("Another valid title"));
        bug.setStatus(BugStatus.CLOSED);

        IllegalTransitionException e = assertThrows(IllegalTransitionException.class, () -> bugService.undoLastEdit(4));

        assertEquals("Closed or rejected bugs cannot be edited.", e.getMessage());
        assertTrue(bugService.undoLastEdit(4).isEmpty(), "the stale edit is no longer offered");
    }

    @Test
    void anEditCannotBeUndoneByAUserWhoMayNoLongerEditTheBug() {
        stored(7, BugStatus.NEW);
        bugService.update(4, 7, draft("Another valid title"));
        // later the bug is read back as reported by the Admin, so the tester is not its reporter any more
        when(bugs.findById(7)).thenReturn(Optional.of(bug(7, project, admin, developer, BugStatus.NEW)));

        assertThrows(PermissionDeniedException.class, () -> bugService.undoLastEdit(4));
        assertTrue(bugService.undoLastEdit(4).isEmpty(), "and the edit is not offered again");
    }

    @Test
    void searchingPassesTheCriteriaAndTreatsNullAsEverything() {
        when(bugs.find(any())).thenReturn(List.of());
        Page<Bug> page = new Page<>(List.of(), 0, 0, 10);
        when(bugs.search(any(), any())).thenReturn(page);

        bugService.search(1, null);
        bugService.search(1, BugSearchCriteria.builder().projectId(10L).build());
        Page<Bug> result = bugService.search(1, null, PageRequest.of(0, 10));

        ArgumentCaptor<BugSearchCriteria> captor = ArgumentCaptor.forClass(BugSearchCriteria.class);
        verify(bugs, org.mockito.Mockito.times(2)).find(captor.capture());
        assertNull(captor.getAllValues().get(0).projectId());
        assertEquals(10L, captor.getAllValues().get(1).projectId());
        assertSame(page, result);
    }

    @Test
    void findSimilarWithoutKeywordsDoesNotEvenQueryTheDatabase() {
        assertTrue(bugService.findSimilar(4, 10, "a b").isEmpty());
        assertTrue(bugService.findSimilar(4, 10, null).isEmpty());

        verify(bugs, never()).findOpenByProject(10);
    }

    @Test
    void attachmentsNeedAPathAndGetAContentTypeFromTheirExtension() {
        Bug bug = stored(7, BugStatus.CLOSED);
        when(attachments.findByBug(7)).thenReturn(List.of());
        when(resolutions.findLatestByBug(7)).thenReturn(Optional.empty());

        assertThrows(ValidationException.class, () -> bugService.addAttachment(4, 7, "  "));
        assertThrows(ValidationException.class, () -> bugService.addAttachment(4, 7, null));
        BugDetail detail = bugService.addAttachment(4, 7, "/home/hina/trace.LOG");
        bugService.addAttachment(4, 7, "archive.xyz");
        bugService.addAttachment(4, 7, "noextension");

        ArgumentCaptor<Attachment> saved = ArgumentCaptor.forClass(Attachment.class);
        verify(attachments, org.mockito.Mockito.times(3)).save(saved.capture());
        assertEquals("text/plain", saved.getAllValues().get(0).getFileType());
        assertEquals("application/octet-stream", saved.getAllValues().get(1).getFileType());
        assertEquals("application/octet-stream", saved.getAllValues().get(2).getFileType());
        assertSame(bug, detail.bug());
        assertEquals("trace.LOG", published.get(0).detail());
        assertEquals(BugEventType.ATTACHED, published.get(0).type());
    }

    @Test
    void aBugDetailHasItsLatestFixAndAttachments() {
        Bug bug = stored(7, BugStatus.CLOSED);
        Resolution fix = new Resolution(developer, "cause", "fix", "abc");
        when(resolutions.findLatestByBug(7)).thenReturn(Optional.of(fix));
        when(attachments.findByBug(7)).thenReturn(List.of());

        BugDetail detail = bugService.get(4, 7);

        assertSame(bug, detail.bug());
        assertSame(fix, detail.latestFix().orElseThrow());
        assertThrows(NotFoundException.class, () -> bugService.get(4, 999));
        assertThrows(NotFoundException.class, () -> bugService.history(4, 999));
        when(history.findByBug(7)).thenReturn(List.of());
        assertTrue(bugService.history(4, 7).isEmpty());
    }

    // ===== WorkflowService =====

    @Test
    void assignKeepsTheBugsPriorityWhenNoneIsGiven() {
        Bug bug = stored(7, BugStatus.NEW);
        bug.setPriority(Priority.HIGH);
        bug.setAssignee(null);

        workflow.assign(1, 7, 2, null, null);

        ArgumentCaptor<AssignmentRequest> request = ArgumentCaptor.forClass(AssignmentRequest.class);
        verify(assignments).assign(request.capture());
        assertEquals(Priority.HIGH, request.getValue().priority());
        assertEquals(BugStatus.ASSIGNED, request.getValue().newStatus());
        assertNull(request.getValue().dueDate());
    }

    @Test
    void assignRefusesAnyoneWhoIsNotAnActiveDeveloper() {
        stored(7, BugStatus.NEW);
        when(users.findById(1)).thenReturn(Optional.of(admin));
        otherDeveloper.setActive(false);

        assertEquals("Bugs can only be assigned to active developers.", assertThrows(ValidationException.class,
                () -> workflow.assign(1, 7, 4, Priority.LOW, null)).getMessage());
        assertThrows(ValidationException.class, () -> workflow.assign(1, 7, 3, Priority.LOW, null));
        assertThrows(NotFoundException.class, () -> workflow.assign(1, 7, 99, Priority.LOW, null));
        verify(assignments, never()).assign(any());
    }

    @Test
    void assignRefusesABugThatIsAlreadyInQaAndSaysSo() {
        stored(7, BugStatus.QA_VERIFICATION);

        IllegalTransitionException e = assertThrows(IllegalTransitionException.class,
                () -> workflow.assign(1, 7, 2, Priority.LOW, LocalDate.now()));

        assertEquals("Bug #7 cannot be assigned while it is QA Verification.", e.getMessage());
        verify(assignments, never()).assign(any());
    }

    @Test
    void resolveNeedsBothTextsAndTrimsTheCommitReference() {
        Bug bug = stored(7, BugStatus.IN_PROGRESS);

        assertThrows(ValidationException.class, () -> workflow.resolve(2, 7, " ", "fix", null));
        assertThrows(ValidationException.class, () -> workflow.resolve(2, 7, "cause", null, null));
        assertThrows(ValidationException.class, () -> workflow.resolve(2, 7, "cause", "fix", "x".repeat(101)));
        assertEquals(BugStatus.IN_PROGRESS, bug.getStatus());

        workflow.resolve(2, 7, " cause ", " fix ", "  ");

        ArgumentCaptor<Resolution> fix = ArgumentCaptor.forClass(Resolution.class);
        verify(resolutions).save(fix.capture());
        assertEquals("cause", fix.getValue().getRootCause());
        assertEquals("fix", fix.getValue().getFixDescription());
        assertNull(fix.getValue().getCommitRef(), "a blank reference is stored as nothing");
        assertEquals(BugStatus.QA_VERIFICATION, bug.getStatus());
    }

    @Test
    void reopenNeedsAReasonAndSavesNothingWithout() {
        stored(7, BugStatus.QA_VERIFICATION);

        assertThrows(ValidationException.class, () -> workflow.reopen(4, 7, "  "));

        verify(bugs, never()).save(any());
        verify(comments, never()).save(any());
    }

    @Test
    void reopenAddsTheReasonAsACommentByTheTester() {
        stored(7, BugStatus.QA_VERIFICATION);

        workflow.reopen(4, 7, "  still crashes  ");

        ArgumentCaptor<Comment> comment = ArgumentCaptor.forClass(Comment.class);
        verify(comments).save(comment.capture());
        assertEquals("Reopened: still crashes", comment.getValue().getBody());
        assertSame(tester, comment.getValue().getAuthor());
        assertEquals("still crashes", published.get(0).detail());
    }

    @Test
    void rejectNeedsAReason() {
        stored(7, BugStatus.NEW);

        assertThrows(ValidationException.class, () -> workflow.reject(1, 7, null));
        verify(bugs, never()).save(any());
    }

    @Test
    void bulkOperationsNeedASelection() {
        assertEquals("Select at least one bug.",
                assertThrows(ValidationException.class, () -> workflow.bulkAssign(1, List.of(), 2)).getMessage());
        assertThrows(ValidationException.class, () -> workflow.bulkAssign(1, null, 2));
        assertThrows(ValidationException.class, () -> workflow.bulkClose(1, List.of()));
    }

    @Test
    void bulkAssignChecksTheDeveloperAndEveryBugBeforeTouchingTheDatabase() {
        stored(7, BugStatus.NEW);
        stored(8, BugStatus.CLOSED);

        assertThrows(ValidationException.class, () -> workflow.bulkAssign(1, List.of(7L), 4));
        assertThrows(NotFoundException.class, () -> workflow.bulkAssign(1, List.of(7L, 999L), 2));
        assertThrows(IllegalTransitionException.class, () -> workflow.bulkAssign(1, List.of(7L, 8L), 2));

        verify(assignments, never()).assignAll(any());
    }

    @Test
    void bulkAssignHandsEveryRequestToTheDaoOnceAndIgnoresDuplicates() {
        Bug first = stored(7, BugStatus.NEW);
        first.setAssignee(null);
        Bug second = stored(8, BugStatus.REOPENED);
        first.setDueDate(LocalDate.of(2026, 12, 20));

        int assigned = workflow.bulkAssign(1, List.of(7L, 8L, 7L), 2);

        assertEquals(2, assigned);
        ArgumentCaptor<List<AssignmentRequest>> requests = ArgumentCaptor.forClass(List.class);
        verify(assignments).assignAll(requests.capture());
        assertEquals(2, requests.getValue().size());
        assertEquals(LocalDate.of(2026, 12, 20), requests.getValue().get(0).dueDate(), "keeps each bug's due date");
        assertEquals(BugStatus.ASSIGNED, requests.getValue().get(1).newStatus());
        assertEquals(2, published.size());
        assertTrue(published.stream().allMatch(e -> e.historyRecorded() && e.notificationRecorded()));
        assertSame(second, published.get(1).bug());
    }

    @Test
    void bulkCloseNamesTheBugThatIsNotWaitingForQa() {
        stored(7, BugStatus.QA_VERIFICATION);
        stored(8, BugStatus.IN_PROGRESS);

        IllegalTransitionException e = assertThrows(IllegalTransitionException.class,
                () -> workflow.bulkClose(1, List.of(7L, 8L)));

        assertEquals("Nothing was closed: bug #8 is In Progress, not waiting in QA Verification.", e.getMessage());
        verify(assignments, never()).bulkUpdateStatus(any(), any(), any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void bulkCloseTellsTheListenersTheHistoryIsAlreadySavedButTheNotificationIsNot() {
        stored(7, BugStatus.QA_VERIFICATION);

        assertEquals(1, workflow.bulkClose(1, List.of(7L, 7L)));

        verify(assignments).bulkUpdateStatus(List.of(7L), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, 1);
        assertTrue(published.get(0).historyRecorded());
        assertEquals(false, published.get(0).notificationRecorded());
    }

    @Test
    void availableActionsCombineTheStatusWithTheRole() {
        stored(7, BugStatus.ASSIGNED);
        stored(8, BugStatus.QA_VERIFICATION);
        stored(9, BugStatus.CLOSED);

        assertEquals(EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.START_WORK), workflow.availableActions(1, 7));
        assertEquals(EnumSet.of(LifecycleAction.START_WORK), workflow.availableActions(2, 7));
        assertTrue(workflow.availableActions(3, 7).isEmpty());
        assertEquals(EnumSet.of(LifecycleAction.VERIFY, LifecycleAction.REOPEN), workflow.availableActions(4, 8));
        assertTrue(workflow.availableActions(1, 9).isEmpty(), "a closed bug allows nothing, even for the Admin");
        assertThrows(NotFoundException.class, () -> workflow.availableActions(1, 999));
    }

    @Test
    void theConstructorsRequireTheirCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new BugServiceImpl(null, bugs, projects, attachments,
                resolutions, history, events));
        assertThrows(IllegalArgumentException.class, () -> new BugServiceImpl(auth, bugs, projects, attachments,
                resolutions, history, null));
        assertThrows(IllegalArgumentException.class, () -> new WorkflowServiceImpl(auth, bugs, users, resolutions,
                comments, null, events));
        assertThrows(IllegalArgumentException.class, () -> new CommentServiceImpl(auth, bugs, comments, users, null));
        assertNotNull(workflow);
    }

    // ===== CommentService =====

    @Test
    void aCommentCannotBeEmptyOrTooLong() {
        stored(7, BugStatus.NEW);

        assertEquals("A comment cannot be empty.", assertThrows(ValidationException.class,
                () -> commentService.add(4, 7, null, "   ")).getMessage());
        assertThrows(ValidationException.class, () -> commentService.add(4, 7, null, null));
        assertEquals("A comment must be at most 2000 characters.", assertThrows(ValidationException.class,
                () -> commentService.add(4, 7, null, "x".repeat(2001))).getMessage());
        verify(comments, never()).save(any());
    }

    @Test
    void aReplyNeedsAnExistingParentOnTheSameBug() {
        Bug bug = stored(7, BugStatus.NEW);
        Bug other = bug(8, project, tester, BugStatus.NEW);
        Comment onOther = withId(new Comment(tester, "elsewhere"), 31);
        onOther.setBug(other);
        Comment onThis = withId(new Comment(tester, "here"), 32);
        onThis.setBug(bug);
        when(comments.findById(30)).thenReturn(Optional.empty());
        when(comments.findById(31)).thenReturn(Optional.of(onOther));
        when(comments.findById(32)).thenReturn(Optional.of(onThis));

        assertEquals("The comment you replied to no longer exists.", assertThrows(NotFoundException.class,
                () -> commentService.add(4, 7, 30L, "reply")).getMessage());
        assertEquals("The comment you replied to is on a different bug.", assertThrows(ValidationException.class,
                () -> commentService.add(4, 7, 31L, "reply")).getMessage());
        Comment reply = commentService.add(2, 7, 32L, "  a reply  ");

        assertSame(onThis, reply.getParent());
        assertEquals("a reply", reply.getBody());
    }

    @Test
    void aMentionOfADeactivatedUserNotifiesNobodyAndOneOfTheAuthorIsIgnored() {
        stored(7, BugStatus.NEW);
        otherDeveloper.setActive(false);

        commentService.add(2, 7, null, "thanks @Bilal and @Ali, and @Hina");

        List<BugEventType> types = published.stream().map(BugEvent::type).toList();
        assertEquals(List.of(BugEventType.COMMENTED, BugEventType.MENTIONED), types);
        assertSame(tester, published.get(1).target(), "only Hina: Bilal is inactive and Ali wrote it");
    }

    @Test
    void listingCommentsNeedsAnExistingBug() {
        stored(7, BugStatus.NEW);
        when(comments.findByBug(7)).thenReturn(List.of());

        assertTrue(commentService.list(4, 7).isEmpty());
        assertThrows(NotFoundException.class, () -> commentService.list(4, 999));
    }
}
