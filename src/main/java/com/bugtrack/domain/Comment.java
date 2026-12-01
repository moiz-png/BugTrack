package com.bugtrack.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A comment on a bug. A comment can be a reply to another comment, and may mention users with
 * {@code @name} (FR-25).
 */
@Entity
@Table(name = "comments")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "comment_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User author;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Comment parent;

    @Column(nullable = false, length = 2000)
    private String body;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "parent", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Comment> replies = new ArrayList<>();

    /** Required by JPA. */
    protected Comment() {
    }

    /**
     * Creates a comment. Use {@link Bug#addComment(Comment)} to attach it to its bug.
     *
     * @param author the user who wrote it
     * @param body   the text
     */
    public Comment(User author, String body) {
        this.author = author;
        this.body = body;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /**
     * Adds a reply to this comment. The reply belongs to the same bug.
     *
     * @param reply the reply to add
     */
    public void addReply(Comment reply) {
        reply.parent = this;
        reply.bug = this.bug;
        replies.add(reply);
    }

    /** @return the database id, or {@code null} before the comment is saved */
    public Long getId() {
        return id;
    }

    /** @return the bug this comment is on */
    public Bug getBug() {
        return bug;
    }

    /**
     * Sets the bug this comment is on. {@link Bug#addComment(Comment)} calls this; call it directly when the bug
     * came from a repository, because its comment list is not loaded and cannot be added to.
     *
     * @param bug the owning bug
     */
    public void setBug(Bug bug) {
        this.bug = bug;
    }

    /**
     * Makes this comment a reply. Call it directly when the parent came from a repository, because its reply list
     * is not loaded; otherwise prefer {@link #addReply(Comment)}.
     *
     * @param parent the comment being replied to, or {@code null} for a top-level comment
     */
    public void setParent(Comment parent) {
        this.parent = parent;
    }

    /** @return the user who wrote the comment */
    public User getAuthor() {
        return author;
    }

    /** @return the comment this one replies to, or {@code null} for a top-level comment */
    public Comment getParent() {
        return parent;
    }

    /** @return the text */
    public String getBody() {
        return body;
    }

    /** @param body the new text */
    public void setBody(String body) {
        this.body = body;
    }

    /** @return when the comment was written */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** @return the replies to this comment */
    public List<Comment> getReplies() {
        return replies;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Comment other)) {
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
        return "Comment{id=" + id + ", author=" + (author == null ? null : author.getName()) + '}';
    }
}
