package com.bugtrack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * One entry in a bug's change history: who did what, the old and new value, and when (FR-28, NFR-16).
 * Entries are never edited after they are saved, so the entity has no setters.
 */
@Entity
@Table(name = "activity_log", indexes = @Index(name = "idx_activity_log_bug", columnList = "bug_id"))
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User actor;

    @Column(nullable = false, length = 100, updatable = false)
    private String action;

    @Column(name = "old_value", length = 1000, updatable = false)
    private String oldValue;

    @Column(name = "new_value", length = 1000, updatable = false)
    private String newValue;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private LocalDateTime timestamp;

    /** Required by JPA. */
    protected ActivityLog() {
    }

    /**
     * Creates a history entry stamped with the current time.
     *
     * @param bug      the bug that changed
     * @param actor    the user who made the change
     * @param action   what happened, e.g. "STATUS_CHANGED"
     * @param oldValue the value before the change, or {@code null}
     * @param newValue the value after the change, or {@code null}
     */
    public ActivityLog(Bug bug, User actor, String action, String oldValue, String newValue) {
        this.bug = bug;
        this.actor = actor;
        this.action = action;
        this.oldValue = oldValue;
        this.newValue = newValue;
    }

    @PrePersist
    void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
    }

    /** @return the database id, or {@code null} before the entry is saved */
    public Long getId() {
        return id;
    }

    /** @return the bug that changed */
    public Bug getBug() {
        return bug;
    }

    /** @return the user who made the change */
    public User getActor() {
        return actor;
    }

    /** @return what happened */
    public String getAction() {
        return action;
    }

    /** @return the value before the change, or {@code null} */
    public String getOldValue() {
        return oldValue;
    }

    /** @return the value after the change, or {@code null} */
    public String getNewValue() {
        return newValue;
    }

    /** @return when the change happened */
    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ActivityLog other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "ActivityLog{id=" + id + ", action=" + action + ", " + oldValue + " -> " + newValue + '}';
    }
}
