package com.bugtrack.command;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static com.bugtrack.testsupport.Entities.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.BugRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.exception.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommandTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final Project project = project(10, "Desktop", admin);

    private BugRepository bugs;
    private Bug stored;

    @BeforeEach
    void setUp() {
        bugs = mock(BugRepository.class);
        stored = bug(7, project, admin, BugStatus.NEW);
        stored.setTitle("The original title");
        stored.setSeverity(Severity.MINOR);
        stored.setPriority(Priority.LOW);
        when(bugs.findById(7)).thenReturn(Optional.of(stored));
        when(bugs.save(any(Bug.class))).thenAnswer(call -> call.getArgument(0));
    }

    private BugFields after() {
        BugFields before = BugFields.of(stored);
        return new BugFields(before.project(), before.module(), "A better title", before.description(),
                before.stepsToReproduce(), before.expectedResult(), before.actualResult(), before.environment(),
                before.affectedVersion(), Severity.BLOCKER, Priority.HIGH);
    }

    // ----- BugFields -----

    @Test
    void bugFieldsReadAndWriteEveryEditableDetail() {
        BugFields fields = BugFields.of(stored);
        Bug other = bug(8, project, admin, BugStatus.NEW);

        fields.applyTo(other);

        assertEquals("The original title", other.getTitle());
        assertEquals(Severity.MINOR, other.getSeverity());
        assertEquals(Priority.LOW, other.getPriority());
        assertSame(project, other.getProject());
    }

    @Test
    void differencesNameTheChangedDetails() {
        BugFields before = BugFields.of(stored);

        assertEquals(List.of("title", "severity", "priority"), after().differencesFrom(before));
        assertTrue(before.differencesFrom(before).isEmpty());
    }

    @Test
    void differencesIncludeModuleAndProjectChanges() {
        BugFields before = BugFields.of(stored);
        Module module = withId(new Module("Login"), 3);
        Project other = project(11, "Portal", admin);
        BugFields moved = new BugFields(other, module, before.title(), before.description(),
                before.stepsToReproduce(), "expected", "actual", "env", "2.0", before.severity(), before.priority());

        assertEquals(List.of("project", "module", "expected result", "actual result", "environment",
                "affected version"), moved.differencesFrom(before));
    }

    // ----- EditBugCommand -----

    @Test
    void executeSavesTheNewDetailsAndUndoRestoresTheOldOnes() {
        BugFields before = BugFields.of(stored);
        EditBugCommand command = new EditBugCommand(bugs, 7, before, after());

        command.execute();
        assertEquals("A better title", stored.getTitle());
        assertEquals(Severity.BLOCKER, stored.getSeverity());

        command.undo();
        assertEquals("The original title", stored.getTitle());
        assertEquals(Severity.MINOR, stored.getSeverity());
        assertEquals(Priority.LOW, stored.getPriority());
        verify(bugs, org.mockito.Mockito.times(2)).save(stored);
    }

    @Test
    void undoDoesNotTouchWhatChangedInTheMeantime() {
        BugFields before = BugFields.of(stored);
        EditBugCommand command = new EditBugCommand(bugs, 7, before, after());
        command.execute();
        stored.setStatus(BugStatus.IN_PROGRESS);          // someone moved the bug on after the edit

        command.undo();

        assertEquals(BugStatus.IN_PROGRESS, stored.getStatus(), "only the edited details are restored");
        assertEquals("The original title", stored.getTitle());
    }

    @Test
    void aCommandOnABugThatNoLongerExistsFails() {
        when(bugs.findById(7)).thenReturn(Optional.empty());
        EditBugCommand command = new EditBugCommand(bugs, 7, BugFields.of(stored), after());

        assertThrows(NotFoundException.class, command::execute);
    }

    @Test
    void theCommandDescribesWhatItChanged() {
        EditBugCommand command = new EditBugCommand(bugs, 7, BugFields.of(stored), after());

        assertEquals("title, severity, priority", command.description());
        assertEquals(7, command.bugId());
    }

    // ----- CommandHistory -----

    private static EditCommand recording(List<String> log, String name) {
        return new EditCommand() {
            @Override
            public void execute() {
                log.add("do " + name);
            }

            @Override
            public void undo() {
                log.add("undo " + name);
            }

            @Override
            public String description() {
                return name;
            }
        };
    }

    @Test
    void runExecutesAndRemembersTheCommand() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory();

        history.run(recording(log, "a"));

        assertEquals(List.of("do a"), log);
        assertTrue(history.canUndo());
        assertEquals("a", history.peek().orElseThrow().description());
    }

    @Test
    void undoGoesBackwardsOneCommandAtATime() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory();
        history.run(recording(log, "a"));
        history.run(recording(log, "b"));

        assertEquals("b", history.undoLast().orElseThrow().description());
        assertEquals("a", history.undoLast().orElseThrow().description());
        assertTrue(history.undoLast().isEmpty(), "nothing left to undo");

        assertEquals(List.of("do a", "do b", "undo b", "undo a"), log);
        assertFalse(history.canUndo());
    }

    @Test
    void aCommandThatFailsToRunIsNotRemembered() {
        CommandHistory history = new CommandHistory();
        EditCommand failing = mock(EditCommand.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(failing).execute();

        assertThrows(IllegalStateException.class, () -> history.run(failing));

        assertFalse(history.canUndo());
    }

    @Test
    void aCommandThatFailsToUndoStaysInTheHistory() {
        CommandHistory history = new CommandHistory();
        EditCommand command = mock(EditCommand.class);
        history.run(command);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(command).undo();

        assertThrows(IllegalStateException.class, history::undoLast);

        assertTrue(history.canUndo());
    }

    @Test
    void onlyTheMostRecentCommandsAreKept() {
        CommandHistory history = new CommandHistory();
        for (int i = 0; i < CommandHistory.LIMIT + 5; i++) {
            history.run(recording(new ArrayList<>(), "c" + i));
        }

        int undone = 0;
        while (history.undoLast().isPresent()) {
            undone++;
        }

        assertEquals(CommandHistory.LIMIT, undone);
    }

    @Test
    void clearAndDiscardForgetCommandsWithoutUndoingThem() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory();
        history.run(recording(log, "a"));
        history.run(recording(log, "b"));

        history.discardLast();
        assertEquals("a", history.peek().orElseThrow().description());
        history.clear();

        assertFalse(history.canUndo());
        assertEquals(List.of("do a", "do b"), log, "nothing was undone");
        verify(mock(EditCommand.class), never()).undo();
    }
}
