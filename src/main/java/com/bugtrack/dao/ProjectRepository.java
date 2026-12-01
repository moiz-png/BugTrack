package com.bugtrack.dao;

import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes {@link Project projects}. A project owns its modules and team members, so they are loaded with
 * it and saved through it: add or remove them on the {@code Project}, then call {@link #save(Project)}.
 */
public interface ProjectRepository {

    /**
     * Finds a project with its modules and members loaded.
     *
     * @param id the project's id
     * @return the project, or empty if there is none
     */
    Optional<Project> findById(long id);

    /**
     * Lists all projects, ordered by name, with modules and members loaded.
     *
     * @return every project
     */
    List<Project> findAll();

    /**
     * Lists the projects a user is a team member of, ordered by name.
     *
     * @param userId the user's id
     * @return the user's projects
     */
    List<Project> findByMember(long userId);

    /**
     * Finds a module of any project.
     *
     * @param moduleId the module's id
     * @return the module, or empty if there is none
     */
    Optional<Module> findModuleById(long moduleId);

    /**
     * Saves a project together with its modules and members. Modules and members removed from the project are
     * deleted.
     *
     * @param project the project to save
     * @return the saved project, with ids filled in. Use the returned object from now on.
     */
    Project save(Project project);

    /**
     * Deletes a project with its modules and members. Fails if bugs still belong to it.
     *
     * @param project the project to delete
     */
    void delete(Project project);
}
