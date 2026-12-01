package com.bugtrack.service;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.dao.Page;
import com.bugtrack.dao.PageRequest;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Bug;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.factory.BugDraft;
import java.util.List;
import java.util.Optional;

/**
 * Reporting, finding and editing bugs (FR-09 to FR-14, FR-29, FR-37). The lifecycle moves (assign, resolve, verify
 * and so on) are in {@link WorkflowService}.
 */
public interface BugService {

    /**
     * Reports a new bug. It starts in status New, and the Admins are notified (FR-26).
     *
     * @param actorId the Admin / PM or QA tester reporting it
     * @param draft   the form contents
     * @return the saved bug
     * @throws PermissionDeniedException if the actor is a developer
     * @throws NotFoundException         if the project or module does not exist
     * @throws ValidationException       if a required field is missing or invalid
     */
    Bug report(long actorId, BugDraft draft);

    /**
     * Edits an open bug's details. Only the reporter or the Admin / PM may, and only the Admin's priority counts
     * (FR-12, FR-14). The edit is remembered so it can be undone with {@link #undoLastEdit(long)}.
     *
     * @param actorId the user editing
     * @param bugId   the bug
     * @param draft   the edited form
     * @return the updated bug; unchanged if nothing differed
     * @throws PermissionDeniedException  if the actor is not the reporter or an Admin / PM
     * @throws IllegalTransitionException if the bug is closed or rejected
     * @throws NotFoundException          if the bug, project or module does not exist
     * @throws ValidationException        if a field is invalid
     */
    Bug update(long actorId, long bugId, BugDraft draft);

    /**
     * Undoes the user's last edit in this session (FR-37, optional).
     *
     * @param actorId the user
     * @return the bug that was restored, or empty if there was nothing to undo
     * @throws PermissionDeniedException  if the user may no longer edit that bug
     * @throws IllegalTransitionException if the bug was closed or rejected since
     */
    Optional<Bug> undoLastEdit(long actorId);

    /**
     * Forgets the user's undo history. Called when they log out.
     *
     * @param actorId the user
     */
    void clearUndoHistory(long actorId);

    /**
     * Opens a bug with its latest fix and attachments.
     *
     * @param actorId the logged-in user
     * @param bugId   the bug
     * @return the bug detail
     * @throws AuthenticationException if the actor is not logged in
     * @throws NotFoundException       if there is no such bug
     */
    BugDetail get(long actorId, long bugId);

    /**
     * Finds all bugs that match, newest changes first by default (FR-29).
     *
     * @param actorId  the logged-in user
     * @param criteria what to look for and how to order it
     * @return the matching bugs
     */
    List<Bug> search(long actorId, BugSearchCriteria criteria);

    /**
     * Finds the bugs that match, one page at a time (FR-29).
     *
     * @param actorId  the logged-in user
     * @param criteria what to look for and how to order it
     * @param request  which page
     * @return the page, with the total number of matches
     */
    Page<Bug> search(long actorId, BugSearchCriteria criteria, PageRequest request);

    /**
     * Finds up to five open bugs in a project whose titles share keywords with a title, so the reporter can spot a
     * duplicate before submitting (FR-11).
     *
     * @param actorId   the logged-in user
     * @param projectId the project
     * @param title     the title being typed
     * @return the similar bugs, most similar first
     */
    List<Bug> findSimilar(long actorId, long projectId, String title);

    /**
     * Attaches a file to a bug (FR-13). Any logged-in user may, whatever the bug's status. Only the path is
     * stored.
     *
     * @param actorId the user attaching it
     * @param bugId   the bug
     * @param path    where the file is
     * @return the updated bug detail
     * @throws NotFoundException   if the bug does not exist
     * @throws ValidationException if the path is blank
     */
    BugDetail addAttachment(long actorId, long bugId, String path);

    /**
     * Lists a bug's change history, oldest first (FR-28).
     *
     * @param actorId the logged-in user
     * @param bugId   the bug
     * @return the history entries
     * @throws NotFoundException if the bug does not exist
     */
    List<ActivityLog> history(long actorId, long bugId);
}
