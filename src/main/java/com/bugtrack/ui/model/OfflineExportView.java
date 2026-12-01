package com.bugtrack.ui.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * An offline bug export opened for reading (FR-35). It is read-only: nothing in it can be changed or saved back.
 *
 * @param exportedAt when the file was made
 * @param exportedBy who made it, with their role
 * @param bugs       the exported bugs, in the order they were selected
 */
public record OfflineExportView(LocalDateTime exportedAt, String exportedBy, List<Bug> bugs) {

    /**
     * Copies the list so the view cannot be changed.
     */
    public OfflineExportView {
        bugs = List.copyOf(bugs);
    }

    /**
     * One exported bug.
     *
     * @param id      the bug number
     * @param title   the summary
     * @param status  the status label when it was exported
     * @param details the bug's fields, fixes, comments, attachments and history as readable text
     */
    public record Bug(long id, String title, String status, String details) {

        /**
         * @return how the bug is listed, for example {@code #12  Login fails (Closed)}
         */
        @Override
        public String toString() {
            return "#" + id + "  " + title + " (" + status + ")";
        }
    }
}
