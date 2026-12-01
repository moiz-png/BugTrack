package com.bugtrack.ui.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.ui.model.BugDraft;
import com.bugtrack.ui.model.BugFilter;
import com.bugtrack.ui.model.BugView;
import com.bugtrack.ui.model.OfflineExportView;
import com.bugtrack.ui.model.UserView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Offline export (FR-35) and undo (FR-37) on the sample data backend.
 */
class FakeBackendTest {

    @TempDir
    Path tempDir;

    private FakeBackend backend;
    private UserView admin;
    private UserView tester;

    @BeforeEach
    void setUp() {
        backend = new FakeBackend();
        admin = backend.login("admin@bugtrack.dev", "password").orElseThrow();
        tester = backend.login("qa@bugtrack.dev", "password").orElseThrow();
    }

    private BugView firstOpenBug() {
        return backend.findBugs(BugFilter.all()).stream().filter(b -> b.getStatus().isOpen()).findFirst()
                .orElseThrow();
    }

    private static BugDraft withTitle(BugView bug, String title) {
        return new BugDraft(bug.getProjectId(), bug.getModule(), bug.getVersion(), title, bug.getDescription(),
                bug.getSteps(), bug.getExpected(), bug.getActual(), bug.getEnvironment(), bug.getSeverity(),
                bug.getPriority(), bug.getAttachments());
    }

    @Test
    void exportedBugsOpenReadOnlyInTheSameFormat() throws IOException {
        List<BugView> bugs = backend.findBugs(BugFilter.all());
        File file = tempDir.resolve("bugs.ser").toFile();

        backend.exportOfflineBugs(List.of(bugs.get(0).getId(), bugs.get(1).getId()), admin, file);
        OfflineExportView export = backend.openOfflineExport(file);

        assertEquals(2, export.bugs().size());
        assertEquals(bugs.get(0).getTitle(), export.bugs().get(0).title());
        assertTrue(export.bugs().get(0).details().contains("Status: "));
        assertTrue(export.exportedBy().startsWith(admin.getName()));
    }

    @Test
    void exportingNothingIsRefused() {
        File file = tempDir.resolve("empty.ser").toFile();

        assertThrows(RuntimeException.class, () -> backend.exportOfflineBugs(List.of(), admin, file));
    }

    @Test
    void aFileThatIsNotAnExportIsRefused() throws IOException {
        File junk = tempDir.resolve("junk.ser").toFile();
        java.nio.file.Files.writeString(junk.toPath(), "not a snapshot");

        assertThrows(IOException.class, () -> backend.openOfflineExport(junk));
    }

    @Test
    void undoRestoresTheLastEditAndThenHasNothingLeft() {
        BugView bug = firstOpenBug();
        String original = bug.getTitle();
        backend.updateBug(bug.getId(), withTitle(bug, "A new title for this bug"), admin);

        BugView restored = backend.undoLastEdit(admin).orElseThrow();

        assertEquals(original, restored.getTitle());
        assertTrue(backend.undoLastEdit(admin).isEmpty());
    }

    @Test
    void undoIsPerUserAndClearedOnLogout() {
        BugView bug = firstOpenBug();
        backend.updateBug(bug.getId(), withTitle(bug, "Edited by the admin"), admin);

        assertTrue(backend.undoLastEdit(tester).isEmpty());
        backend.logout(admin);
        assertTrue(backend.undoLastEdit(admin).isEmpty());
    }
}
