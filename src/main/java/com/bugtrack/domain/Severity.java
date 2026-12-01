package com.bugtrack.domain;

/**
 * How badly a bug affects the software. Chosen by the reporter (FR-09).
 */
public enum Severity {
    /** Visual or wording problem with no effect on behaviour. */
    COSMETIC("Cosmetic"),
    /** Small problem with an easy workaround. */
    MINOR("Minor"),
    /** A feature does not work as intended. */
    MAJOR("Major"),
    /** A key feature is broken or data is at risk. */
    CRITICAL("Critical"),
    /** The application cannot be used or tested further. */
    BLOCKER("Blocker");

    private final String label;

    Severity(String label) {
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
