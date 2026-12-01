package com.bugtrack.report;

/**
 * The file formats a report can be exported to (FR-33).
 */
public enum ExportFormat {
    /** Comma-separated values, for spreadsheets. */
    CSV(".csv"),
    /** A printable PDF document. */
    PDF(".pdf");

    private final String extension;

    ExportFormat(String extension) {
        this.extension = extension;
    }

    /**
     * Returns the usual file extension.
     *
     * @return the extension including the dot, for example {@code .csv}
     */
    public String extension() {
        return extension;
    }
}
