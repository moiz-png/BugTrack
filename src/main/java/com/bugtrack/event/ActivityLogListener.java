package com.bugtrack.event;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.BugStatus;

/**
 * Writes every change to a bug into its history (FR-28, NFR-16): who did it, what, the old and the new value, and
 * when. The history is append-only.
 *
 * <p>Assignments are saved by the JDBC assignment DAO in the same transaction as the change (FR-16), so events that
 * say {@link BugEvent#historyRecorded()} are skipped here.</p>
 */
public class ActivityLogListener implements BugEventListener {

    private final ActivityLogRepository history;

    /**
     * Creates the listener.
     *
     * @param history where history entries are saved
     */
    public ActivityLogListener(ActivityLogRepository history) {
        if (history == null) {
            throw new IllegalArgumentException("history must not be null");
        }
        this.history = history;
    }

    @Override
    public void onEvent(BugEvent event) {
        if (event.historyRecorded()) {
            return;
        }
        BugStatus now = event.bug().getStatus();
        switch (event.type()) {
            case REPORTED -> add(event, ActivityAction.REPORTED, null, now.name());
            case EDITED -> add(event, ActivityAction.EDITED, null, event.detail());
            case EDIT_UNDONE -> add(event, ActivityAction.EDIT_UNDONE, null, event.detail());
            case ATTACHED -> add(event, ActivityAction.ATTACHMENT_ADDED, null, event.detail());
            case ASSIGNED -> add(event, ActivityAction.ASSIGNED, null,
                    event.target() == null ? null : event.target().getName());
            case WORK_STARTED -> status(event, event.previousStatus(), now);
            case RESOLVED -> {
                // the fix was submitted, then the bug moved on to QA straight away (FR-19)
                status(event, event.previousStatus(), BugStatus.RESOLVED);
                status(event, BugStatus.RESOLVED, now);
            }
            case VERIFIED -> status(event, event.previousStatus(), now);
            case REOPENED -> {
                status(event, event.previousStatus(), now);
                add(event, ActivityAction.REOPEN_REASON, null, event.detail());
            }
            case REJECTED -> {
                status(event, event.previousStatus(), now);
                add(event, ActivityAction.REJECT_REASON, null, event.detail());
            }
            case COMMENTED, MENTIONED -> {
                // comments are their own record; they are not part of the change history
            }
        }
    }

    private void status(BugEvent event, BugStatus from, BugStatus to) {
        add(event, ActivityAction.STATUS_CHANGED, from == null ? null : from.name(), to.name());
    }

    private void add(BugEvent event, ActivityAction action, String oldValue, String newValue) {
        history.save(new ActivityLog(event.bug(), event.actor(), action.name(), oldValue, newValue));
    }
}
