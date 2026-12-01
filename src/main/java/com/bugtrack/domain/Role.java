package com.bugtrack.domain;

/**
 * The role of a user. It decides which screens and actions the user may use (FR-03).
 */
public enum Role {
    /** Administrator / Project Manager. */
    ADMIN("Admin / PM"),
    /** Developer who fixes bugs. */
    DEVELOPER("Developer"),
    /** QA tester who reports and verifies bugs. */
    QA_TESTER("QA Tester");

    private final String label;

    Role(String label) {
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

    @Override
    public String toString() {
        return label;
    }
}
