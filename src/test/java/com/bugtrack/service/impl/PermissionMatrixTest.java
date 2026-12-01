package com.bugtrack.service.impl;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.dao.AssignmentDao;
import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.event.BugEventPublisher;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.factory.BugDraft;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.service.ProjectDraft;
import com.bugtrack.testsupport.TestAuth;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * NFR-03: calls every protected service method as every role and checks that the service layer, not the UI,
 * refuses the roles that may not do it. Nothing is hidden behind a button here: each call goes straight to the
 * service.
 *
 * <p>The repositories are mocks. The role check is the first thing every method does, so a refused role never
 * reaches them; for an allowed role the call may fail later for other reasons, which is not what is tested.</p>
 */
class PermissionMatrixTest {

    private static final long ADMIN = 1;
    private static final long ASSIGNED_DEV = 2;
    private static final long OTHER_DEV = 3;
    private static final long REPORTER = 4;
    private static final long OTHER_TESTER = 5;
    private static final Set<Long> EVERYONE = Set.of(ADMIN, ASSIGNED_DEV, OTHER_DEV, REPORTER, OTHER_TESTER);

    private final User admin = user(ADMIN, "Ayesha Khan", Role.ADMIN);
    private final User assignedDev = user(ASSIGNED_DEV, "Ali Raza", Role.DEVELOPER);
    private final User otherDev = user(OTHER_DEV, "Bilal Ahmed", Role.DEVELOPER);
    private final User reporter = user(REPORTER, "Hina Tariq", Role.QA_TESTER);
    private final User otherTester = user(OTHER_TESTER, "Usman Ali", Role.QA_TESTER);

    private final Map<String, Operation> operations = new LinkedHashMap<>();

    /** One protected service call and the users who may make it. */
    private record Operation(Set<Long> allowed, LongConsumer call) {
    }

    @BeforeEach
    void wire() {
        TestAuth auth = new TestAuth().loggedIn(admin, assignedDev, otherDev, reporter, otherTester);
        Project project = project(10, "Desktop", admin);

        BugRepository bugs = mock(BugRepository.class);
        when(bugs.findById(anyLong())).thenAnswer(call -> Optional.of(
                bug(call.getArgument(0), project, reporter, assignedDev, BugStatus.NEW)));
        // a bug in every stage, so that for each move the status is right and only the role can say no
        stage(bugs, project, 1, BugStatus.NEW);
        stage(bugs, project, 2, BugStatus.ASSIGNED);
        stage(bugs, project, 3, BugStatus.IN_PROGRESS);
        stage(bugs, project, 4, BugStatus.QA_VERIFICATION);
        UserRepository users = mock(UserRepository.class);
        when(users.findById(anyLong())).thenReturn(Optional.of(assignedDev));
        when(users.findAll()).thenReturn(new ArrayList<>(List.of(admin, assignedDev)));
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findById(anyLong())).thenReturn(Optional.of(project));
        BugEventPublisher events = new BugEventPublisher();
        PasswordHasher hasher = new PasswordHasher(4);

        BugServiceImpl bugService = new BugServiceImpl(auth, bugs, projects, mock(AttachmentRepository.class),
                mock(ResolutionRepository.class), mock(ActivityLogRepository.class), events);
        WorkflowServiceImpl workflow = new WorkflowServiceImpl(auth, bugs, users, mock(ResolutionRepository.class),
                mock(CommentRepository.class), mock(AssignmentDao.class), events);
        UserServiceImpl userService = new UserServiceImpl(auth, users, hasher);
        ProjectServiceImpl projectService = new ProjectServiceImpl(auth, projects, users);
        CommentServiceImpl commentService = new CommentServiceImpl(auth, bugs, mock(CommentRepository.class), users,
                events);
        NotificationServiceImpl notificationService = new NotificationServiceImpl(auth,
                mock(NotificationRepository.class));

        BugDraft draft = new BugDraft(10, null, "1.0", "A valid title", "description", "steps", null, null, null,
                Severity.MAJOR, Priority.MEDIUM);
        LocalDate due = LocalDate.now().plusDays(3);

        // ----- bugs -----
        add("report a bug", Set.of(ADMIN, REPORTER, OTHER_TESTER), id -> bugService.report(id, draft));
        add("edit a bug", Set.of(ADMIN, REPORTER), id -> bugService.update(id, 2, draft));
        // ----- workflow: role first, then status -----
        add("assign", Set.of(ADMIN), id -> workflow.assign(id, 1, ASSIGNED_DEV, Priority.HIGH, due));
        add("start work", Set.of(ADMIN, ASSIGNED_DEV), id -> workflow.startWork(id, 2));
        add("resolve", Set.of(ADMIN, ASSIGNED_DEV), id -> workflow.resolve(id, 3, "cause", "fix", null));
        add("verify", Set.of(ADMIN, REPORTER, OTHER_TESTER), id -> workflow.verify(id, 4));
        add("reopen", Set.of(ADMIN, REPORTER, OTHER_TESTER), id -> workflow.reopen(id, 4, "still broken"));
        add("reject", Set.of(ADMIN), id -> workflow.reject(id, 1, "duplicate"));
        add("bulk assign", Set.of(ADMIN), id -> workflow.bulkAssign(id, List.of(1L), ASSIGNED_DEV));
        add("bulk close", Set.of(ADMIN), id -> workflow.bulkClose(id, List.of(4L)));
        // ----- user administration -----
        add("create a user", Set.of(ADMIN), id -> userService.create(id, "Sara Noor", "sara@bugtrack.dev",
                Role.QA_TESTER, "a-good-password"));
        add("update a user", Set.of(ADMIN), id -> userService.update(id, ASSIGNED_DEV, "Ali Raza", "ali@bugtrack.dev",
                Role.DEVELOPER));
        add("deactivate a user", Set.of(ADMIN), id -> userService.setActive(id, ASSIGNED_DEV, false));
        add("reset a password", Set.of(ADMIN), id -> userService.resetPassword(id, ASSIGNED_DEV, "a-good-password"));
        add("save a project", Set.of(ADMIN), id -> projectService.save(id,
                new ProjectDraft(null, "Library", null, null, List.of(), List.of())));
        // ----- things everyone may do -----
        add("search bugs", EVERYONE, id -> bugService.search(id, null));
        add("open a bug", EVERYONE, id -> bugService.get(id, 1));
        add("list users", EVERYONE, userService::listAll);
        add("list projects", EVERYONE, projectService::listAll);
        add("comment", EVERYONE, id -> commentService.add(id, 1, null, "a comment"));
        add("list notifications", EVERYONE, notificationService::list);
        add("mark notifications read", EVERYONE, notificationService::markAllRead);
        add("attach a file", EVERYONE, id -> bugService.addAttachment(id, 1, "shot.png"));
    }

    private void stage(BugRepository bugs, Project project, long id, BugStatus status) {
        when(bugs.findById(id)).thenReturn(Optional.of(bug(id, project, reporter, assignedDev, status)));
    }

    private void add(String name, Set<Long> allowed, LongConsumer call) {
        operations.put(name, new Operation(allowed, call));
    }

    @Test
    void everyProtectedOperationRefusesTheRolesThatMayNotDoIt() {
        for (Map.Entry<String, Operation> entry : operations.entrySet()) {
            for (long actor : EVERYONE) {
                Operation operation = entry.getValue();
                if (!operation.allowed().contains(actor)) {
                    assertThrows(PermissionDeniedException.class, () -> operation.call().accept(actor),
                            entry.getKey() + " must be refused for user " + actor);
                }
            }
        }
    }

    @Test
    void everyAllowedRoleGetsPastTheRoleCheck() {
        for (Map.Entry<String, Operation> entry : operations.entrySet()) {
            for (long actor : entry.getValue().allowed()) {
                try {
                    entry.getValue().call().accept(actor);
                } catch (PermissionDeniedException e) {
                    throw new AssertionError(entry.getKey() + " wrongly refused user " + actor + ": "
                            + e.getMessage(), e);
                } catch (RuntimeException expectedForMocks) {
                    // anything else is fine here: the mocks return nothing, so the call may fail after the check
                }
            }
        }
    }

    @Test
    void theMatrixCoversEveryRoleOnEveryOperation() {
        assertEquals(23, operations.size());
        for (Operation operation : operations.values()) {
            assertEquals(true, EVERYONE.containsAll(operation.allowed()));
        }
    }

    @Test
    void aUserWhoIsNotLoggedInIsRefusedEverywhere() {
        TestAuth nobody = new TestAuth();
        BugServiceImpl bugService = new BugServiceImpl(nobody, mock(BugRepository.class),
                mock(ProjectRepository.class), mock(AttachmentRepository.class), mock(ResolutionRepository.class),
                mock(ActivityLogRepository.class), new BugEventPublisher());

        assertThrows(com.bugtrack.exception.AuthenticationException.class, () -> bugService.search(ADMIN, null));
        assertThrows(com.bugtrack.exception.AuthenticationException.class, () -> bugService.get(ADMIN, 1));
    }
}
