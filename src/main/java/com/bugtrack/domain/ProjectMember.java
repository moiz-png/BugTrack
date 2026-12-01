package com.bugtrack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.util.Objects;

/**
 * Membership of a user in a project (FR-08). The primary key is the pair (project, user).
 */
@Entity
@Table(name = "project_members")
public class ProjectMember {

    @EmbeddedId
    private ProjectMemberId id = new ProjectMemberId();

    @MapsId("projectId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "project_role", length = 50)
    private String projectRole;

    /** Required by JPA. */
    protected ProjectMember() {
    }

    /**
     * Creates a membership. Prefer {@link Project#addMember(User, String)}.
     *
     * @param project     the project
     * @param user        the member
     * @param projectRole the member's role inside the project, e.g. "Lead developer"
     */
    ProjectMember(Project project, User user, String projectRole) {
        this.project = project;
        this.user = user;
        this.projectRole = projectRole;
        this.id = new ProjectMemberId(project.getId(), user.getId());
    }

    /** @return the composite key */
    public ProjectMemberId getId() {
        return id;
    }

    /** @return the project */
    public Project getProject() {
        return project;
    }

    /** @return the member */
    public User getUser() {
        return user;
    }

    /** @return the member's role inside the project */
    public String getProjectRole() {
        return projectRole;
    }

    /** @param projectRole the new role inside the project */
    public void setProjectRole(String projectRole) {
        this.projectRole = projectRole;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ProjectMember other)) {
            return false;
        }
        return Objects.equals(project, other.getProject()) && Objects.equals(user, other.getUser());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
