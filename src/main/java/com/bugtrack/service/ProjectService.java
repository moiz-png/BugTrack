package com.bugtrack.service;

import com.bugtrack.domain.Project;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import java.util.List;

/**
 * Projects with their modules and team members (FR-06 to FR-08). Anyone logged in can read them; only the
 * Admin / PM can create or change them.
 */
public interface ProjectService {

    /**
     * Lists every project, ordered by name, with modules and members loaded.
     *
     * @param actorId the logged-in user
     * @return all projects
     * @throws AuthenticationException if the actor is not logged in
     */
    List<Project> listAll(long actorId);

    /**
     * Finds one project.
     *
     * @param actorId   the logged-in user
     * @param projectId the project
     * @return the project with modules and members loaded
     * @throws AuthenticationException if the actor is not logged in
     * @throws NotFoundException       if there is no such project
     */
    Project get(long actorId, long projectId);

    /**
     * Creates a project, or changes an existing one together with its modules and team members. Modules and
     * members that are not in the draft are removed; bugs of a removed module are kept without a module.
     *
     * @param actorId the Admin / PM saving it
     * @param draft   the project as it should be after saving
     * @return the saved project, with ids filled in
     * @throws PermissionDeniedException if the actor is not an Admin / PM
     * @throws NotFoundException         if the project or a member does not exist
     * @throws ValidationException       if the name is missing or a value is too long
     */
    Project save(long actorId, ProjectDraft draft);
}
