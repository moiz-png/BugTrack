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
 * A software project that bugs are reported against (FR-06). It owns its modules and its team members.
 */
@Entity
@Table(name = "projects")
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "project_id")
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(length = 50)
    private String version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Module> modules = new ArrayList<>();

    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectMember> members = new ArrayList<>();

    /** Required by JPA. */
    protected Project() {
    }

    /**
     * Creates a project.
     *
     * @param name        the project name
     * @param description a short description
     * @param version     the current version number
     * @param createdBy   the Admin who created it
     */
    public Project(String name, String description, String version, User createdBy) {
        this.name = name;
        this.description = description;
        this.version = version;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /**
     * Adds a module (component) to this project (FR-07).
     *
     * @param module the module to add
     */
    public void addModule(Module module) {
        module.setProject(this);
        modules.add(module);
    }

    /**
     * Removes a module from this project (FR-07).
     *
     * @param module the module to remove
     */
    public void removeModule(Module module) {
        modules.remove(module);
        module.setProject(null);
    }

    /**
     * Adds a team member to this project (FR-08).
     *
     * @param user        the user to add
     * @param projectRole the user's role inside the project, e.g. "Lead developer"
     * @return the new membership
     */
    public ProjectMember addMember(User user, String projectRole) {
        ProjectMember member = new ProjectMember(this, user, projectRole);
        members.add(member);
        return member;
    }

    /**
     * Removes a team member from this project (FR-08).
     *
     * @param user the user to remove
     */
    public void removeMember(User user) {
        members.removeIf(m -> m.getUser().equals(user));
    }

    /** @return the database id, or {@code null} before the project is saved */
    public Long getId() {
        return id;
    }

    /** @return the project name */
    public String getName() {
        return name;
    }

    /** @param name the new project name */
    public void setName(String name) {
        this.name = name;
    }

    /** @return the description */
    public String getDescription() {
        return description;
    }

    /** @param description the new description */
    public void setDescription(String description) {
        this.description = description;
    }

    /** @return the current version number */
    public String getVersion() {
        return version;
    }

    /** @param version the new version number */
    public void setVersion(String version) {
        this.version = version;
    }

    /** @return the Admin who created the project */
    public User getCreatedBy() {
        return createdBy;
    }

    /** @return when the project was created */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** @return the project's modules */
    public List<Module> getModules() {
        return modules;
    }

    /** @return the project's team members */
    public List<ProjectMember> getMembers() {
        return members;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Project other)) {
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
        return "Project{id=" + id + ", name=" + name + '}';
    }
}
