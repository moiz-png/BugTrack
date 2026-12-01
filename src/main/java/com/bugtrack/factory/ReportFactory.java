package com.bugtrack.factory;

import com.bugtrack.report.Report;
import com.bugtrack.report.ReportType;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Builds {@link Report} objects and knows each report's title and column headings (Factory pattern, FR-32), so the
 * code that runs the queries does not have to.
 */
public final class ReportFactory {

    private ReportFactory() {
    }

    /**
     * Returns the column headings of a report. The first column holds the labels, the others hold numbers.
     *
     * @param type which report
     * @return the headings
     */
    public static List<String> columnsFor(ReportType type) {
        return switch (type) {
            case BUGS_BY_STATUS -> List.of("Status", "Bugs");
            case OPEN_BY_PRIORITY -> List.of("Priority", "Open bugs");
            case DEVELOPER_WORKLOAD -> List.of("Developer", "Open bugs", "Closed bugs", "Overdue");
            case DEFECTS_PER_MODULE -> List.of("Project / Module", "Total bugs", "Open bugs");
            case QUALITY_SUMMARY -> List.of("Measure", "Value");
        };
    }

    /**
     * Creates a report of a type from its rows.
     *
     * @param type         which report
     * @param rows         the table rows; each must have one number per value column of {@code type}
     * @param generatedAt  when it was generated
     * @param generatedFor who it was generated for
     * @return the report
     */
    public static Report create(ReportType type, List<Report.Row> rows, LocalDateTime generatedAt,
                                String generatedFor) {
        return new Report(type, type.label(), columnsFor(type), rows, generatedAt, generatedFor);
    }
}
