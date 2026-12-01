package com.bugtrack.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsStoreTest {

    @TempDir
    Path tempDir;

    private SettingsStore store;

    @BeforeEach
    void createStore() {
        store = new SettingsStore(tempDir.resolve("profile"));
    }

    private static UserSettings customSettings() {
        UserSettings settings = new UserSettings();
        settings.setTheme(Theme.DARK);
        settings.setDefaultProjectId(7L);
        settings.setPageSize(50);
        settings.setTableLayout(new TableLayout(List.of("Priority", "Title", "Status"), Set.of("Reporter"),
                Map.of("Title", 320.5, "Status", 110.0), "Priority", false));
        settings.getSavedSearches().put("My open bugs", SavedSearch.from(BugSearchCriteria.builder()
                .assigneeId(2L).openOnly(true).build()));
        settings.getSavedSearches().put("Critical this week", SavedSearch.from(BugSearchCriteria.builder()
                .text("login").projectId(1L).priority(Priority.CRITICAL).severity(Severity.BLOCKER)
                .status(BugStatus.IN_PROGRESS).createdFrom(LocalDate.of(2026, 11, 24))
                .createdTo(LocalDate.of(2026, 12, 1)).build()));
        return settings;
    }

    // ----- restoring -----

    @Test
    void aNewUserGetsTheDefaults() {
        UserSettings settings = store.load(42);

        assertEquals(Theme.LIGHT, settings.getTheme());
        assertNull(settings.getDefaultProjectId());
        assertEquals(20, settings.getPageSize());
        assertEquals(TableLayout.defaults(), settings.getTableLayout());
        assertTrue(settings.getSavedSearches().isEmpty());
        assertFalse(Files.exists(tempDir.resolve("profile")), "loading does not create the folder");
    }

    @Test
    void settingsComeBackExactlyAsTheyWereSaved() throws IOException {
        UserSettings saved = customSettings();

        store.save(1, saved);
        UserSettings restored = store.load(1);

        assertEquals(saved, restored);
        assertEquals(List.of("My open bugs", "Critical this week"), List.copyOf(restored.getSavedSearches().keySet()),
                "saved searches keep their order");
        assertEquals(List.of("Priority", "Title", "Status"), restored.getTableLayout().columnOrder());
        assertEquals(Set.of("Reporter"), restored.getTableLayout().hiddenColumns());
        assertEquals(320.5, restored.getTableLayout().columnWidths().get("Title"));
        assertFalse(restored.getTableLayout().sortAscending());
    }

    @Test
    void theSavedSearchesCanBeUsedAgain() throws IOException {
        store.save(1, customSettings());

        SavedSearch search = store.load(1).getSavedSearches().get("Critical this week");
        BugSearchCriteria criteria = search.toCriteria();

        assertEquals("login", criteria.text());
        assertEquals(1L, criteria.projectId());
        assertEquals(Priority.CRITICAL, criteria.priority());
        assertEquals(Severity.BLOCKER, criteria.severity());
        assertEquals(BugStatus.IN_PROGRESS, criteria.status());
        assertEquals(LocalDate.of(2026, 11, 24), criteria.createdFrom());
        assertEquals(LocalDate.of(2026, 12, 1), criteria.createdTo());
        assertFalse(criteria.openOnly());
    }

    @Test
    void eachUserHasTheirOwnFile() throws IOException {
        UserSettings dark = new UserSettings();
        dark.setTheme(Theme.DARK);
        UserSettings bigPages = new UserSettings();
        bigPages.setPageSize(100);

        store.save(1, dark);
        store.save(2, bigPages);

        assertEquals(Theme.DARK, store.load(1).getTheme());
        assertEquals(20, store.load(1).getPageSize());
        assertEquals(Theme.LIGHT, store.load(2).getTheme());
        assertEquals(100, store.load(2).getPageSize());
        assertNotEquals(store.fileFor(1), store.fileFor(2));
    }

    // ----- saving -----

    @Test
    void savingCreatesTheFolderAndReplacesEarlierSettings() throws IOException {
        UserSettings first = new UserSettings();
        first.setPageSize(10);
        UserSettings second = new UserSettings();
        second.setPageSize(75);

        store.save(1, first);
        store.save(1, second);

        assertEquals(75, store.load(1).getPageSize());
        try (Stream<Path> files = Files.list(tempDir.resolve("profile"))) {
            assertEquals(List.of("settings-1.ser"), files.map(p -> p.getFileName().toString()).toList(),
                    "only the settings file is left, no temporary file");
        }
    }

    // ----- bad files never stop a login -----

    @Test
    void aDamagedFileGivesDefaultsAndIsSetAsideNotDeleted() throws IOException {
        Files.createDirectories(tempDir.resolve("profile"));
        Files.writeString(store.fileFor(1), "garbage, not a snapshot");

        UserSettings settings = store.load(1);

        assertEquals(new UserSettings(), settings);
        assertFalse(Files.exists(store.fileFor(1)));
        assertTrue(Files.exists(tempDir.resolve("profile").resolve("settings-1.ser.bad")), "kept for inspection");
    }

    @Test
    void afterADamagedFileTheNextSaveStartsFresh() throws IOException {
        Files.createDirectories(tempDir.resolve("profile"));
        Files.writeString(store.fileFor(1), "garbage");
        store.load(1);

        store.save(1, customSettings());

        assertEquals(customSettings(), store.load(1));
    }

    @Test
    void aFileOfAnotherKindIsNotUsedAsSettings() throws IOException {
        Files.createDirectories(tempDir.resolve("profile"));
        SnapshotIO.write(store.fileFor(1).toFile(), SnapshotKind.REPORT, new UserSettings());

        assertEquals(new UserSettings(), store.load(1));
        assertTrue(Files.exists(tempDir.resolve("profile").resolve("settings-1.ser.bad")));
    }

    // ----- UserSettings itself -----

    @Test
    void pageSizeMustBeInTheAllowedRange() {
        UserSettings settings = new UserSettings();

        assertThrows(IllegalArgumentException.class, () -> settings.setPageSize(UserSettings.MIN_PAGE_SIZE - 1));
        assertThrows(IllegalArgumentException.class, () -> settings.setPageSize(UserSettings.MAX_PAGE_SIZE + 1));
        settings.setPageSize(UserSettings.MIN_PAGE_SIZE);
        settings.setPageSize(UserSettings.MAX_PAGE_SIZE);
        assertEquals(UserSettings.MAX_PAGE_SIZE, settings.getPageSize());
    }

    @Test
    void themeAndLayoutCannotBeNull() {
        UserSettings settings = new UserSettings();

        assertThrows(NullPointerException.class, () -> settings.setTheme(null));
        assertThrows(NullPointerException.class, () -> settings.setTableLayout(null));
    }

    @Test
    void settingsWithTheSameValuesAreEqual() {
        assertEquals(customSettings(), customSettings());
        assertEquals(customSettings().hashCode(), customSettings().hashCode());
        UserSettings other = customSettings();
        other.setPageSize(51);
        assertNotEquals(customSettings(), other);
    }

    @Test
    void aTableLayoutCannotBeChangedAfterItIsCreated() {
        TableLayout layout = new TableLayout(List.of("A"), Set.of("B"), Map.of("A", 1.0), null, true);

        assertThrows(UnsupportedOperationException.class, () -> layout.columnOrder().add("C"));
        assertThrows(UnsupportedOperationException.class, () -> layout.hiddenColumns().add("C"));
        assertThrows(UnsupportedOperationException.class, () -> layout.columnWidths().put("C", 2.0));
    }
}
