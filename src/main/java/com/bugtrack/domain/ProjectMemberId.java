package com.bugtrack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/**
 * The composite primary key of {@link ProjectMember}: one row per user per project.
 */
@Embeddable
public class ProjectMemberId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "user_id")
    private Long userId;

    /** Required by JPA. */
    protected ProjectMemberId() {
    }

    /**
     * Creates a key.
     *
     * @param projectId the project's id
     * @param userId    the user's id
     */
    public ProjectMemberId(Long projectId, Long userId) {
        this.projectId = projectId;
        this.userId = userId;
    }

    /** @return the project's id */
    public Long getProjectId() {
        return projectId;
    }

    /** @return the user's id */
    public Long getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ProjectMemberId other)) {
            return false;
        }
        return Objects.equals(projectId, other.projectId) && Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(projectId, userId);
    }
}
