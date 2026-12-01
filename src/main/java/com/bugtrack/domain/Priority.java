package com.bugtrack.domain;

/**
 * How urgently a bug should be fixed. A QA tester may suggest one; the Admin's value is final (FR-12, FR-15).
 */
public enum Priority {
    /** Fix when there is time. */
    LOW("Low"),
    /** Normal priority; the default for a new bug. */
    MEDIUM("Medium"),
    /** Fix soon. */
    HIGH("High"),
    /** Fix immediately. */
    CRITICAL("Critical");

    private final String label;

    Priority(String label) {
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
