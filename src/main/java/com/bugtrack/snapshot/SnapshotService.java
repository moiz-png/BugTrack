package com.bugtrack.snapshot;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import com.bugtrack.report.Report;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Saves and opens snapshot files: reports (FR-34) and offline bug exports (FR-35). A user's settings are handled
 * by {@link SettingsStore}.
 *
 * <p>Every file is read through one whitelist and an incompatible or foreign file is refused with an
 * {@link InvalidSnapshotException} (NFR-18); see {@code SnapshotIO}. Opening a snapshot never touches the
 * database, so the files can be read on another computer.</p>
 */
public class SnapshotService {

    private final BugRepository bugs;
    private final CommentRepository comments;
    private final ResolutionRepository resolutions;
    private final ActivityLogRepository history;
    private final AttachmentRepository attachments;

    /**
     * Creates the service. The repositories are only used to build an offline bug export.
     *
     * @param bugs        where bugs are read from
     * @param comments    where comments are read from
     * @param resolutions where fixes are read from
     * @param history     where the change history is read from
     * @param attachments where attachment details are read from
     */
    public SnapshotService(BugRepository bugs, CommentRepository comments, ResolutionRepository resolutions,
                           ActivityLogRepository history, AttachmentRepository attachments) {
        if (bugs == null || comments == null || resolutions == null || history == null || attachments == null) {
            throw new IllegalArgumentException("all repositories are required");
        }
        this.bugs = bugs;
        this.comments = comments;
        this.resolutions = resolutions;
        this.history = history;
        this.attachments = attachments;
    }

    // ----- report snapshots (FR-34) -----

    /**
     * Saves a report as a snapshot file, to reopen later exactly as it was.
     *
     * @param report the report
     * @param target the {@code .ser} file to write, replaced if it exists; its folder must exist
     * @throws IOException if the file cannot be written; an existing file is left as it was
     */
    public void saveReport(Report report, File target) throws IOException {
        SnapshotIO.write(target, SnapshotKind.REPORT, report);
    }

    /**
     * Opens a report snapshot.
     *
     * @param source the {@code .ser} file
     * @return the report exactly as it was saved
     * @throws InvalidSnapshotException if the file is not a report snapshot, is damaged, or was saved by an
     *                                  incompatible version
     * @throws IOException              if the file cannot be read
     */
    public Report loadReport(File source) throws IOException {
        return SnapshotIO.read(source, SnapshotKind.REPORT, Report.class);
    }

    // ----- offline bug export (FR-35) -----

    /**
     * Collects the selected bugs with their comments, fixes, history and attachment list.
     *
     * @param bugIds     the bugs to export; duplicates are ignored
     * @param exportedBy who is exporting
     * @return the export, in the order the bugs were selected
     * @throws IllegalArgumentException if no bug is selected or one does not exist
     */
    public OfflineBugExport buildBugExport(List<Long> bugIds, User exportedBy) {
        if (bugIds == null || bugIds.isEmpty()) {
            throw new IllegalArgumentException("Select at least one bug to export.");
        }
        Set<Long> unique = new LinkedHashSet<>(bugIds);
        List<OfflineBugExport.OfflineBug> exported = new ArrayList<>();
        for (long id : unique) {
            Bug bug = bugs.findById(id).orElseThrow(
                    () -> new IllegalArgumentException("Bug #" + id + " does not exist."));
            exported.add(toOfflineBug(bug));
        }
        return new OfflineBugExport(LocalDateTime.now(), exportedBy.getName() + " (" + exportedBy.getRole().label() + ")",
                exported);
    }

    /**
     * Exports the selected bugs to a file that opens read-only on another computer without a database.
     *
     * @param bugIds     the bugs to export; duplicates are ignored
     * @param exportedBy who is exporting
     * @param target     the {@code .ser} file to write, replaced if it exists; its folder must exist
     * @return what was written
     * @throws IllegalArgumentException if no bug is selected or one does not exist
     * @throws IOException              if the file cannot be written; an existing file is left as it was
     */
    public OfflineBugExport exportBugs(List<Long> bugIds, User exportedBy, File target) throws IOException {
        OfflineBugExport export = buildBugExport(bugIds, exportedBy);
        SnapshotIO.write(target, SnapshotKind.BUGS, export);
        return export;
    }

    /**
     * Opens an offline bug export. This reads only the file; it needs no database.
     *
     * @param source the {@code .ser} file
     * @return the export; it is immutable, so it is read-only
     * @throws InvalidSnapshotException if the file is not a bug export, is damaged, or was saved by an
     *                                  incompatible version
     * @throws IOException              if the file cannot be read
     */
    public OfflineBugExport openBugExport(File source) throws IOException {
        return readBugExport(source);
    }

    /**
     * Opens an offline bug export without creating a service, for a computer that has no database.
     *
     * @param source the {@code .ser} file
     * @return the export; it is immutable, so it is read-only
     * @throws InvalidSnapshotException if the file is not a bug export, is damaged, or was saved by an
     *                                  incompatible version
     * @throws IOException              if the file cannot be read
     */
    public static OfflineBugExport readBugExport(File source) throws IOException {
        return SnapshotIO.read(source, SnapshotKind.BUGS, OfflineBugExport.class);
    }

    /**
     * Writes an export that was built somewhere else (for example from the UI's sample data) in the same file
     * format as {@link #exportBugs}, so either can be opened with {@link #readBugExport}.
     *
     * @param export the export to write
     * @param target the {@code .ser} file to write, replaced if it exists; its folder must exist
     * @throws IOException if the file cannot be written; an existing file is left as it was
     */
    public static void writeBugExport(OfflineBugExport export, File target) throws IOException {
        SnapshotIO.write(target, SnapshotKind.BUGS, export);
    }

    private OfflineBugExport.OfflineBug toOfflineBug(Bug bug) {
        long id = bug.getId();
        List<OfflineBugExport.OfflineComment> exportedComments = new ArrayList<>();
        for (Comment comment : comments.findByBug(id)) {
            exportedComments.add(new OfflineBugExport.OfflineComment(comment.getId(),
                    comment.getParent() == null ? null : comment.getParent().getId(),
                    comment.getAuthor().getName(), comment.getBody(), comment.getCreatedAt()));
        }
        List<OfflineBugExport.OfflineFix> fixes = new ArrayList<>();
        for (Resolution resolution : resolutions.findByBug(id)) {
            fixes.add(new OfflineBugExport.OfflineFix(resolution.getResolvedBy().getName(),
                    resolution.getRootCause(), resolution.getFixDescription(), resolution.getCommitRef(),
                    resolution.getResolvedAt()));
        }
        List<OfflineBugExport.OfflineHistoryEntry> entries = new ArrayList<>();
        for (ActivityLog entry : history.findByBug(id)) {
            entries.add(new OfflineBugExport.OfflineHistoryEntry(entry.getActor().getName(), entry.getAction(),
                    entry.getOldValue(), entry.getNewValue(), entry.getTimestamp()));
        }
        List<OfflineBugExport.OfflineAttachment> files = new ArrayList<>();
        for (Attachment attachment : attachments.findByBug(id)) {
            files.add(new OfflineBugExport.OfflineAttachment(fileName(attachment.getFilePath()),
                    attachment.getFileType(), attachment.getUploadedBy().getName(), attachment.getUploadedAt()));
        }
        return new OfflineBugExport.OfflineBug(id, bug.getProject().getName(),
                bug.getModule() == null ? null : bug.getModule().getName(), bug.getTitle(), bug.getDescription(),
                bug.getStepsToReproduce(), bug.getExpectedResult(), bug.getActualResult(), bug.getEnvironment(),
                bug.getAffectedVersion(), bug.getSeverity(), bug.getPriority(), bug.getStatus(),
                bug.getReporter().getName(), bug.getAssignee() == null ? null : bug.getAssignee().getName(),
                bug.getDueDate(), bug.getReopenCount(), bug.getCreatedAt(), bug.getUpdatedAt(),
                exportedComments, fixes, entries, files);
    }

    /** The last part of a path, whichever separator it uses; the full path is not exported. */
    private static String fileName(String path) {
        int cut = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return cut < 0 ? path : path.substring(cut + 1);
    }
}
