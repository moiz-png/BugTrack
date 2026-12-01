package com.bugtrack.domain;

/**
 * The eight stages of the bug lifecycle (FR-17). Which moves between them are legal is decided by the
 * State pattern classes in {@code com.bugtrack.workflow}.
 */
public enum BugStatus {
    /** Just reported, waiting for the Admin to triage it. */
    NEW("New"),
    /** Assigned to a developer. */
    ASSIGNED("Assigned"),
    /** The developer is working on it. */
    IN_PROGRESS("In Progress"),
    /** The developer has submitted a fix. */
    RESOLVED("Resolved"),
    /** Waiting for a QA tester to verify the fix. */
    QA_VERIFICATION("QA Verification"),
    /** Fix verified by QA. Final state. */
    CLOSED("Closed"),
    /** QA found the fix did not work; back to the developer. */
    REOPENED("Reopened"),
    /** Rejected as invalid or duplicate. Final state. */
    REJECTED("Rejected / Duplicate");

    private final String label;

    BugStatus(String label) {
        this.label = label;
    }

    /**
     * Returns the human-readable name.
     *
     * @return the name shown in the UI
     */
    public String label() {
        return label;
    }

    /**
     * Tells whether a bug in this status still needs work.
     *
     * @return {@code true} unless the status is {@link #CLOSED} or {@link #REJECTED}
     */
    public boolean isOpen() {
        return this != CLOSED && this != REJECTED;
    }

    @Override
    public String toString() {
        return label;
    }
}
