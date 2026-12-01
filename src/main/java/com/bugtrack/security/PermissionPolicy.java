package com.bugtrack.security;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.workflow.LifecycleAction;
import java.util.Arrays;

/**
 * The permission matrix of the proposal (section 8.1) as code: which role may do what (FR-03).
 *
 * <p>It only answers "is this person allowed". Whether the bug is in the right stage for a move is the job of the
 * {@code BugState} classes in the workflow package. Both checks run in the service layer on every operation, so
 * hiding a button in the UI is never the only protection (NFR-03).</p>
 *
 * <ul>
 *   <li><b>Admin / PM:</b> everything, including every developer and QA action.</li>
 *   <li><b>QA tester:</b> report and edit their own bugs, verify and reopen.</li>
 *   <li><b>Developer:</b> start work on and resolve the bugs assigned to them.</li>
 * </ul>
 */
public final class PermissionPolicy {

    private PermissionPolicy() {
    }

    /**
     * Throws unless the user has one of the given roles.
     *
     * @param user    the user
     * @param allowed the roles that may continue
     * @throws PermissionDeniedException if the user's role is not among them
     */
    public static void requireRole(User user, Role... allowed) {
        if (!Arrays.asList(allowed).contains(user.getRole())) {
            throw new PermissionDeniedException("Your role (" + user.getRole().label() + ") is not allowed to do this.");
        }
    }

    /**
     * Tells whether a user is the developer a bug is assigned to.
     *
     * @param user the user
     * @param bug  the bug
     * @return {@code true} if the bug is assigned to this user
     */
    public static boolean isAssignee(User user, Bug bug) {
        return bug.getAssignee() != null && bug.getAssignee().getId().equals(user.getId());
    }

    /**
     * Tells whether a user may report new bugs (FR-09).
     *
     * @param user the user
     * @return {@code true} for an Admin / PM or a QA tester
     */
    public static boolean canReportBug(User user) {
        return user.getRole() == Role.ADMIN || user.getRole() == Role.QA_TESTER;
    }

    /**
     * Tells whether a user's priority choice is final. QA testers can only suggest one (FR-12).
     *
     * @param user the user
     * @return {@code true} for the Admin / PM
     */
    public static boolean canSetPriority(User user) {
        return user.getRole() == Role.ADMIN;
    }

    /**
     * Tells whether a user may edit an open bug's details (FR-14).
     *
     * @param user the user
     * @param bug  the bug
     * @return {@code true} if the bug is open and the user is the Admin / PM or the bug's reporter
     */
    public static boolean canEdit(User user, Bug bug) {
        return bug.getStatus().isOpen()
                && (user.getRole() == Role.ADMIN || bug.getReporter().getId().equals(user.getId()));
    }

    /**
     * Tells whether a user's role allows a lifecycle move on a bug. The bug's status is not looked at here.
     *
     * @param action the move
     * @param user   who wants to make it
     * @param bug    the bug
     * @return {@code true} if the role (and, for developers, the assignment) allows it
     */
    public static boolean isAllowed(LifecycleAction action, User user, Bug bug) {
        boolean admin = user.getRole() == Role.ADMIN;
        boolean qa = user.getRole() == Role.QA_TESTER;
        return switch (action) {
            case ASSIGN, REJECT -> admin;
            case START_WORK, RESOLVE, SUBMIT_TO_QA -> admin || isAssignee(user, bug);
            case VERIFY, REOPEN -> admin || qa;
        };
    }

    /**
     * Throws unless the user's role allows a lifecycle move on a bug.
     *
     * @param action the move
     * @param user   who wants to make it
     * @param bug    the bug
     * @throws PermissionDeniedException if it is not allowed; the message says who may do it
     */
    public static void require(LifecycleAction action, User user, Bug bug) {
        if (isAllowed(action, user, bug)) {
            return;
        }
        throw new PermissionDeniedException(switch (action) {
            case ASSIGN -> "Only an Admin / PM can assign bugs.";
            case REJECT -> "Only an Admin / PM can reject bugs.";
            case START_WORK -> "Only the assigned developer can start work on this bug.";
            case RESOLVE, SUBMIT_TO_QA -> "Only the assigned developer can submit a fix for this bug.";
            case VERIFY -> "Only a QA tester or an Admin / PM can verify a fix.";
            case REOPEN -> "Only a QA tester or an Admin / PM can reopen a bug.";
        });
    }

    /**
     * Tells whether a bug in a status can still be assigned or reassigned.
     *
     * @param status the status
     * @return {@code true} unless the bug is resolved, waiting for QA, closed or rejected
     */
    public static boolean isAssignableStatus(BugStatus status) {
        return status == BugStatus.NEW || status == BugStatus.ASSIGNED || status == BugStatus.IN_PROGRESS
                || status == BugStatus.REOPENED;
    }
}
