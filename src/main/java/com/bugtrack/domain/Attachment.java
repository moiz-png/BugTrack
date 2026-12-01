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
 * A file attached to a bug, such as a screenshot, log or screen recording (FR-13).
 * Only the path is stored in the database; the file itself lives on disk.
 */
@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attachment_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private User uploadedBy;

    @Column(name = "file_path", nullable = false, length = 500)
    private String filePath;

    @Column(name = "file_type", length = 100)
    private String fileType;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private LocalDateTime uploadedAt;

    /** Required by JPA. */
    protected Attachment() {
    }

    /**
     * Creates an attachment. Use {@link Bug#addAttachment(Attachment)} to attach it to its bug.
     *
     * @param uploadedBy the user who uploaded the file
     * @param filePath   where the file is stored
     * @param fileType   the file type, e.g. {@code image/png}
     */
    public Attachment(User uploadedBy, String filePath, String fileType) {
        this.uploadedBy = uploadedBy;
        this.filePath = filePath;
        this.fileType = fileType;
    }

    @PrePersist
    void onCreate() {
        if (uploadedAt == null) {
            uploadedAt = LocalDateTime.now();
        }
    }

    /** @return the database id, or {@code null} before the attachment is saved */
    public Long getId() {
        return id;
    }

    /** @return the bug this file is attached to */
    public Bug getBug() {
        return bug;
    }

    /**
     * Sets the bug this file is attached to. {@link Bug#addAttachment(Attachment)} calls this; call it directly
     * when the bug came from a repository, because its attachment list is not loaded and cannot be added to.
     *
     * @param bug the owning bug
     */
    public void setBug(Bug bug) {
        this.bug = bug;
    }

    /** @return the user who uploaded the file */
    public User getUploadedBy() {
        return uploadedBy;
    }

    /** @return where the file is stored */
    public String getFilePath() {
        return filePath;
    }

    /** @return the file type */
    public String getFileType() {
        return fileType;
    }

    /** @return when the file was uploaded */
    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Attachment other)) {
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
        return "Attachment{id=" + id + ", filePath=" + filePath + '}';
    }
}
