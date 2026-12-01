package com.bugtrack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A component of a project, such as "Login" or "Reports". A bug can optionally be filed against one (FR-07, FR-09).
 */
@Entity
@Table(name = "modules")
public class Module {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "module_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false, length = 100)
    private String name;

    /** Required by JPA. */
    protected Module() {
    }

    /**
     * Creates a module. Use {@link Project#addModule(Module)} to attach it to its project.
     *
     * @param name the module name
     */
    public Module(String name) {
        this.name = name;
    }

    /** @return the database id, or {@code null} before the module is saved */
    public Long getId() {
        return id;
    }

    /** @return the project this module belongs to */
    public Project getProject() {
        return project;
    }

    /** @param project the owning project (set by {@link Project#addModule(Module)}) */
    void setProject(Project project) {
        this.project = project;
    }

    /** @return the module name */
    public String getName() {
        return name;
    }

    /** @param name the new module name */
    public void setName(String name) {
        this.name = name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Module other)) {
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
        return "Module{id=" + id + ", name=" + name + '}';
    }
}
