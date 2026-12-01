package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.ValidationException;
import java.util.Set;

/**
 * One stage of the bug lifecycle (State pattern, FR-17). Each status is a class that allows only its own legal
 * moves; every other move throws an {@link IllegalTransitionException}. A move such as New directly to Closed is
 * impossible because {@link NewState} does not override {@link #verify(Bug)}.
 *
 * <p>The lifecycle is New, Assigned, In Progress, Resolved, QA Verification, Closed, plus Reopened and Rejected /
 * Duplicate. A move changes the bug it is given and nothing else: saving, the history and notifications are done by
 * the service layer. Who is allowed to ask for a move is checked separately by
 * {@link com.bugtrack.security.PermissionPolicy}.</p>
 *
 * <p>State objects have no fields, so one instance is shared by every bug; see {@link BugStates}.</p>
 */
public interface BugState {

    /**
     * Returns the status this state stands for.
     *
     * @return the status
     */
    BugStatus status();

    /**
     * Lists the moves a bug in this state can make.
     *
     * @return the allowed moves; empty for a finished bug
     */
    Set<LifecycleAction> allowedActions();

    /**
     * Gives the bug to a developer. The bug becomes {@link BugStatus#ASSIGNED}, also when it was being worked on
     * and is reassigned, because the new developer has not started yet.
     *
     * @param bug       the bug
     * @param developer the developer who gets it
     * @throws IllegalTransitionException if the bug cannot be assigned in this state
     */
    void assign(Bug bug, User developer);

    /**
     * The assigned developer starts working. The bug becomes {@link BugStatus#IN_PROGRESS}.
     *
     * @param bug the bug
     * @throws IllegalTransitionException if work cannot start in this state
     */
    void startWork(Bug bug);

    /**
     * The developer submits a fix. The bug becomes {@link BugStatus#RESOLVED}; the caller then calls
     * {@link #submitToQa(Bug)} so it reaches QA verification (FR-19).
     *
     * @param bug        the bug
     * @param resolution the fix, which is attached to the bug
     * @throws IllegalTransitionException if the bug cannot be resolved in this state
     */
    void resolve(Bug bug, Resolution resolution);

    /**
     * Sends a resolved bug to QA. The bug becomes {@link BugStatus#QA_VERIFICATION}.
     *
     * @param bug the bug
     * @throws IllegalTransitionException if the bug is not resolved
     */
    void submitToQa(Bug bug);

    /**
     * QA confirms the fix. The bug becomes {@link BugStatus#CLOSED}. This is the only way to close a bug (FR-23).
     *
     * @param bug the bug
     * @throws IllegalTransitionException if the bug is not waiting in QA verification
     */
    void verify(Bug bug);

    /**
     * QA sends the bug back. The bug becomes {@link BugStatus#REOPENED} and its reopen count goes up (FR-24).
     *
     * @param bug    the bug
     * @param reason why the fix did not work; required
     * @throws IllegalTransitionException if the bug is not waiting in QA verification
     * @throws ValidationException        if there is no reason
     */
    void reopen(Bug bug, String reason);

    /**
     * Rejects a new bug as invalid or a duplicate. The bug becomes {@link BugStatus#REJECTED} (FR-20).
     *
     * @param bug    the bug
     * @param reason why it is rejected; required
     * @throws IllegalTransitionException if the bug is not new
     * @throws ValidationException        if there is no reason
     */
    void reject(Bug bug, String reason);
}
