package com.bugtrack.dao;

import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;
import java.time.LocalDate;

/**
 * What to look for and how to order it when searching bugs (FR-29). Every filter is optional: {@code null}
 * means "any". Build one with {@link #builder()}; instances are immutable.
 *
 * <pre>{@code
 * BugSearchCriteria c = BugSearchCriteria.builder()
 *         .projectId(1L).status(BugStatus.NEW).sortBy(SortField.PRIORITY, false).build();
 * }</pre>
 */
public final class BugSearchCriteria {

    /** The columns a result can be ordered by. */
    public enum SortField {
        /** When the bug was reported. */
        CREATED_AT,
        /** When the bug was last changed. */
        UPDATED_AT,
        /** Priority, ordered Low, Medium, High, Critical (not alphabetically). */
        PRIORITY,
        /** Severity, ordered Cosmetic to Blocker (not alphabetically). */
        SEVERITY,
        /** Status, ordered along the lifecycle New to Rejected. */
        STATUS,
        /** The title, alphabetically. */
        TITLE
    }

    private static final BugSearchCriteria ALL = builder().build();

    private final String text;
    private final Long projectId;
    private final Long moduleId;
    private final String moduleName;
    private final BugStatus status;
    private final Priority priority;
    private final Severity severity;
    private final Long assigneeId;
    private final Long reporterId;
    private final LocalDate createdFrom;
    private final LocalDate createdTo;
    private final boolean openOnly;
    private final SortField sortField;
    private final boolean ascending;

    private BugSearchCriteria(Builder b) {
        this.text = b.text;
        this.projectId = b.projectId;
        this.moduleId = b.moduleId;
        this.moduleName = b.moduleName;
        this.status = b.status;
        this.priority = b.priority;
        this.severity = b.severity;
        this.assigneeId = b.assigneeId;
        this.reporterId = b.reporterId;
        this.createdFrom = b.createdFrom;
        this.createdTo = b.createdTo;
        this.openOnly = b.openOnly;
        this.sortField = b.sortField;
        this.ascending = b.ascending;
    }

    /**
     * Returns criteria that match every bug, newest first.
     *
     * @return the criteria
     */
    public static BugSearchCriteria all() {
        return ALL;
    }

    /**
     * Starts building criteria.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /** @return words to find in the title or description, or {@code null}; {@code #12} matches bug 12 */
    public String text() {
        return text;
    }

    /** @return only bugs in this project, or {@code null} */
    public Long projectId() {
        return projectId;
    }

    /** @return only bugs in this module, or {@code null} */
    public Long moduleId() {
        return moduleId;
    }

    /** @return only bugs in modules with this name (any project), ignoring case, or {@code null} */
    public String moduleName() {
        return moduleName;
    }

    /** @return only bugs with this status, or {@code null} */
    public BugStatus status() {
        return status;
    }

    /** @return only bugs with this priority, or {@code null} */
    public Priority priority() {
        return priority;
    }

    /** @return only bugs with this severity, or {@code null} */
    public Severity severity() {
        return severity;
    }

    /** @return only bugs assigned to this user, or {@code null} */
    public Long assigneeId() {
        return assigneeId;
    }

    /** @return only bugs reported by this user, or {@code null} */
    public Long reporterId() {
        return reporterId;
    }

    /** @return only bugs reported on or after this date, or {@code null} */
    public LocalDate createdFrom() {
        return createdFrom;
    }

    /** @return only bugs reported on or before this date, or {@code null} */
    public LocalDate createdTo() {
        return createdTo;
    }

    /** @return {@code true} to leave out closed and rejected bugs */
    public boolean openOnly() {
        return openOnly;
    }

    /** @return the column to order by */
    public SortField sortField() {
        return sortField;
    }

    /** @return {@code true} for ascending order, {@code false} for descending */
    public boolean ascending() {
        return ascending;
    }

    /** Builds {@link BugSearchCriteria}. */
    public static final class Builder {
        private String text;
        private Long projectId;
        private Long moduleId;
        private String moduleName;
        private BugStatus status;
        private Priority priority;
        private Severity severity;
        private Long assigneeId;
        private Long reporterId;
        private LocalDate createdFrom;
        private LocalDate createdTo;
        private boolean openOnly;
        private SortField sortField = SortField.CREATED_AT;
        private boolean ascending;

        private Builder() {
        }

        /**
         * @param text words to find in the title or description; blank means any
         * @return this builder
         */
        public Builder text(String text) {
            this.text = text == null || text.isBlank() ? null : text.trim();
            return this;
        }

        /**
         * @param projectId only bugs in this project
         * @return this builder
         */
        public Builder projectId(Long projectId) {
            this.projectId = projectId;
            return this;
        }

        /**
         * @param moduleId only bugs in this module
         * @return this builder
         */
        public Builder moduleId(Long moduleId) {
            this.moduleId = moduleId;
            return this;
        }

        /**
         * @param moduleName only bugs in modules with this name, in any project; blank means any
         * @return this builder
         */
        public Builder moduleName(String moduleName) {
            this.moduleName = moduleName == null || moduleName.isBlank() ? null : moduleName.trim();
            return this;
        }

        /**
         * @param status only bugs with this status
         * @return this builder
         */
        public Builder status(BugStatus status) {
            this.status = status;
            return this;
        }

        /**
         * @param priority only bugs with this priority
         * @return this builder
         */
        public Builder priority(Priority priority) {
            this.priority = priority;
            return this;
        }

        /**
         * @param severity only bugs with this severity
         * @return this builder
         */
        public Builder severity(Severity severity) {
            this.severity = severity;
            return this;
        }

        /**
         * @param assigneeId only bugs assigned to this user
         * @return this builder
         */
        public Builder assigneeId(Long assigneeId) {
            this.assigneeId = assigneeId;
            return this;
        }

        /**
         * @param reporterId only bugs reported by this user
         * @return this builder
         */
        public Builder reporterId(Long reporterId) {
            this.reporterId = reporterId;
            return this;
        }

        /**
         * @param createdFrom only bugs reported on or after this date
         * @return this builder
         */
        public Builder createdFrom(LocalDate createdFrom) {
            this.createdFrom = createdFrom;
            return this;
        }

        /**
         * @param createdTo only bugs reported on or before this date
         * @return this builder
         */
        public Builder createdTo(LocalDate createdTo) {
            this.createdTo = createdTo;
            return this;
        }

        /**
         * @param openOnly {@code true} to leave out closed and rejected bugs
         * @return this builder
         */
        public Builder openOnly(boolean openOnly) {
            this.openOnly = openOnly;
            return this;
        }

        /**
         * Chooses the order. The default is {@link SortField#CREATED_AT}, newest first.
         *
         * @param field     the column to order by
         * @param ascending {@code true} for ascending, {@code false} for descending
         * @return this builder
         */
        public Builder sortBy(SortField field, boolean ascending) {
            this.sortField = field;
            this.ascending = ascending;
            return this;
        }

        /**
         * @return the immutable criteria
         */
        public BugSearchCriteria build() {
            return new BugSearchCriteria(this);
        }
    }
}
