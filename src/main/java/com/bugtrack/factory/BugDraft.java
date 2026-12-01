package com.bugtrack.factory;

import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;

/**
 * What a user fills in on the report-bug form (FR-09). {@link BugFactory} checks it and turns it into a bug.
 *
 * @param projectId        the project; required
 * @param moduleId         the module of that project, or {@code null}
 * @param affectedVersion  the software version the bug was found in, or {@code null}
 * @param title            the summary; at least 5 characters
 * @param description      what is wrong; required
 * @param stepsToReproduce how to trigger it; required
 * @param expectedResult   what should happen, or {@code null}
 * @param actualResult     what happens, or {@code null}
 * @param environment      where it was seen, or {@code null}
 * @param severity         how badly it affects the software; required
 * @param priority         the priority the reporter suggests, or {@code null} for the default (Medium)
 */
public record BugDraft(long projectId, Long moduleId, String affectedVersion, String title, String description,
                       String stepsToReproduce, String expectedResult, String actualResult, String environment,
                       Severity severity, Priority priority) {
}
