package com.bugtrack.snapshot;

import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Selected bugs with their comments, fixes, history and attachment list, in a form that can be written to a file
 * and read on another computer without a database (FR-35).
 *
 * <p>Everything here is a plain, immutable value: names instead of user objects, and no database entities. That
 * makes the file safe to read (it only needs the snapshot whitelist) and read-only by construction, since nothing
 * in it can be changed or saved back.</p>
 *
 * @param exportedAt when the export was made
 * @param exportedBy who made it, for example "Ayesha Khan (Admin / PM)"
 * @param bugs       the exported bugs, in the order they were selected
 */
public record OfflineBugExport(LocalDateTime exportedAt, String exportedBy, List<OfflineBug> bugs)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Copies the list so the export cannot change afterwards.
     *
     * @param exportedAt when the export was made
     * @param exportedBy who made it
     * @param bugs       the exported bugs
     */
    public OfflineBugExport {
        bugs = immutable(bugs);
    }

    /**
     * One exported bug.
     *
     * @param id               the bug number
     * @param projectName      the project's name
     * @param moduleName       the module's name, or {@code null}
     * @param title            the summary
     * @param description      what is wrong
     * @param stepsToReproduce how to trigger it
     * @param expectedResult   what should happen, or {@code null}
     * @param actualResult     what happens, or {@code null}
     * @param environment      where it was seen, or {@code null}
     * @param affectedVersion  the version it was found in, or {@code null}
     * @param severity         how badly it affects the software
     * @param priority         how urgently it should be fixed
     * @param status           the lifecycle status when exported
     * @param reporterName     who reported it
     * @param assigneeName     who it is assigned to, or {@code null}
     * @param dueDate          the due date, or {@code null}
     * @param reopenCount      how many times QA reopened it
     * @param createdAt        when it was reported
     * @param updatedAt        when it was last changed
     * @param comments         its comments, oldest first
     * @param fixes            the fixes submitted for it, oldest first
     * @param history          its change history, oldest first
     * @param attachments      the files attached to it (names only, not the files)
     */
    public record OfflineBug(long id, String projectName, String moduleName, String title, String description,
                             String stepsToReproduce, String expectedResult, String actualResult,
                             String environment, String affectedVersion, Severity severity, Priority priority,
                             BugStatus status, String reporterName, String assigneeName, LocalDate dueDate,
                             int reopenCount, LocalDateTime createdAt, LocalDateTime updatedAt,
                             List<OfflineComment> comments, List<OfflineFix> fixes,
                             List<OfflineHistoryEntry> history, List<OfflineAttachment> attachments)
            implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        /**
         * Copies the lists so the bug cannot change afterwards.
         *
         * @param id               the bug number
         * @param projectName      the project's name
         * @param moduleName       the module's name
         * @param title            the summary
         * @param description      what is wrong
         * @param stepsToReproduce how to trigger it
         * @param expectedResult   what should happen
         * @param actualResult     what happens
         * @param environment      where it was seen
         * @param affectedVersion  the version it was found in
         * @param severity         how badly it affects the software
         * @param priority         how urgently it should be fixed
         * @param status           the lifecycle status
         * @param reporterName     who reported it
         * @param assigneeName     who it is assigned to
         * @param dueDate          the due date
         * @param reopenCount      how many times QA reopened it
         * @param createdAt        when it was reported
         * @param updatedAt        when it was last changed
         * @param comments         its comments
         * @param fixes            the fixes submitted for it
         * @param history          its change history
         * @param attachments      the files attached to it
         */
        public OfflineBug {
            comments = immutable(comments);
            fixes = immutable(fixes);
            history = immutable(history);
            attachments = immutable(attachments);
        }
    }

    /**
     * A comment.
     *
     * @param id        the comment's id
     * @param parentId  the id of the comment this replies to, or {@code null}
     * @param author    who wrote it
     * @param body      the text
     * @param createdAt when it was written
     */
    public record OfflineComment(long id, Long parentId, String author, String body, LocalDateTime createdAt)
            implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /**
     * A fix a developer submitted.
     *
     * @param resolvedBy     the developer
     * @param rootCause      why the bug happened
     * @param fixDescription what was changed
     * @param commitRef      the commit or build, or {@code null}
     * @param resolvedAt     when the fix was submitted
     */
    public record OfflineFix(String resolvedBy, String rootCause, String fixDescription, String commitRef,
                             LocalDateTime resolvedAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /**
     * One change in the bug's history.
     *
     * @param actor     who made the change
     * @param action    what happened, for example {@code STATUS_CHANGED}
     * @param oldValue  the value before, or {@code null}
     * @param newValue  the value after, or {@code null}
     * @param timestamp when it happened
     */
    public record OfflineHistoryEntry(String actor, String action, String oldValue, String newValue,
                                      LocalDateTime timestamp) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /**
     * A file attached to the bug. Only its description is exported, not the file itself.
     *
     * @param fileName   the file's name
     * @param fileType   its type, or {@code null}
     * @param uploadedBy who uploaded it
     * @param uploadedAt when it was uploaded
     */
    public record OfflineAttachment(String fileName, String fileType, String uploadedBy, LocalDateTime uploadedAt)
            implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private static <T> List<T> immutable(List<T> list) {
        return Collections.unmodifiableList(new ArrayList<>(list));
    }
}
