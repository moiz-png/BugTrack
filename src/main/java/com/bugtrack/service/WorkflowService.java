package com.bugtrack.service;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Priority;
import com.bugtrack.exception.ConcurrentUpdateException;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.workflow.LifecycleAction;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Moves a bug along its lifecycle: assign, start work, resolve, verify, reopen, reject (FR-15 to FR-24).
 *
 * <p>Every move is checked twice: the user's role by {@link com.bugtrack.security.PermissionPolicy}, and the bug's
 * status by its {@link com.bugtrack.workflow.BugState}. After a move is saved, an event is published so the
 * history, the notifications and the dashboards follow (Observer pattern).</p>
 */
public interface WorkflowService {

    /**
     * Assigns or reassigns a bug to an active developer with a priority and due date. The bug change, its history
     * entry and the developer's notification are saved in one transaction: all three or none (FR-16).
     *
     * @param actorId     the Admin / PM
     * @param bugId       the bug
     * @param developerId the developer
     * @param priority    the final priority, or {@code null} to keep the bug's current one (FR-12)
     * @param dueDate     the due date, or {@code null}
     * @return the updated bug, now Assigned
     * @throws PermissionDeniedException  if the actor is not an Admin / PM
     * @throws IllegalTransitionException if the bug cannot be assigned in its current status
     * @throws ValidationException        if the user is not an active developer
     * @throws NotFoundException          if the bug or the user does not exist
     */
    Bug assign(long actorId, long bugId, long developerId, Priority priority, LocalDate dueDate);

    /**
     * The assigned developer starts work on an Assigned or Reopened bug (FR-18).
     *
     * @param actorId the assigned developer, or an Admin / PM
     * @param bugId   the bug
     * @return the updated bug, now In Progress
     * @throws PermissionDeniedException  if the actor is not the assigned developer or an Admin / PM
     * @throws IllegalTransitionException if the bug is not Assigned or Reopened
     */
    Bug startWork(long actorId, long bugId);

    /**
     * The assigned developer submits a fix. The bug becomes Resolved and then, automatically, QA Verification
     * (FR-19).
     *
     * @param actorId        the assigned developer, or an Admin / PM
     * @param bugId          the bug
     * @param rootCause      why it happened; required
     * @param fixDescription what was changed; required
     * @param commitRef      the commit or build reference, or {@code null}
     * @return the updated bug, now in QA Verification
     * @throws PermissionDeniedException  if the actor is not the assigned developer or an Admin / PM
     * @throws IllegalTransitionException if the bug is not In Progress
     * @throws ValidationException        if the root cause or description is missing
     */
    Bug resolve(long actorId, long bugId, String rootCause, String fixDescription, String commitRef);

    /**
     * A QA tester confirms the fix and closes the bug. This is the only way to close a bug (FR-23).
     *
     * @param actorId the QA tester or Admin / PM
     * @param bugId   the bug
     * @return the updated bug, now Closed
     * @throws PermissionDeniedException  if the actor is a developer
     * @throws IllegalTransitionException if the bug is not waiting in QA Verification
     */
    Bug verify(long actorId, long bugId);

    /**
     * A QA tester reopens a bug whose fix did not work. It returns to the developer and its reopen count goes up
     * (FR-24). The reason is kept in the history and as a comment.
     *
     * @param actorId the QA tester or Admin / PM
     * @param bugId   the bug
     * @param reason  why it is reopened; required
     * @return the updated bug, now Reopened
     * @throws PermissionDeniedException  if the actor is a developer
     * @throws IllegalTransitionException if the bug is not waiting in QA Verification
     * @throws ValidationException        if there is no reason
     */
    Bug reopen(long actorId, long bugId, String reason);

    /**
     * The Admin rejects a new bug as invalid or a duplicate (FR-20).
     *
     * @param actorId the Admin / PM
     * @param bugId   the bug
     * @param reason  why it is rejected; required
     * @return the updated bug, now Rejected
     * @throws PermissionDeniedException  if the actor is not an Admin / PM
     * @throws IllegalTransitionException if the bug is not New
     * @throws ValidationException        if there is no reason
     */
    Bug reject(long actorId, long bugId, String reason);

    /**
     * Assigns several bugs to one developer in one transaction: every bug or none (FR-21). Each keeps its current
     * priority and due date.
     *
     * @param actorId     the Admin / PM
     * @param bugIds      the bugs; duplicates are ignored
     * @param developerId the developer
     * @return how many bugs were assigned
     * @throws PermissionDeniedException  if the actor is not an Admin / PM
     * @throws IllegalTransitionException if any bug cannot be assigned; nothing is changed
     * @throws ValidationException        if no bug is selected or the user is not an active developer
     */
    int bulkAssign(long actorId, List<Long> bugIds, long developerId);

    /**
     * Closes several bugs that are waiting in QA Verification, in one transaction: every bug or none (FR-21).
     *
     * @param actorId the Admin / PM
     * @param bugIds  the bugs; duplicates are ignored
     * @return how many bugs were closed
     * @throws PermissionDeniedException  if the actor is not an Admin / PM
     * @throws IllegalTransitionException if any bug is not waiting in QA Verification; nothing is changed
     * @throws ConcurrentUpdateException  if another user changed one of the bugs in the meantime; nothing is changed
     * @throws ValidationException        if no bug is selected
     */
    int bulkClose(long actorId, List<Long> bugIds);

    /**
     * Lists the moves the user may make on a bug right now: those the status allows and the role permits. The
     * automatic move to QA verification is not included.
     *
     * @param actorId the logged-in user
     * @param bugId   the bug
     * @return the moves, possibly empty
     * @throws NotFoundException if the bug does not exist
     */
    Set<LifecycleAction> availableActions(long actorId, long bugId);
}
