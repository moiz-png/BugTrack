package com.bugtrack.snapshot;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.report.Report;
import com.bugtrack.report.ReportType;
import java.io.File;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The safety rules of NFR-18, checked against deliberately bad files. */
class SnapshotIOTest {

    @TempDir
    Path tempDir;

    private static Report report() {
        return new Report(ReportType.BUGS_BY_STATUS, "Bugs by status", List.of("Status", "Bugs"),
                List.of(Report.Row.of("New", 2L), Report.Row.of("Closed", 5L)),
                LocalDateTime.of(2026, 12, 1, 10, 30), "Ayesha Khan (Admin / PM)");
    }

    private File file(String name) {
        return tempDir.resolve(name).toFile();
    }

    private InvalidSnapshotException readFails(File file) {
        return assertThrows(InvalidSnapshotException.class,
                () -> SnapshotIO.read(file, SnapshotKind.REPORT, Report.class));
    }

    /** Writes any object as a plain Java serialized file, the way an attacker or another program might. */
    private File serialized(String name, Object object) throws IOException {
        File file = file(name);
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file.toPath()))) {
            out.writeObject(object);
        }
        return file;
    }

    // ----- good files -----

    @Test
    void aSnapshotComesBackExactlyAsItWasSaved() throws IOException {
        File file = file("report.ser");

        SnapshotIO.write(file, SnapshotKind.REPORT, report());

        assertEquals(report(), SnapshotIO.read(file, SnapshotKind.REPORT, Report.class));
    }

    @Test
    void writingReplacesAnExistingFileAndLeavesNoTemporaryFile() throws IOException {
        File file = file("report.ser");
        Files.writeString(file.toPath(), "old");

        SnapshotIO.write(file, SnapshotKind.REPORT, report());

        assertEquals(report(), SnapshotIO.read(file, SnapshotKind.REPORT, Report.class));
        assertFalse(Files.exists(tempDir.resolve("report.ser.tmp")));
    }

    @Test
    void aFailedWriteKeepsTheOldFileAndLeavesNoTemporaryFile() throws IOException {
        File file = file("report.ser");
        SnapshotIO.write(file, SnapshotKind.REPORT, report());
        byte[] before = Files.readAllBytes(file.toPath());
        Serializable notReallySerializable = new ArrayList<>(List.of(new Thread()));

        assertThrows(IOException.class, () -> SnapshotIO.write(file, SnapshotKind.REPORT, notReallySerializable));

        assertArrayEquals(before, Files.readAllBytes(file.toPath()), "the earlier snapshot is untouched");
        assertFalse(Files.exists(tempDir.resolve("report.ser.tmp")));
    }

    @Test
    void writingIntoAFolderThatDoesNotExistFails() {
        File file = tempDir.resolve("missing").resolve("report.ser").toFile();

        assertThrows(IOException.class, () -> SnapshotIO.write(file, SnapshotKind.REPORT, report()));
    }

    @Test
    void aMissingFileIsAnOrdinaryIOExceptionNotAnInvalidSnapshot() {
        assertThrows(NoSuchFileException.class,
                () -> SnapshotIO.read(file("nope.ser"), SnapshotKind.REPORT, Report.class));
    }

    // ----- files that are not snapshots -----

    @Test
    void aTextFileIsRefused() throws IOException {
        File file = file("notes.ser");
        Files.writeString(file.toPath(), "This is just some text, not a snapshot.", StandardCharsets.UTF_8);

        assertEquals("This file is not a BugTrack report snapshot.", readFails(file).getMessage());
    }

    @Test
    void anEmptyFileIsRefused() throws IOException {
        File file = file("empty.ser");
        Files.write(file.toPath(), new byte[0]);

        assertTrue(readFails(file).getMessage().contains("empty or incomplete"));
    }

    @Test
    void aTruncatedSnapshotIsRefused() throws IOException {
        File file = file("report.ser");
        SnapshotIO.write(file, SnapshotKind.REPORT, report());
        byte[] bytes = Files.readAllBytes(file.toPath());
        Files.write(file.toPath(), java.util.Arrays.copyOf(bytes, bytes.length / 2));

        readFails(file);
    }

    @Test
    void aJavaSerializedFileOfAnotherProgramIsRefused() throws IOException {
        HashMap<String, String> foreign = new HashMap<>();
        foreign.put("from", "another program");

        InvalidSnapshotException e = readFails(serialized("foreign.ser", foreign));

        assertEquals("This file is not a BugTrack report snapshot.", e.getMessage());
    }

    @Test
    void aFileThatContainsAClassOutsideTheWhitelistIsRefusedBeforeItIsBuilt() throws IOException {
        // java.io.File is serializable but is not something a BugTrack snapshot ever contains
        InvalidSnapshotException e = readFails(serialized("hostile.ser", new File("C:/secret.txt")));

        assertTrue(e.getMessage().contains("does not accept"), e.getMessage());
        assertInstanceOf(java.io.InvalidClassException.class, e.getCause());
    }

    @Test
    void aSnapshotThatSmugglesAForbiddenClassInsideAllowedOnesIsRefused() throws IOException {
        // a perfectly good envelope, but its payload list hides a class that is not on the whitelist
        List<Object> payload = new ArrayList<>(List.of("fine", new File("C:/secret.txt")));
        File file = file("smuggled.ser");
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file.toPath()))) {
            out.writeObject(new SnapshotEnvelope(SnapshotEnvelope.CURRENT_VERSION, SnapshotKind.REPORT,
                    (Serializable) payload));
        }

        assertTrue(readFails(file).getMessage().contains("does not accept"));
    }

    @Test
    void aStructureNestedFarTooDeeplyIsRefused() throws IOException {
        ArrayList<Object> outer = new ArrayList<>();
        ArrayList<Object> current = outer;
        for (int i = 0; i < 80; i++) {
            ArrayList<Object> next = new ArrayList<>();
            current.add(next);
            current = next;
        }
        File file = file("deep.ser");
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file.toPath()))) {
            out.writeObject(new SnapshotEnvelope(SnapshotEnvelope.CURRENT_VERSION, SnapshotKind.REPORT, outer));
        }

        assertTrue(readFails(file).getMessage().contains("does not accept"));
    }

    // ----- real snapshots that cannot be used -----

    @Test
    void aSnapshotOfAnotherKindSaysWhatItReallyIs() throws IOException {
        File file = file("settings.ser");
        SnapshotIO.write(file, SnapshotKind.SETTINGS, new UserSettings());

        assertEquals("This file is a settings file, not a report snapshot.", readFails(file).getMessage());
    }

    @Test
    void aSnapshotFromANewerVersionAsksForAnUpdate() throws IOException {
        File file = file("future.ser");
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file.toPath()))) {
            out.writeObject(new SnapshotEnvelope(SnapshotEnvelope.CURRENT_VERSION + 1, SnapshotKind.REPORT, report()));
        }

        String message = readFails(file).getMessage();

        assertTrue(message.contains("newer version"), message);
        assertTrue(message.contains("update"), message);
    }

    @Test
    void aSettingsFileWhoseClassChangedIsReportedAsIncompatible() throws IOException {
        File file = file("settings.ser");
        SnapshotIO.write(file, SnapshotKind.SETTINGS, new UserSettings());
        patchSerialVersionUid(file, "com.bugtrack.snapshot.UserSettings");

        InvalidSnapshotException e = assertThrows(InvalidSnapshotException.class,
                () -> SnapshotIO.read(file, SnapshotKind.SETTINGS, UserSettings.class));

        assertEquals("This settings file was saved by an incompatible version of BugTrack.", e.getMessage());
    }

    @Test
    void aSnapshotFromAnOlderIncompatibleFormatIsRefused() throws IOException {
        // records such as Report are not protected by serialVersionUID, so the format version guards them
        File file = file("old.ser");
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file.toPath()))) {
            out.writeObject(new SnapshotEnvelope(SnapshotEnvelope.MIN_SUPPORTED_VERSION - 1, SnapshotKind.REPORT,
                    report()));
        }

        String message = readFails(file).getMessage();

        assertEquals("This report snapshot was saved by an older, incompatible version of BugTrack.", message);
    }

    @Test
    void javaDoesNotCheckTheSerialVersionUidOfRecordsSoTheFormatVersionMustDo() throws IOException {
        // documents why MIN_SUPPORTED_VERSION exists: a record with a changed UID is still read
        File file = file("report.ser");
        SnapshotIO.write(file, SnapshotKind.REPORT, report());
        patchSerialVersionUid(file, "com.bugtrack.report.Report");

        assertEquals(report(), assertDoesNotThrowRead(file));
    }

    private Report assertDoesNotThrowRead(File file) throws IOException {
        return SnapshotIO.read(file, SnapshotKind.REPORT, Report.class);
    }

    @Test
    void anEnvelopeWhoseClassChangedIsReportedAsIncompatible() throws IOException {
        File file = file("report.ser");
        SnapshotIO.write(file, SnapshotKind.REPORT, report());
        patchSerialVersionUid(file, "com.bugtrack.snapshot.SnapshotEnvelope");

        assertTrue(readFails(file).getMessage().contains("incompatible version"));
    }

    @Test
    void everySnapshotClassDeclaresASerialVersionUid() {
        for (Class<?> type : List.of(SnapshotEnvelope.class, Report.class, Report.Row.class, UserSettings.class,
                TableLayout.class, SavedSearch.class, OfflineBugExport.class, OfflineBugExport.OfflineBug.class,
                OfflineBugExport.OfflineComment.class, OfflineBugExport.OfflineFix.class,
                OfflineBugExport.OfflineHistoryEntry.class, OfflineBugExport.OfflineAttachment.class)) {
            try {
                java.lang.reflect.Field field = type.getDeclaredField("serialVersionUID");
                assertTrue(java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        && java.lang.reflect.Modifier.isFinal(field.getModifiers()), type.getName());
            } catch (NoSuchFieldException e) {
                throw new AssertionError(type.getName() + " has no serialVersionUID", e);
            }
        }
    }

    /** Changes the last byte of a class's serialVersionUID inside a snapshot, like a class that has since changed. */
    private static void patchSerialVersionUid(File file, String className) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        byte[] name = className.getBytes(StandardCharsets.US_ASCII);
        int at = indexOf(bytes, name);
        assertTrue(at >= 0, className + " is not in the file");
        int lastUidByte = at + name.length + 7;       // the 8-byte serialVersionUID follows the class name
        bytes[lastUidByte] = (byte) (bytes[lastUidByte] ^ 0x55);
        Files.write(file.toPath(), bytes);
    }

    private static int indexOf(byte[] data, byte[] pattern) {
        outer:
        for (int i = 0; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
