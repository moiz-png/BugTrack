package com.bugtrack.factory;

import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static com.bugtrack.testsupport.Entities.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bugtrack.command.BugFields;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.exception.ValidationException;
import org.junit.jupiter.api.Test;

class BugFactoryTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);
    private final Project project = project(10, "Desktop", admin);

    private static BugDraft draft(String title, String description, String steps, Severity severity,
                                  Priority priority) {
        return new BugDraft(10, null, "1.0", title, description, steps, "expected", "actual", "Windows 11",
                severity, priority);
    }

    private BugDraft valid() {
        return draft("Login button does nothing", "Nothing happens", "Click Login", Severity.MAJOR, null);
    }

    private ValidationException refused(BugDraft draft) {
        return assertThrows(ValidationException.class, () -> BugFactory.create(draft, tester, project, null));
    }

    // ----- creating -----

    @Test
    void aNewBugStartsNewWithPriorityMediumAndTheReporter() {
        Bug bug = BugFactory.create(valid(), tester, project, null);

        assertEquals(BugStatus.NEW, bug.getStatus());
        assertEquals(Priority.MEDIUM, bug.getPriority());
        assertSame(tester, bug.getReporter());
        assertSame(project, bug.getProject());
        assertNull(bug.getAssignee());
        assertEquals(0, bug.getReopenCount());
    }

    @Test
    void theReportersSuggestedPriorityIsKept() {
        Bug bug = BugFactory.create(draft("Login button does nothing", "d", "s", Severity.MAJOR, Priority.HIGH),
                tester, project, null);

        assertEquals(Priority.HIGH, bug.getPriority());
    }

    @Test
    void allTheFormFieldsAreCopiedAndTrimmed() {
        BugDraft draft = new BugDraft(10, null, " 2.1 ", "  Login button does nothing  ", " Nothing happens ",
                " Click Login ", " It logs in ", " Nothing ", " Windows 11 ", Severity.CRITICAL, null);

        Bug bug = BugFactory.create(draft, tester, project, null);

        assertEquals("Login button does nothing", bug.getTitle());
        assertEquals("Nothing happens", bug.getDescription());
        assertEquals("Click Login", bug.getStepsToReproduce());
        assertEquals("It logs in", bug.getExpectedResult());
        assertEquals("Nothing", bug.getActualResult());
        assertEquals("Windows 11", bug.getEnvironment());
        assertEquals("2.1", bug.getAffectedVersion());
        assertEquals(Severity.CRITICAL, bug.getSeverity());
    }

    @Test
    void optionalFieldsLeftBlankBecomeNull() {
        BugDraft draft = new BugDraft(10, null, "  ", "Login button does nothing", "d", "s", "", null, "   ",
                Severity.MINOR, null);

        Bug bug = BugFactory.create(draft, tester, project, null);

        assertNull(bug.getExpectedResult());
        assertNull(bug.getActualResult());
        assertNull(bug.getEnvironment());
        assertNull(bug.getAffectedVersion());
    }

    @Test
    void aModuleOfTheProjectIsAccepted() {
        Module login = withId(new Module("Login"), 3);
        project.addModule(login);

        Bug bug = BugFactory.create(valid(), tester, project, login);

        assertSame(login, bug.getModule());
    }

    // ----- the rules of FR-10 -----

    @Test
    void aProjectIsRequired() {
        assertEquals("Select a project for the bug.", assertThrows(ValidationException.class,
                () -> BugFactory.create(valid(), tester, null, null)).getMessage());
    }

    @Test
    void theTitleNeedsAtLeastFiveCharacters() {
        assertEquals("The title must be at least 5 characters.",
                refused(draft("Bug", "d", "s", Severity.MINOR, null)).getMessage());
        assertEquals("The title must be at least 5 characters.",
                refused(draft("  abcd  ", "d", "s", Severity.MINOR, null)).getMessage());
        BugFactory.create(draft("abcde", "d", "s", Severity.MINOR, null), tester, project, null);
    }

    @Test
    void theTitleDescriptionAndStepsAreRequired() {
        assertEquals("The title is required.", refused(draft(null, "d", "s", Severity.MINOR, null)).getMessage());
        assertEquals("The title is required.", refused(draft("   ", "d", "s", Severity.MINOR, null)).getMessage());
        assertEquals("The description is required.",
                refused(draft("A fine title", " ", "s", Severity.MINOR, null)).getMessage());
        assertEquals("The steps to reproduce is required.",
                refused(draft("A fine title", "d", null, Severity.MINOR, null)).getMessage());
    }

    @Test
    void aSeverityIsRequired() {
        assertEquals("Choose a severity.", refused(draft("A fine title", "d", "s", null, null)).getMessage());
    }

    @Test
    void fieldsLongerThanTheDatabaseAllowsAreRefusedWithAClearMessage() {
        assertEquals("The title must be at most 200 characters.",
                refused(draft("x".repeat(201), "d", "s", Severity.MINOR, null)).getMessage());
        assertEquals("The description must be at most 4000 characters.",
                refused(draft("A fine title", "x".repeat(4001), "s", Severity.MINOR, null)).getMessage());
        assertEquals("The steps to reproduce must be at most 4000 characters.",
                refused(draft("A fine title", "d", "x".repeat(4001), Severity.MINOR, null)).getMessage());
        assertEquals("The expected result must be at most 1000 characters.",
                refused(new BugDraft(10, null, null, "A fine title", "d", "s", "x".repeat(1001), null, null,
                        Severity.MINOR, null)).getMessage());
        assertEquals("The environment must be at most 200 characters.",
                refused(new BugDraft(10, null, null, "A fine title", "d", "s", null, null, "x".repeat(201),
                        Severity.MINOR, null)).getMessage());
        assertEquals("The version must be at most 50 characters.",
                refused(new BugDraft(10, null, "x".repeat(51), "A fine title", "d", "s", null, null, null,
                        Severity.MINOR, null)).getMessage());
        BugFactory.create(draft("x".repeat(200), "d", "s", Severity.MINOR, null), tester, project, null);
    }

    @Test
    void aModuleOfAnotherProjectIsRefused() {
        Project other = project(11, "Portal", admin);
        Module foreign = withId(new Module("Fees"), 9);
        other.addModule(foreign);

        ValidationException e = assertThrows(ValidationException.class,
                () -> BugFactory.create(valid(), tester, project, foreign));

        assertEquals("The module Fees does not belong to the project Desktop.", e.getMessage());
    }

    // ----- editing -----

    private BugFields current() {
        return BugFields.of(BugFactory.create(
                draft("Login button does nothing", "d", "s", Severity.MINOR, Priority.LOW), tester, project, null));
    }

    @Test
    void anEditByTheAdminMayChangeThePriority() {
        BugFields edited = BugFactory.edit(current(), draft("Login button does nothing", "d", "s", Severity.MINOR,
                Priority.CRITICAL), project, null, true);

        assertEquals(Priority.CRITICAL, edited.priority());
    }

    @Test
    void anEditBySomeoneElseKeepsThePriorityItHad() {
        BugFields edited = BugFactory.edit(current(), draft("Login button does nothing", "d", "s", Severity.MINOR,
                Priority.CRITICAL), project, null, false);

        assertEquals(Priority.LOW, edited.priority(), "only the Admin's priority is final (FR-12)");
    }

    @Test
    void anAdminEditWithoutAPriorityKeepsTheOldOne() {
        BugFields edited = BugFactory.edit(current(), draft("Login button does nothing", "d", "s", Severity.MINOR,
                null), project, null, true);

        assertEquals(Priority.LOW, edited.priority());
    }

    @Test
    void anEditIsValidatedLikeANewBug() {
        assertThrows(ValidationException.class, () -> BugFactory.edit(current(),
                draft("Bug", "d", "s", Severity.MINOR, null), project, null, true));
    }

    @Test
    void anEditDoesNotChangeTheBugItWasComputedFrom() {
        BugFields before = current();

        BugFactory.edit(before, draft("A completely new title", "other", "steps", Severity.BLOCKER, null),
                project, null, true);

        assertEquals("Login button does nothing", before.title());
        assertEquals(Severity.MINOR, before.severity());
    }
}
