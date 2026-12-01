package com.bugtrack.dao;

import com.bugtrack.domain.BugStatus;
import java.util.List;

/**
 * Multi-step bug updates that must be all-or-nothing. Each method runs in a single JDBC transaction that is
 * committed only if every step succeeds and rolled back otherwise (FR-16, FR-21, NFR-10).
 *
 * <p>This is the only place that writes several tables for one business action. Choosing the new status and
 * checking that the move is legal is the service layer's job; this interface only makes the writes atomic.</p>
 */
public interface AssignmentDao {

    /**
     * Assigns or reassigns one bug. In one transaction it updates the bug (assignee, priority, due date, status),
     * adds the history entry, and creates the developer's notification (FR-16). If any step fails, none of them
     * are saved.
     *
     * @param request what to assign and to whom
     * @throws com.bugtrack.exception.DataAccessException if the bug or developer does not exist, the developer is
     *         not an active developer, or the database fails; nothing is saved
     */
    void assign(AssignmentRequest request);

    /**
     * Assigns several bugs in one transaction (FR-21). Either every bug is assigned, or none is.
     *
     * @param requests one request per bug; must not be empty
     * @throws IllegalArgumentException if the list is empty
     * @throws com.bugtrack.exception.DataAccessException if any assignment fails; nothing is saved
     */
    void assignAll(List<AssignmentRequest> requests);

    /**
     * Moves several bugs from one status to another in one transaction, for example closing every verified bug
     * (FR-21), and adds a history entry for each (FR-28).
     *
     * <p>Each bug must still be in {@code from} when its row is updated. If another user changed any of them in
     * the meantime, the whole batch is rolled back and nothing changes. Notifications are not created here; the
     * service layer does that.</p>
     *
     * @param bugIds  the bugs to move; duplicates are ignored; must not be empty
     * @param from    the status every bug must currently have
     * @param to      the status to move them to
     * @param actorId the user doing it, recorded in the history
     * @return the number of bugs changed, always {@code bugIds} without duplicates
     * @throws IllegalArgumentException if the list is empty
     * @throws com.bugtrack.exception.ConcurrentUpdateException if a bug is no longer in {@code from}
     * @throws com.bugtrack.exception.DataAccessException if the database fails; nothing is saved
     */
    int bulkUpdateStatus(List<Long> bugIds, BugStatus from, BugStatus to, long actorId);
}
