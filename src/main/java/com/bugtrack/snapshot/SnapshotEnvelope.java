package com.bugtrack.snapshot;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * What every snapshot file contains: a format version, the kind of snapshot, when it was written, and the
 * payload. Reading checks these before the payload is used, so a foreign or newer file is refused with a clear
 * message.
 */
final class SnapshotEnvelope implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The format written by this version of BugTrack. */
    static final int CURRENT_VERSION = 1;

    /**
     * The oldest format this version of BugTrack can still read.
     *
     * <p>Whenever a payload class changes so that old files can no longer be read correctly, raise both numbers
     * and set this one to the new {@link #CURRENT_VERSION}. This matters most for records ({@code Report},
     * {@code OfflineBugExport} and the types inside it): Java does <b>not</b> compare a record's
     * {@code serialVersionUID} when reading, so for them this number is the only guard against an old file being
     * read into a changed class. For ordinary classes such as {@code UserSettings} the
     * {@code serialVersionUID} is checked as well.</p>
     */
    static final int MIN_SUPPORTED_VERSION = 1;

    private final int formatVersion;
    private final SnapshotKind kind;
    private final LocalDateTime createdAt;
    private final Serializable payload;

    SnapshotEnvelope(int formatVersion, SnapshotKind kind, Serializable payload) {
        this.formatVersion = formatVersion;
        this.kind = kind;
        this.createdAt = LocalDateTime.now();
        this.payload = payload;
    }

    int formatVersion() {
        return formatVersion;
    }

    SnapshotKind kind() {
        return kind;
    }

    LocalDateTime createdAt() {
        return createdAt;
    }

    Serializable payload() {
        return payload;
    }
}
