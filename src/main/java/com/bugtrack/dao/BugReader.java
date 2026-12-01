package com.bugtrack.dao;

import com.bugtrack.domain.Bug;
import java.util.List;
import java.util.Optional;

/**
 * The read side of bug storage. A class that only displays bugs can depend on this interface alone
 * (Interface Segregation).
 *
 * <p>Bugs come back with their project, module, reporter and assignee loaded, so they can be used after the
 * database session is closed. Comments, attachments, resolutions and history are loaded through their own
 * repositories.</p>
 */
public interface BugReader {

    /**
     * Finds one bug.
     *
     * @param id the bug's id
     * @return the bug, or empty if there is none with that id
     */
    Optional<Bug> findById(long id);

    /**
     * Searches bugs one page at a time (FR-29).
     *
     * @param criteria what to look for and how to order it
     * @param request  which page to load
     * @return the page, with the total number of matches
     */
    Page<Bug> search(BugSearchCriteria criteria, PageRequest request);

    /**
     * Finds every matching bug without paging, for reports and exports.
     *
     * @param criteria what to look for and how to order it
     * @return all matches
     */
    List<Bug> find(BugSearchCriteria criteria);

    /**
     * Counts matching bugs.
     *
     * @param criteria what to look for
     * @return the number of matches
     */
    long count(BugSearchCriteria criteria);

    /**
     * Lists the bugs of a project that are not closed or rejected, newest first. The service layer uses this to
     * look for possible duplicates of a new report (FR-11).
     *
     * @param projectId the project's id
     * @return the open bugs
     */
    List<Bug> findOpenByProject(long projectId);
}
