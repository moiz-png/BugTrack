package com.bugtrack.dao;

import com.bugtrack.domain.ActivityLog;
import java.util.List;

/**
 * Reads and appends the change history of bugs (FR-28). History is append-only: there is deliberately no way to
 * update or delete an entry.
 */
public interface ActivityLogRepository {

    /**
     * Lists the history of a bug, oldest first, with the acting user loaded.
     *
     * @param bugId the bug's id
     * @return the history entries
     */
    List<ActivityLog> findByBug(long bugId);

    /**
     * Appends an entry to the history.
     *
     * @param entry the entry to save
     * @return the saved entry, with its id and timestamp filled in
     */
    ActivityLog save(ActivityLog entry);
}
