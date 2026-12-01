package com.bugtrack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * The fix a developer submits for a bug: root cause, description and commit or build reference (FR-19).
 * A bug that is reopened and fixed again gets another resolution, so the history is kept.
 */
@Entity
@Table(name = "resolutions")
public class Resolution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "resolution_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resolved_by", nullable = false)
    private User resolvedBy;

    @Column(name = "root_cause", nullable = false, length = 2000)
    private String rootCause;

    @Column(name = "fix_description", nullable = false, length = 2000)
    private String fixDescription;

    @Column(name = "commit_ref", length = 100)
    private String commitRef;

    @Column(name = "resolved_at", nullable = false, updatable = false)
    private LocalDateTime resolvedAt;

    /** Required by JPA. */
    protected Resolution() {
    }

    /**
     * Creates a resolution. Use {@link Bug#addResolution(Resolution)} to attach it to its bug.
     *
     * @param resolvedBy     the developer who fixed the bug
     * @param rootCause      why the bug happened
     * @param fixDescription what was changed to fix it
     * @param commitRef      the commit or build that contains the fix
     */
    public Resolution(User resolvedBy, String rootCause, String fixDescription, String commitRef) {
        this.resolvedBy = resolvedBy;
        this.rootCause = rootCause;
        this.fixDescription = fixDescription;
        this.commitRef = commitRef;
    }

    @PrePersist
    void onCreate() {
        if (resolvedAt == null) {
            resolvedAt = LocalDateTime.now();
        }
    }

    /** @return the database id, or {@code null} before the resolution is saved */
    public Long getId() {
        return id;
    }

    /** @return the bug this fix belongs to */
    public Bug getBug() {
        return bug;
    }

    /**
     * Sets the bug this fix belongs to. {@link Bug#addResolution(Resolution)} calls this; call it directly when
     * the bug came from a repository, because its resolution list is not loaded and cannot be added to.
     *
     * @param bug the owning bug
     */
    public void setBug(Bug bug) {
        this.bug = bug;
    }

    /** @return the developer who fixed the bug */
    public User getResolvedBy() {
        return resolvedBy;
    }

    /** @return why the bug happened */
    public String getRootCause() {
        return rootCause;
    }

    /** @return what was changed to fix it */
    public String getFixDescription() {
        return fixDescription;
    }

    /** @return the commit or build reference */
    public String getCommitRef() {
        return commitRef;
    }

    /** @return when the fix was submitted */
    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Resolution other)) {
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
        return "Resolution{id=" + id + ", commitRef=" + commitRef + '}';
    }
}
