package com.bugtrack.security;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.workflow.LifecycleAction;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The permission matrix of the proposal, checked for every role and every action. */
class PermissionPolicyTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User assignedDeveloper = user(2, "Ali Raza", Role.DEVELOPER);
    private final User otherDeveloper = user(3, "Bilal Ahmed", Role.DEVELOPER);
    private final User reporter = user(4, "Hina Tariq", Role.QA_TESTER);
    private final User otherTester = user(5, "Usman Ali", Role.QA_TESTER);
    private final Project project = project(10, "Desktop", admin);

    private Bug bugIn(BugStatus status) {
        return bug(7, project, reporter, assignedDeveloper, status);
    }

    private static Set<LifecycleAction> allowedFor(User user, Bug bug) {
        Set<LifecycleAction> allowed = EnumSet.noneOf(LifecycleAction.class);
        for (LifecycleAction action : LifecycleAction.values()) {
            if (PermissionPolicy.isAllowed(action, user, bug)) {
                allowed.add(action);
            }
        }
        return allowed;
    }

    // ----- lifecycle actions by role -----

    @Test
    void theAdminMayDoEveryMove() {
        assertEquals(EnumSet.allOf(LifecycleAction.class), allowedFor(admin, bugIn(BugStatus.NEW)));
    }

    @Test
    void theAssignedDeveloperMayOnlyWorkOnTheirBug() {
        assertEquals(EnumSet.of(LifecycleAction.START_WORK, LifecycleAction.RESOLVE, LifecycleAction.SUBMIT_TO_QA),
                allowedFor(assignedDeveloper, bugIn(BugStatus.IN_PROGRESS)));
    }

    @Test
    void aDeveloperWhoIsNotAssignedMayDoNothing() {
        assertEquals(EnumSet.noneOf(LifecycleAction.class), allowedFor(otherDeveloper, bugIn(BugStatus.IN_PROGRESS)));
    }

    @Test
    void aDeveloperMayDoNothingOnAnUnassignedBug() {
        Bug unassigned = bug(8, project, reporter, BugStatus.NEW);

        assertEquals(EnumSet.noneOf(LifecycleAction.class), allowedFor(assignedDeveloper, unassigned));
    }

    @Test
    void aQaTesterMayVerifyAndReopenButNothingElse() {
        assertEquals(EnumSet.of(LifecycleAction.VERIFY, LifecycleAction.REOPEN),
                allowedFor(reporter, bugIn(BugStatus.QA_VERIFICATION)));
        assertEquals(EnumSet.of(LifecycleAction.VERIFY, LifecycleAction.REOPEN),
                allowedFor(otherTester, bugIn(BugStatus.QA_VERIFICATION)), "any QA tester, not only the reporter");
    }

    @Test
    void onlyTheAdminMayAssignAndReject() {
        Bug bug = bugIn(BugStatus.NEW);

        assertTrue(PermissionPolicy.isAllowed(LifecycleAction.ASSIGN, admin, bug));
        assertTrue(PermissionPolicy.isAllowed(LifecycleAction.REJECT, admin, bug));
        for (User other : new User[] {assignedDeveloper, otherDeveloper, reporter, otherTester}) {
            assertFalse(PermissionPolicy.isAllowed(LifecycleAction.ASSIGN, other, bug), other.getName());
            assertFalse(PermissionPolicy.isAllowed(LifecycleAction.REJECT, other, bug), other.getName());
        }
    }

    @Test
    void requireThrowsAMessageThatSaysWhoMayDoIt() {
        Bug bug = bugIn(BugStatus.NEW);

        assertEquals("Only an Admin / PM can assign bugs.", assertThrows(PermissionDeniedException.class,
                () -> PermissionPolicy.require(LifecycleAction.ASSIGN, reporter, bug)).getMessage());
        assertEquals("Only an Admin / PM can reject bugs.", assertThrows(PermissionDeniedException.class,
                () -> PermissionPolicy.require(LifecycleAction.REJECT, assignedDeveloper, bug)).getMessage());
        assertEquals("Only the assigned developer can start work on this bug.",
                assertThrows(PermissionDeniedException.class,
                        () -> PermissionPolicy.require(LifecycleAction.START_WORK, otherDeveloper, bug)).getMessage());
        assertEquals("Only the assigned developer can submit a fix for this bug.",
                assertThrows(PermissionDeniedException.class,
                        () -> PermissionPolicy.require(LifecycleAction.RESOLVE, reporter, bug)).getMessage());
        assertEquals("Only the assigned developer can submit a fix for this bug.",
                assertThrows(PermissionDeniedException.class,
                        () -> PermissionPolicy.require(LifecycleAction.SUBMIT_TO_QA, reporter, bug)).getMessage());
        assertEquals("Only a QA tester or an Admin / PM can verify a fix.",
                assertThrows(PermissionDeniedException.class,
                        () -> PermissionPolicy.require(LifecycleAction.VERIFY, assignedDeveloper, bug)).getMessage());
        assertEquals("Only a QA tester or an Admin / PM can reopen a bug.",
                assertThrows(PermissionDeniedException.class,
                        () -> PermissionPolicy.require(LifecycleAction.REOPEN, assignedDeveloper, bug)).getMessage());
    }

    @Test
    void requirePassesWhenAllowed() {
        assertDoesNotThrow(() -> PermissionPolicy.require(LifecycleAction.ASSIGN, admin, bugIn(BugStatus.NEW)));
        assertDoesNotThrow(() -> PermissionPolicy.require(LifecycleAction.RESOLVE, assignedDeveloper,
                bugIn(BugStatus.IN_PROGRESS)));
    }

    // ----- reporting and editing -----

    @Test
    void onlyAdminsAndQaTestersMayReportBugs() {
        assertTrue(PermissionPolicy.canReportBug(admin));
        assertTrue(PermissionPolicy.canReportBug(reporter));
        assertFalse(PermissionPolicy.canReportBug(assignedDeveloper));
    }

    @Test
    void onlyTheAdminsPriorityIsFinal() {
        assertTrue(PermissionPolicy.canSetPriority(admin));
        assertFalse(PermissionPolicy.canSetPriority(reporter));
        assertFalse(PermissionPolicy.canSetPriority(assignedDeveloper));
    }

    @Test
    void theReporterAndTheAdminMayEditAnOpenBug() {
        Bug open = bugIn(BugStatus.IN_PROGRESS);

        assertTrue(PermissionPolicy.canEdit(admin, open));
        assertTrue(PermissionPolicy.canEdit(reporter, open));
        assertFalse(PermissionPolicy.canEdit(otherTester, open), "another tester did not report it");
        assertFalse(PermissionPolicy.canEdit(assignedDeveloper, open), "developers do not edit bug details");
    }

    @Test
    void nobodyMayEditAClosedOrRejectedBug() {
        for (BugStatus finished : new BugStatus[] {BugStatus.CLOSED, BugStatus.REJECTED}) {
            assertFalse(PermissionPolicy.canEdit(admin, bugIn(finished)), finished.name());
            assertFalse(PermissionPolicy.canEdit(reporter, bugIn(finished)), finished.name());
        }
    }

    // ----- roles and statuses -----

    @Test
    void requireRoleAcceptsAnyOfTheGivenRoles() {
        assertDoesNotThrow(() -> PermissionPolicy.requireRole(reporter, Role.ADMIN, Role.QA_TESTER));
        assertDoesNotThrow(() -> PermissionPolicy.requireRole(admin, Role.ADMIN));
    }

    @Test
    void requireRoleNamesTheRoleThatWasRefused() {
        PermissionDeniedException e = assertThrows(PermissionDeniedException.class,
                () -> PermissionPolicy.requireRole(assignedDeveloper, Role.ADMIN));

        assertEquals("Your role (Developer) is not allowed to do this.", e.getMessage());
    }

    @Test
    void bugsCanBeAssignedOnlyBeforeTheyReachQaOrAreFinished() {
        assertEquals(EnumSet.of(BugStatus.NEW, BugStatus.ASSIGNED, BugStatus.IN_PROGRESS, BugStatus.REOPENED),
                EnumSet.copyOf(java.util.Arrays.stream(BugStatus.values())
                        .filter(PermissionPolicy::isAssignableStatus).toList()));
    }

    @Test
    void isAssigneeComparesIds() {
        Bug bug = bugIn(BugStatus.ASSIGNED);

        assertTrue(PermissionPolicy.isAssignee(assignedDeveloper, bug));
        assertFalse(PermissionPolicy.isAssignee(otherDeveloper, bug));
        assertFalse(PermissionPolicy.isAssignee(assignedDeveloper, bug(9, project, reporter, BugStatus.NEW)));
    }
}
