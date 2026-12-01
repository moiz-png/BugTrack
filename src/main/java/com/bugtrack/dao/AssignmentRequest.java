package com.bugtrack.dao;

import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import java.time.LocalDate;

/**
 * Everything needed to assign or reassign one bug (FR-15).
 *
 * <p>The service layer has already decided that the move is legal under the bug lifecycle, and chooses
 * {@code newStatus}: {@link BugStatus#ASSIGNED} for a new bug, or the bug's current status when it is only being
 * reassigned.</p>
 *
 * @param bugId       the bug to assign
 * @param developerId the active developer who gets it
 * @param actorId     the Admin doing the assignment, recorded in the history
 * @param priority    the final priority (FR-12)
 * @param dueDate     the date the fix is due, or {@code null} for none
 * @param newStatus   the status the bug has after the assignment
 */
public record AssignmentRequest(long bugId, long developerId, long actorId, Priority priority, LocalDate dueDate,
                                BugStatus newStatus) {

    /**
     * Checks that the required values are present.
     *
     * @param bugId       the bug to assign
     * @param developerId the active developer who gets it
     * @param actorId     the Admin doing the assignment
     * @param priority    the final priority
     * @param dueDate     the due date, or {@code null}
     * @param newStatus   the status after the assignment
     */
    public AssignmentRequest {
        if (priority == null) {
            throw new IllegalArgumentException("priority is required");
        }
        if (newStatus == null) {
            throw new IllegalArgumentException("newStatus is required");
        }
    }
}
