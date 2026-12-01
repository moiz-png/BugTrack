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
 * An in-app message for a user about a bug: assigned, resolved, closed, reopened, commented on or
 * mentioned (FR-26, FR-27).
 */
@Entity
@Table(name = "notifications", indexes = @Index(name = "idx_notifications_user_read", columnList = "user_id, is_read"))
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User recipient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id", nullable = false)
    private Bug bug;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Required by JPA. */
    protected Notification() {
    }

    /**
     * Creates an unread notification.
     *
     * @param recipient the user to notify
     * @param bug       the bug it is about
     * @param message   the text shown to the user
     */
    public Notification(User recipient, Bug bug, String message) {
        this.recipient = recipient;
        this.bug = bug;
        this.message = message;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /** @return the database id, or {@code null} before the notification is saved */
    public Long getId() {
        return id;
    }

    /** @return the user being notified */
    public User getRecipient() {
        return recipient;
    }

    /** @return the bug the notification is about */
    public Bug getBug() {
        return bug;
    }

    /** @return the text shown to the user */
    public String getMessage() {
        return message;
    }

    /** @return {@code true} once the user has read it */
    public boolean isRead() {
        return read;
    }

    /** @param read {@code true} to mark it as read */
    public void setRead(boolean read) {
        this.read = read;
    }

    /** @return when the notification was created */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Notification other)) {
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
        return "Notification{id=" + id + ", read=" + read + '}';
    }
}
