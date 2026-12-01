package com.bugtrack.command;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Severity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The details of a bug that a user can edit (FR-14), as one value. Two of these, the values before and after an
 * edit, are all that is needed to undo it (FR-37).
 *
 * @param project          the project the bug belongs to
 * @param module           the module, or {@code null}
 * @param title            the summary
 * @param description      what is wrong
 * @param stepsToReproduce how to trigger it
 * @param expectedResult   what should happen, or {@code null}
 * @param actualResult     what happens, or {@code null}
 * @param environment      where it was seen, or {@code null}
 * @param affectedVersion  the version it was found in, or {@code null}
 * @param severity         how badly it affects the software
 * @param priority         how urgently it should be fixed
 */
public record BugFields(Project project, Module module, String title, String description, String stepsToReproduce,
                        String expectedResult, String actualResult, String environment, String affectedVersion,
                        Severity severity, Priority priority) {

    /**
     * Reads the editable details of a bug.
     *
     * @param bug the bug
     * @return its current details
     */
    public static BugFields of(Bug bug) {
        return new BugFields(bug.getProject(), bug.getModule(), bug.getTitle(), bug.getDescription(),
                bug.getStepsToReproduce(), bug.getExpectedResult(), bug.getActualResult(), bug.getEnvironment(),
                bug.getAffectedVersion(), bug.getSeverity(), bug.getPriority());
    }

    /**
     * Writes these details into a bug.
     *
     * @param bug the bug to change
     */
    public void applyTo(Bug bug) {
        bug.setProject(project);
        bug.setModule(module);
        bug.setTitle(title);
        bug.setDescription(description);
        bug.setStepsToReproduce(stepsToReproduce);
        bug.setExpectedResult(expectedResult);
        bug.setActualResult(actualResult);
        bug.setEnvironment(environment);
        bug.setAffectedVersion(affectedVersion);
        bug.setSeverity(severity);
        bug.setPriority(priority);
    }

    /**
     * Lists the details that differ from another set, for the history entry of an edit.
     *
     * @param other the details to compare with
     * @return the names of the changed details, such as "title" or "severity"; empty if nothing differs
     */
    public List<String> differencesFrom(BugFields other) {
        List<String> changed = new ArrayList<>();
        if (!Objects.equals(idOf(project), idOf(other.project))) {
            changed.add("project");
        }
        if (!Objects.equals(idOf(module), idOf(other.module))) {
            changed.add("module");
        }
        add(changed, "title", title, other.title);
        add(changed, "description", description, other.description);
        add(changed, "steps to reproduce", stepsToReproduce, other.stepsToReproduce);
        add(changed, "expected result", expectedResult, other.expectedResult);
        add(changed, "actual result", actualResult, other.actualResult);
        add(changed, "environment", environment, other.environment);
        add(changed, "affected version", affectedVersion, other.affectedVersion);
        add(changed, "severity", severity, other.severity);
        add(changed, "priority", priority, other.priority);
        return changed;
    }

    private static void add(List<String> changed, String name, Object mine, Object theirs) {
        if (!Objects.equals(mine, theirs)) {
            changed.add(name);
        }
    }

    private static Long idOf(Project project) {
        return project == null ? null : project.getId();
    }

    private static Long idOf(Module module) {
        return module == null ? null : module.getId();
    }
}
