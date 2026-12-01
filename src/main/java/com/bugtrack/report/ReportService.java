package com.bugtrack.report;

import com.bugtrack.dao.ReportDao;
import com.bugtrack.dao.ReportDao.ReportFilter;
import com.bugtrack.domain.User;
import com.bugtrack.report.export.ReportExporter;
import java.io.File;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the five reports from the {@link ReportDao} queries and exports them (FR-32, FR-33).
 *
 * <p>What a viewer may see depends on their role: an Admin / PM sees every bug, a developer sees the bugs
 * assigned to them, and a QA tester sees the bugs they reported. The service picks the right
 * {@link ReportFilter}; the caller cannot widen it.</p>
 *
 * <p>Export is a Strategy: the service holds one {@link ReportExporter} per {@link ExportFormat} and hands the
 * report to the matching one, so adding a format never changes this class. Everything is passed in through the
 * constructor, so tests can use a mock {@code ReportDao}.</p>
 */
public class ReportService {

    private final ReportDao reports;
    private final Map<ExportFormat, ReportExporter> exporters = new EnumMap<>(ExportFormat.class);
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param reports   the report queries
     * @param exporters one exporter per format to support
     * @throws IllegalArgumentException if two exporters write the same format
     */
    public ReportService(ReportDao reports, List<ReportExporter> exporters) {
        this(reports, exporters, Clock.systemDefaultZone());
    }

    /**
     * Creates the service with a specific clock, so tests get a predictable "generated at" time.
     *
     * @param reports   the report queries
     * @param exporters one exporter per format to support
     * @param clock     the source of the current time
     * @throws IllegalArgumentException if two exporters write the same format
     */
    public ReportService(ReportDao reports, List<ReportExporter> exporters, Clock clock) {
        if (reports == null || exporters == null || clock == null) {
            throw new IllegalArgumentException("reports, exporters and clock are required");
        }
        this.reports = reports;
        this.clock = clock;
        for (ReportExporter exporter : exporters) {
            if (this.exporters.put(exporter.format(), exporter) != null) {
                throw new IllegalArgumentException("Two exporters were given for " + exporter.format());
            }
        }
    }

    /**
     * Generates a report for a viewer, covering everything that viewer may see.
     *
     * @param type   which report
     * @param viewer who the report is for; their role decides what is counted
     * @return the report
     */
    public Report generate(ReportType type, User viewer) {
        return generate(type, viewer, null);
    }

    /**
     * Generates a report for a viewer, limited to one project.
     *
     * @param type      which report
     * @param viewer    who the report is for; their role decides what is counted
     * @param projectId only count bugs in this project, or {@code null} for all projects
     * @return the report
     * @throws IllegalArgumentException if the viewer has not been saved yet (it has no id)
     */
    public Report generate(ReportType type, User viewer, Long projectId) {
        if (type == null || viewer == null) {
            throw new IllegalArgumentException("type and viewer are required");
        }
        if (viewer.getId() == null) {
            // without an id the "own bugs only" filter for developers and QA testers would match every bug
            throw new IllegalArgumentException("The viewer must be a saved user.");
        }
        ReportFilter filter = filterFor(viewer, projectId);
        LocalDateTime now = LocalDateTime.now(clock);
        String generatedFor = viewer.getName() + " (" + viewer.getRole().label() + ")";
        return switch (type) {
            case BUGS_BY_STATUS -> bugsByStatus(filter, now, generatedFor);
            case OPEN_BY_PRIORITY -> openByPriority(filter, now, generatedFor);
            case DEVELOPER_WORKLOAD -> developerWorkload(filter, now, generatedFor);
            case DEFECTS_PER_MODULE -> defectsPerModule(filter, now, generatedFor);
            case QUALITY_SUMMARY -> qualitySummary(filter, now, generatedFor);
        };
    }

    /**
     * Writes a report to a file in the chosen format.
     *
     * @param report the report to write
     * @param format the file format
     * @param target the file to create
     * @throws IllegalArgumentException if no exporter is registered for the format
     * @throws IOException              if the file cannot be written
     */
    public void export(Report report, ExportFormat format, File target) throws IOException {
        ReportExporter exporter = exporters.get(format);
        if (exporter == null) {
            throw new IllegalArgumentException("Exporting to " + format + " is not supported.");
        }
        exporter.export(report, target);
    }

    /** Admin sees everything, a developer their own work, a QA tester the bugs they reported (FR-32). */
    private static ReportFilter filterFor(User viewer, Long projectId) {
        return switch (viewer.getRole()) {
            case ADMIN -> new ReportFilter(projectId, null, null);
            case DEVELOPER -> new ReportFilter(projectId, viewer.getId(), null);
            case QA_TESTER -> new ReportFilter(projectId, null, viewer.getId());
        };
    }

    private Report bugsByStatus(ReportFilter filter, LocalDateTime now, String generatedFor) {
        List<Report.Row> rows = new ArrayList<>();
        for (ReportDao.StatusCount row : reports.bugsByStatus(filter)) {
            rows.add(Report.Row.of(row.status().label(), row.count()));
        }
        return new Report(ReportType.BUGS_BY_STATUS, ReportType.BUGS_BY_STATUS.label(),
                List.of("Status", "Bugs"), rows, now, generatedFor);
    }

    private Report openByPriority(ReportFilter filter, LocalDateTime now, String generatedFor) {
        List<Report.Row> rows = new ArrayList<>();
        for (ReportDao.PriorityCount row : reports.openBugsByPriority(filter)) {
            rows.add(Report.Row.of(row.priority().label(), row.count()));
        }
        return new Report(ReportType.OPEN_BY_PRIORITY, ReportType.OPEN_BY_PRIORITY.label(),
                List.of("Priority", "Open bugs"), rows, now, generatedFor);
    }

    private Report developerWorkload(ReportFilter filter, LocalDateTime now, String generatedFor) {
        List<Report.Row> rows = new ArrayList<>();
        for (ReportDao.DeveloperWorkload row : reports.developerWorkload(filter)) {
            rows.add(Report.Row.of(row.name(), row.openBugs(), row.closedBugs(), row.overdue()));
        }
        return new Report(ReportType.DEVELOPER_WORKLOAD, ReportType.DEVELOPER_WORKLOAD.label(),
                List.of("Developer", "Open bugs", "Closed bugs", "Overdue"), rows, now, generatedFor);
    }

    private Report defectsPerModule(ReportFilter filter, LocalDateTime now, String generatedFor) {
        List<Report.Row> rows = new ArrayList<>();
        for (ReportDao.ModuleDefects row : reports.defectsPerModule(filter)) {
            String module = row.moduleName() == null ? "(no module)" : row.moduleName();
            rows.add(Report.Row.of(row.projectName() + " / " + module, row.totalBugs(), row.openBugs()));
        }
        return new Report(ReportType.DEFECTS_PER_MODULE, ReportType.DEFECTS_PER_MODULE.label(),
                List.of("Project / Module", "Total bugs", "Open bugs"), rows, now, generatedFor);
    }

    private Report qualitySummary(ReportFilter filter, LocalDateTime now, String generatedFor) {
        ReportDao.QualitySummary summary = reports.qualitySummary(filter);
        Double averageHours = summary.averageResolutionHours() == null
                ? null : Math.round(summary.averageResolutionHours() * 10) / 10.0;
        double reopenPercent = Math.round(summary.reopenRate() * 1000) / 10.0;
        List<Report.Row> rows = new ArrayList<>();
        rows.add(Report.Row.of("Total bugs", summary.totalBugs()));
        rows.add(Report.Row.of("Closed bugs", summary.closedBugs()));
        rows.add(Report.Row.of("Bugs reopened at least once", summary.reopenedBugs()));
        rows.add(Report.Row.of("Reopen rate (%)", reopenPercent));
        rows.add(Report.Row.of("Average resolution time (hours)", averageHours));
        return new Report(ReportType.QUALITY_SUMMARY, ReportType.QUALITY_SUMMARY.label(),
                List.of("Measure", "Value"), rows, now, generatedFor);
    }
}
