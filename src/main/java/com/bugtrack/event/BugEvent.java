package com.bugtrack.event;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.User;

/**
 * Something that happened to a bug, handed to every listener (Observer pattern). It is immutable; the {@code with...}
 * methods return a changed copy.
 *
 * @param type                 what happened
 * @param bug                  the bug as it is after the change
 * @param actor                who did it
 * @param previousStatus       the status before the change, or {@code null} if the status did not change
 * @param detail               extra text such as a reason, a file name or a list of changed fields, or {@code null}
 * @param target               the user the event is about, such as the new assignee or a mentioned user, or
 *                             {@code null}
 * @param historyRecorded      {@code true} if the change history entry was already saved together with the change,
 *                             so the history listener must not write it again
 * @param notificationRecorded {@code true} if the notification was already saved together with the change, so the
 *                             notification listener must not create it again
 */
public record BugEvent(BugEventType type, Bug bug, User actor, BugStatus previousStatus, String detail, User target,
                       boolean historyRecorded, boolean notificationRecorded) {

    /**
     * Checks the required parts.
     *
     * @param type                 what happened
     * @param bug                  the bug
     * @param actor                who did it
     * @param previousStatus       the earlier status, or {@code null}
     * @param detail               extra text, or {@code null}
     * @param target               the user the event is about, or {@code null}
     * @param historyRecorded      whether the history entry is already saved
     * @param notificationRecorded whether the notification is already saved
     */
    public BugEvent {
        if (type == null || bug == null || actor == null) {
            throw new IllegalArgumentException("type, bug and actor are required");
        }
    }

    /**
     * Creates an event with no extra information.
     *
     * @param type  what happened
     * @param bug   the bug after the change
     * @param actor who did it
     * @return the event
     */
    public static BugEvent of(BugEventType type, Bug bug, User actor) {
        return new BugEvent(type, bug, actor, null, null, null, false, false);
    }

    /**
     * Returns a copy that records the status the bug had before.
     *
     * @param previous the earlier status
     * @return the new event
     */
    public BugEvent withPreviousStatus(BugStatus previous) {
        return new BugEvent(type, bug, actor, previous, detail, target, historyRecorded, notificationRecorded);
    }

    /**
     * Returns a copy with extra text.
     *
     * @param text a reason, a file name or similar
     * @return the new event
     */
    public BugEvent withDetail(String text) {
        return new BugEvent(type, bug, actor, previousStatus, text, target, historyRecorded, notificationRecorded);
    }

    /**
     * Returns a copy that names the user the event is about.
     *
     * @param user the new assignee, a mentioned user, ...
     * @return the new event
     */
    public BugEvent withTarget(User user) {
        return new BugEvent(type, bug, actor, previousStatus, detail, user, historyRecorded, notificationRecorded);
    }

    /**
     * Returns a copy that says some parts were already saved together with the change itself.
     *
     * @param history      {@code true} if the history entry is already saved
     * @param notification {@code true} if the notification is already saved
     * @return the new event
     */
    public BugEvent withRecorded(boolean history, boolean notification) {
        return new BugEvent(type, bug, actor, previousStatus, detail, target, history, notification);
    }
}
