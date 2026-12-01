package com.bugtrack.snapshot;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * A filter combination the user saved under a name, to apply again later (FR-30). It holds the same filters as
 * {@link BugSearchCriteria}, in a form that can be written to a settings file.
 *
 * @param text        words to find in the title or description, or {@code null}
 * @param projectId   only bugs in this project, or {@code null}
 * @param moduleId    only bugs in this module, or {@code null}
 * @param moduleName  only bugs in modules with this name in any project, or {@code null}
 * @param status      only bugs with this status, or {@code null}
 * @param priority    only bugs with this priority, or {@code null}
 * @param severity    only bugs with this severity, or {@code null}
 * @param assigneeId  only bugs assigned to this user, or {@code null}
 * @param reporterId  only bugs reported by this user, or {@code null}
 * @param createdFrom only bugs reported on or after this date, or {@code null}
 * @param createdTo   only bugs reported on or before this date, or {@code null}
 * @param openOnly    {@code true} to leave out closed and rejected bugs
 */
public record SavedSearch(String text, Long projectId, Long moduleId, String moduleName, BugStatus status,
                          Priority priority, Severity severity, Long assigneeId, Long reporterId, LocalDate createdFrom,
                          LocalDate createdTo, boolean openOnly) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Turns the saved filters back into search criteria.
     *
     * @return criteria with the same filters, ordered newest first
     */
    public BugSearchCriteria toCriteria() {
        return BugSearchCriteria.builder()
                .text(text).projectId(projectId).moduleId(moduleId).moduleName(moduleName).status(status).priority(priority)
                .severity(severity).assigneeId(assigneeId).reporterId(reporterId)
                .createdFrom(createdFrom).createdTo(createdTo).openOnly(openOnly)
                .build();
    }

    /**
     * Saves the filters of some search criteria. The sort order is not part of a saved search.
     *
     * @param criteria the criteria to remember
     * @return the saved search
     */
    public static SavedSearch from(BugSearchCriteria criteria) {
        return new SavedSearch(criteria.text(), criteria.projectId(), criteria.moduleId(), criteria.moduleName(),
                criteria.status(), criteria.priority(), criteria.severity(), criteria.assigneeId(), criteria.reporterId(),
                criteria.createdFrom(), criteria.createdTo(), criteria.openOnly());
    }
}
