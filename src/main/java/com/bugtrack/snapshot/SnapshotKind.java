package com.bugtrack.snapshot;

/**
 * The kinds of snapshot file. The kind is stored inside the file, so opening a settings file as a report gives a
 * clear message instead of a confusing error.
 */
enum SnapshotKind {
    /** A saved report (FR-34). */
    REPORT("report snapshot"),
    /** A user's settings (FR-36). */
    SETTINGS("settings file"),
    /** Bugs exported for reading on another computer (FR-35). */
    BUGS("offline bug export");

    private final String label;

    SnapshotKind(String label) {
        this.label = label;
    }

    /**
     * Returns the name used in messages.
     *
     * @return for example "report snapshot"
     */
    String label() {
        return label;
    }
}
