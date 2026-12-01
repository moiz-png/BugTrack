package com.bugtrack.dao;

import com.bugtrack.domain.Bug;

/**
 * The write side of bug storage.
 */
public interface BugWriter {

    /**
     * Saves a bug: inserts it if it is new, otherwise updates the stored one.
     *
     * @param bug the bug to save
     * @return the saved bug, with its id and timestamps filled in and its project, module, reporter and assignee
     *         loaded, so it can be used after the call. Use the returned object from now on.
     */
    Bug save(Bug bug);

    /**
     * Deletes a bug together with its comments, attachments, resolutions, history and notifications.
     *
     * @param bug the bug to delete
     */
    void delete(Bug bug);
}
