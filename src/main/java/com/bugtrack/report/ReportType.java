package com.bugtrack.report;

/**
 * The five reports every user can generate (FR-32).
 */
public enum ReportType {
    /** How many bugs are in each lifecycle status. */
    BUGS_BY_STATUS("Bugs by status"),
    /** How many open bugs there are at each priority. */
    OPEN_BY_PRIORITY("Open bugs by priority"),
    /** Open, closed and overdue bugs per developer. */
    DEVELOPER_WORKLOAD("Developer workload"),
    /** Total and open bugs per module. */
    DEFECTS_PER_MODULE("Defects per module"),
    /** Totals, reopen rate and average resolution time. */
    QUALITY_SUMMARY("Quality summary");

    private final String label;

    ReportType(String label) {
        this.label = label;
    }

    /**
     * Returns the human-readable name, used as the report title.
     *
     * @return the name shown in the UI and printed on exports
     */
    public String label() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
