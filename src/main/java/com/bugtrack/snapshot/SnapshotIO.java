package com.bugtrack.snapshot;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamException;
import java.io.OutputStream;
import java.io.Serializable;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Reads and writes snapshot files. This is the only place in BugTrack that calls {@code readObject}, so the
 * safety rules for reading a {@code .ser} file live here once (NFR-18):
 *
 * <ul>
 *   <li>an {@link ObjectInputFilter} <b>whitelist</b> admits only BugTrack's own snapshot classes and a short list
 *       of plain Java types, and rejects everything else <i>before</i> any object is built, so a hostile file
 *       cannot make Java instantiate an arbitrary class;</li>
 *   <li>limits on nesting depth, object count, array size and total bytes stop a file from exhausting memory;</li>
 *   <li>every snapshot class declares a {@code serialVersionUID}, and the file carries a format version, so a
 *       file from an incompatible version is refused instead of being half-read. (Java skips the
 *       {@code serialVersionUID} check for records, so the format version is what protects those; see
 *       {@link SnapshotEnvelope#MIN_SUPPORTED_VERSION}.)</li>
 *   <li>problems are reported as an {@link InvalidSnapshotException} with a message a person can act on.</li>
 * </ul>
 *
 * <p>Files are written to a temporary file and then moved into place, so a crash or a full disk never leaves a
 * half-written snapshot where a good one used to be.</p>
 */
final class SnapshotIO {

    /**
     * The whitelist. Limits first, then the classes that may appear, then {@code !*} which rejects the rest.
     * {@code java.util.*} and {@code java.time.*} are needed for lists, maps and dates; the individual
     * {@code java.lang} classes are the ones records, enums and numbers are made of. {@code java.lang.Object} is
     * there because Java writes the contents of an immutable list as an {@code Object[]}; each element inside it
     * is still checked on its own against this list.
     */
    static final String FILTER_PATTERN = String.join(";",
            "maxdepth=40", "maxrefs=2000000", "maxarray=2000000", "maxbytes=268435456",
            "com.bugtrack.snapshot.*",
            "com.bugtrack.report.*",
            "com.bugtrack.domain.BugStatus", "com.bugtrack.domain.Priority", "com.bugtrack.domain.Severity",
            "java.util.*", "java.time.*",
            "java.lang.Object", "java.lang.Enum", "java.lang.Record", "java.lang.Number", "java.lang.Long", "java.lang.Integer",
            "java.lang.Double", "java.lang.Float", "java.lang.Short", "java.lang.Byte", "java.lang.Boolean",
            "java.lang.Character", "java.lang.String",
            "!*");

    private static final ObjectInputFilter FILTER = ObjectInputFilter.Config.createFilter(FILTER_PATTERN);

    private SnapshotIO() {
    }

    /**
     * Writes a snapshot, replacing the target file if it exists.
     *
     * @param target  the file to write; its folder must exist
     * @param kind    what kind of snapshot this is
     * @param payload the data to store
     * @throws IOException if the file cannot be written; the target is left as it was
     */
    static void write(File target, SnapshotKind kind, Serializable payload) throws IOException {
        Path path = target.toPath().toAbsolutePath();
        Path folder = path.getParent();
        if (folder == null || !Files.isDirectory(folder)) {
            throw new NoSuchFileException(String.valueOf(folder), null, "The folder does not exist.");
        }
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            try (OutputStream file = Files.newOutputStream(temp);
                 ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(file))) {
                out.writeObject(new SnapshotEnvelope(SnapshotEnvelope.CURRENT_VERSION, kind, payload));
            }
            moveIntoPlace(temp, path);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
    }

    /**
     * Reads a snapshot of an expected kind.
     *
     * @param source      the file to read
     * @param expected    the kind of snapshot the caller wants
     * @param payloadType the type of the payload
     * @param <T>         the payload type
     * @return the payload
     * @throws InvalidSnapshotException if the file is not a usable snapshot of that kind
     * @throws IOException              if the file cannot be read at all
     */
    static <T> T read(File source, SnapshotKind expected, Class<T> payloadType) throws IOException {
        try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(
                Files.newInputStream(source.toPath())))) {
            in.setObjectInputFilter(FILTER);
            Object object = in.readObject();
            if (!(object instanceof SnapshotEnvelope envelope)) {
                throw new InvalidSnapshotException("This file is not a BugTrack " + expected.label() + ".");
            }
            if (envelope.formatVersion() < SnapshotEnvelope.MIN_SUPPORTED_VERSION) {
                throw new InvalidSnapshotException("This " + expected.label()
                        + " was saved by an older, incompatible version of BugTrack.");
            }
            if (envelope.formatVersion() > SnapshotEnvelope.CURRENT_VERSION) {
                throw new InvalidSnapshotException("This " + expected.label() + " was created by a newer version"
                        + " of BugTrack. Please update BugTrack to open it.");
            }
            if (envelope.kind() != expected) {
                throw new InvalidSnapshotException("This file is a " + envelope.kind().label()
                        + ", not a " + expected.label() + ".");
            }
            if (!payloadType.isInstance(envelope.payload())) {
                throw new InvalidSnapshotException("This " + expected.label() + " is damaged: it holds the wrong data.");
            }
            return payloadType.cast(envelope.payload());
        } catch (InvalidSnapshotException e) {
            throw e;
        } catch (InvalidClassException e) {
            if (String.valueOf(e.getMessage()).contains("filter status")) {
                throw new InvalidSnapshotException("This file is not a BugTrack " + expected.label()
                        + " (it contains data BugTrack does not accept).", e);
            }
            throw new InvalidSnapshotException("This " + expected.label()
                    + " was saved by an incompatible version of BugTrack.", e);
        } catch (ClassNotFoundException e) {
            throw new InvalidSnapshotException("This " + expected.label()
                    + " was saved by an incompatible version of BugTrack.", e);
        } catch (EOFException e) {
            throw new InvalidSnapshotException("This " + expected.label() + " is empty or incomplete.", e);
        } catch (ObjectStreamException e) {
            throw new InvalidSnapshotException("This file is not a BugTrack " + expected.label() + ".", e);
        }
    }

    private static void moveIntoPlace(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
