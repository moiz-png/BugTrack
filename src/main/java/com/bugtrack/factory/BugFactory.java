package com.bugtrack.factory;

import com.bugtrack.command.BugFields;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.User;
import com.bugtrack.exception.ValidationException;

/**
 * Builds and edits bugs, and is the one place that knows the rules for a bug's fields (Factory pattern, FR-09,
 * FR-10): which are required, how long they may be, and what a new bug starts with. A new bug is always New with
 * priority Medium unless the reporter suggested one (FR-12).
 *
 * <p>The limits match the columns in {@code schema.sql}, so a user sees a clear message instead of a database
 * error.</p>
 */
public final class BugFactory {

    /** The shortest title accepted (FR-10). */
    public static final int MIN_TITLE_LENGTH = 5;

    private BugFactory() {
    }

    /**
     * Creates a new bug from a filled-in form.
     *
     * @param draft    the form contents
     * @param reporter who reports it
     * @param project  the project it belongs to
     * @param module   the module, or {@code null}
     * @return a new, unsaved bug in status New
     * @throws ValidationException if a required field is missing or any field is invalid
     */
    public static Bug create(BugDraft draft, User reporter, Project project, Module module) {
        BugFields fields = fieldsFrom(draft, project, module, draft.priority() == null ? Priority.MEDIUM : draft.priority());
        Bug bug = new Bug(fields.project(), reporter, fields.title(), fields.description(),
                fields.stepsToReproduce(), fields.severity());
        fields.applyTo(bug);
        return bug;
    }

    /**
     * Works out a bug's details after an edit, without changing the bug. Only the Admin's priority counts; when
     * someone else edits, the priority stays as it was (FR-12).
     *
     * @param current          the bug's details now
     * @param draft            the edited form
     * @param project          the project the edited bug belongs to
     * @param module           the module, or {@code null}
     * @param mayChangePriority {@code true} if the editor's priority choice is final (the Admin / PM)
     * @return the details after the edit
     * @throws ValidationException if a required field is missing or any field is invalid
     */
    public static BugFields edit(BugFields current, BugDraft draft, Project project, Module module,
                                 boolean mayChangePriority) {
        Priority priority = mayChangePriority && draft.priority() != null ? draft.priority() : current.priority();
        return fieldsFrom(draft, project, module, priority);
    }

    private static BugFields fieldsFrom(BugDraft draft, Project project, Module module, Priority priority) {
        if (project == null) {
            throw new ValidationException("Select a project for the bug.");
        }
        if (module != null && !module.getProject().getId().equals(project.getId())) {
            throw new ValidationException("The module " + module.getName() + " does not belong to the project "
                    + project.getName() + ".");
        }
        String title = required(draft.title(), "title", 200);
        if (title.length() < MIN_TITLE_LENGTH) {
            throw new ValidationException("The title must be at least " + MIN_TITLE_LENGTH + " characters.");
        }
        String description = required(draft.description(), "description", 4000);
        String steps = required(draft.stepsToReproduce(), "steps to reproduce", 4000);
        if (draft.severity() == null) {
            throw new ValidationException("Choose a severity.");
        }
        return new BugFields(project, module, title, description, steps,
                optional(draft.expectedResult(), "expected result", 1000),
                optional(draft.actualResult(), "actual result", 1000),
                optional(draft.environment(), "environment", 200),
                optional(draft.affectedVersion(), "version", 50),
                draft.severity(), priority);
    }

    private static String required(String value, String name, int max) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new ValidationException("The " + name + " is required.");
        }
        return limited(text, name, max);
    }

    private static String optional(String value, String name, int max) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? null : limited(text, name, max);
    }

    private static String limited(String text, String name, int max) {
        if (text.length() > max) {
            throw new ValidationException("The " + name + " must be at most " + max + " characters.");
        }
        return text;
    }
}
