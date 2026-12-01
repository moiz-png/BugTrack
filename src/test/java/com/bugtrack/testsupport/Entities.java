package com.bugtrack.testsupport;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import java.lang.reflect.Field;

/**
 * Builds domain objects for unit tests. The entities have no public id setter (ids come from the database), so the
 * id is set by reflection here, which lets service tests run with mocks and no database.
 */
public final class Entities {

    private Entities() {
    }

    /**
     * Sets the {@code id} field of an entity.
     *
     * @param entity the entity
     * @param id     the id to give it
     * @param <T>    the entity type
     * @return the same entity
     */
    public static <T> T withId(T entity, long id) {
        try {
            Field field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
            return entity;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot set the id of " + entity.getClass().getSimpleName(), e);
        }
    }

    /**
     * Creates an active user.
     *
     * @param id   the user's id
     * @param name the user's name; the email is derived from it
     * @param role the user's role
     * @return the user
     */
    public static User user(long id, String name, Role role) {
        User user = new User(name, name.toLowerCase().replace(' ', '.') + "@bugtrack.dev", "hash", role);
        return withId(user, id);
    }

    /**
     * Creates a project.
     *
     * @param id      the project's id
     * @param name    the project's name
     * @param creator who created it
     * @return the project
     */
    public static Project project(long id, String name, User creator) {
        return withId(new Project(name, "A project", "1.0", creator), id);
    }

    /**
     * Creates an unassigned bug in a status.
     *
     * @param id       the bug's id
     * @param project  its project
     * @param reporter who reported it
     * @param status   its status
     * @return the bug
     */
    public static Bug bug(long id, Project project, User reporter, BugStatus status) {
        Bug bug = new Bug(project, reporter, "Bug number " + id + " title", "Description of " + id,
                "1. Do it. 2. See it.", Severity.MAJOR);
        bug.setStatus(status);
        return withId(bug, id);
    }

    /**
     * Creates a bug that is assigned to a developer.
     *
     * @param id       the bug's id
     * @param project  its project
     * @param reporter who reported it
     * @param assignee who it is assigned to
     * @param status   its status
     * @return the bug
     */
    public static Bug bug(long id, Project project, User reporter, User assignee, BugStatus status) {
        Bug bug = bug(id, project, reporter, status);
        bug.setAssignee(assignee);
        return bug;
    }
}
