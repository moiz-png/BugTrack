package com.bugtrack.snapshot;

import java.io.IOException;

/**
 * Thrown when a file cannot be opened as a BugTrack snapshot: it is not a snapshot at all, it is a different kind
 * of snapshot, it is damaged, or it was saved by an incompatible version of BugTrack (NFR-18). The message is
 * written for the person who chose the file and can be shown to them as it is.
 */
public class InvalidSnapshotException extends IOException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the file, in plain words
     */
    public InvalidSnapshotException(String message) {
        super(message);
    }

    /**
     * Creates the exception with the technical cause.
     *
     * @param message what is wrong with the file, in plain words
     * @param cause   the underlying exception
     */
    public InvalidSnapshotException(String message, Throwable cause) {
        super(message, cause);
    }
}
