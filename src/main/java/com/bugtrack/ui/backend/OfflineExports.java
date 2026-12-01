package com.bugtrack.ui.backend;

import com.bugtrack.snapshot.OfflineBugExport;
import com.bugtrack.snapshot.SnapshotService;
import com.bugtrack.ui.model.ActivityView;
import com.bugtrack.ui.model.BugView;
import com.bugtrack.ui.model.CommentView;
import com.bugtrack.ui.model.OfflineExportView;
import com.bugtrack.ui.model.ResolutionView;
import com.bugtrack.ui.model.UserView;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes offline bug exports (FR-35) for both backends. Opening a file needs no database, so an export
 * made on one computer can be read on another that only has the sample data.
 */
final class OfflineExports {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private OfflineExports() {
    }

    /**
     * Opens an export file for reading.
     *
     * @param source the {@code .ser} file
     * @return the export, read-only
     * @throws IOException if the file cannot be read or is not a BugTrack bug export
     */
    static OfflineExportView open(File source) throws IOException {
        return view(SnapshotService.readBugExport(source));
    }

    /**
     * Writes bugs from the sample data in the same format the database backend uses.
     *
     * @param bugs       the bugs to export, each with its comments, history and attachments
     * @param exportedBy who is exporting
     * @param target     the file to write
     * @throws IOException if the file cannot be written
     */
    static void write(List<SampleBug> bugs, UserView exportedBy, File target) throws IOException {
        List<OfflineBugExport.OfflineBug> exported = new ArrayList<>();
        for (SampleBug sample : bugs) {
            exported.add(offline(sample));
        }
        SnapshotService.writeBugExport(new OfflineBugExport(LocalDateTime.now(),
                exportedBy.getName() + " (" + exportedBy.getRole().label() + ")", exported), target);
    }

    /**
     * A bug from the sample data with everything that goes into an export.
     *
     * @param bug      the bug
     * @param comments its comments
     * @param history  its change history
     */
    record SampleBug(BugView bug, List<CommentView> comments, List<ActivityView> history) {
    }

    static OfflineExportView view(OfflineBugExport export) {
        List<OfflineExportView.Bug> bugs = new ArrayList<>();
        for (OfflineBugExport.OfflineBug bug : export.bugs()) {
            bugs.add(new OfflineExportView.Bug(bug.id(), bug.title(), bug.status().label(), details(bug)));
        }
        return new OfflineExportView(export.exportedAt(), export.exportedBy(), bugs);
    }

    private static OfflineBugExport.OfflineBug offline(SampleBug sample) {
        BugView bug = sample.bug();
        List<OfflineBugExport.OfflineComment> comments = sample.comments().stream()
                .map(c -> new OfflineBugExport.OfflineComment(c.id(), c.parentId(), c.authorName(), c.body(),
                        c.createdAt()))
                .toList();
        List<OfflineBugExport.OfflineFix> fixes = new ArrayList<>();
        ResolutionView fix = bug.getResolution();
        if (fix != null) {
            fixes.add(new OfflineBugExport.OfflineFix(fix.resolvedBy(), fix.rootCause(), fix.fixDescription(),
                    fix.commitRef(), fix.resolvedAt()));
        }
        List<OfflineBugExport.OfflineHistoryEntry> history = sample.history().stream()
                .map(h -> new OfflineBugExport.OfflineHistoryEntry(h.userName(), h.action(), h.oldValue(),
                        h.newValue(), h.timestamp()))
                .toList();
        List<OfflineBugExport.OfflineAttachment> attachments = bug.getAttachments().stream()
                .map(path -> new OfflineBugExport.OfflineAttachment(new File(path).getName(), null,
                        bug.getReporter().getName(), bug.getCreatedAt()))
                .toList();
        return new OfflineBugExport.OfflineBug(bug.getId(), bug.getProjectName(), bug.getModule(), bug.getTitle(),
                bug.getDescription(), bug.getSteps(), bug.getExpected(), bug.getActual(), bug.getEnvironment(),
                bug.getVersion(),
                bug.getSeverity() == null ? null : com.bugtrack.domain.Severity.valueOf(bug.getSeverity().name()),
                bug.getPriority() == null ? null : com.bugtrack.domain.Priority.valueOf(bug.getPriority().name()),
                com.bugtrack.domain.BugStatus.valueOf(bug.getStatus().name()), bug.getReporter().getName(),
                bug.getAssignee() == null ? null : bug.getAssignee().getName(), bug.getDueDate(),
                bug.getReopenCount(), bug.getCreatedAt(), bug.getUpdatedAt(), comments, fixes, history, attachments);
    }

    private static String details(OfflineBugExport.OfflineBug bug) {
        StringBuilder text = new StringBuilder();
        text.append('#').append(bug.id()).append("  ").append(bug.title()).append("\n\n");
        line(text, "Status", bug.status().label());
        line(text, "Project", bug.projectName());
        line(text, "Module", bug.moduleName());
        line(text, "Version", bug.affectedVersion());
        line(text, "Severity", bug.severity() == null ? null : bug.severity().label());
        line(text, "Priority", bug.priority() == null ? null : bug.priority().label());
        line(text, "Reporter", bug.reporterName());
        line(text, "Assignee", bug.assigneeName());
        line(text, "Due date", bug.dueDate() == null ? null : bug.dueDate().toString());
        line(text, "Reopened", bug.reopenCount() + " time(s)");
        line(text, "Reported", time(bug.createdAt()));
        line(text, "Updated", time(bug.updatedAt()));
        line(text, "Environment", bug.environment());
        section(text, "Description", bug.description());
        section(text, "Steps to reproduce", bug.stepsToReproduce());
        section(text, "Expected result", bug.expectedResult());
        section(text, "Actual result", bug.actualResult());

        if (!bug.fixes().isEmpty()) {
            text.append("\nFIXES\n");
            for (OfflineBugExport.OfflineFix fix : bug.fixes()) {
                text.append("- ").append(time(fix.resolvedAt())).append(" by ").append(fix.resolvedBy()).append('\n')
                        .append("  Root cause: ").append(fix.rootCause()).append('\n')
                        .append("  Fix: ").append(fix.fixDescription()).append('\n');
                if (fix.commitRef() != null && !fix.commitRef().isBlank()) {
                    text.append("  Commit / build: ").append(fix.commitRef()).append('\n');
                }
            }
        }
        if (!bug.comments().isEmpty()) {
            text.append("\nCOMMENTS\n");
            for (OfflineBugExport.OfflineComment comment : bug.comments()) {
                text.append(comment.parentId() == null ? "- " : "    ↳ ")
                        .append(comment.author()).append(", ").append(time(comment.createdAt())).append(": ")
                        .append(comment.body()).append('\n');
            }
        }
        if (!bug.attachments().isEmpty()) {
            text.append("\nATTACHMENTS (names only; the files are not included)\n");
            for (OfflineBugExport.OfflineAttachment file : bug.attachments()) {
                text.append("- ").append(file.fileName()).append('\n');
            }
        }
        if (!bug.history().isEmpty()) {
            text.append("\nHISTORY\n");
            for (OfflineBugExport.OfflineHistoryEntry entry : bug.history()) {
                text.append("- ").append(time(entry.timestamp())).append("  ").append(entry.actor()).append(": ")
                        .append(entry.action());
                if (entry.oldValue() != null || entry.newValue() != null) {
                    text.append(" (").append(entry.oldValue() == null ? "-" : entry.oldValue()).append(" → ")
                            .append(entry.newValue() == null ? "-" : entry.newValue()).append(')');
                }
                text.append('\n');
            }
        }
        return text.toString();
    }

    private static void line(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) {
            text.append(label).append(": ").append(value).append('\n');
        }
    }

    private static void section(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) {
            text.append('\n').append(label.toUpperCase()).append('\n').append(value).append('\n');
        }
    }

    private static String time(LocalDateTime time) {
        return time == null ? "-" : TIME.format(time);
    }
}
