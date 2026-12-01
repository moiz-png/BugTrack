package com.bugtrack.event;

import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Notification;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates the in-app notifications (FR-26): when a bug is assigned to someone, resolved, closed, reopened,
 * rejected, commented on, or when a user is mentioned. The person who caused the event is never notified about
 * their own action, and deactivated users are skipped.
 *
 * <p>The notification for an assignment is saved by the JDBC assignment DAO in the same transaction as the
 * assignment (FR-16), so events that say {@link BugEvent#notificationRecorded()} are skipped here.</p>
 */
public class NotificationListener implements BugEventListener {

    private final NotificationRepository notifications;
    private final UserRepository users;

    /**
     * Creates the listener.
     *
     * @param notifications where notifications are saved
     * @param users         where the Admins to tell about new bugs are found
     */
    public NotificationListener(NotificationRepository notifications, UserRepository users) {
        if (notifications == null || users == null) {
            throw new IllegalArgumentException("notifications and users are required");
        }
        this.notifications = notifications;
        this.users = users;
    }

    @Override
    public void onEvent(BugEvent event) {
        Bug bug = event.bug();
        User actor = event.actor();
        String number = "#" + bug.getId();
        switch (event.type()) {
            case REPORTED -> {
                for (User admin : users.findActiveByRole(Role.ADMIN)) {
                    send(admin, actor, bug, "New bug " + number + " needs triage: " + bug.getTitle());
                }
            }
            case ASSIGNED -> {
                if (!event.notificationRecorded() && event.target() != null) {
                    send(event.target(), actor, bug, "You have been assigned bug " + number + ": " + bug.getTitle());
                }
            }
            case RESOLVED -> send(bug.getReporter(), actor, bug,
                    "Bug " + number + " has a fix waiting for your verification.");
            case VERIFIED -> sendToReporterAndAssignee(event,
                    "Bug " + number + " was verified and closed by " + actor.getName() + ".");
            case REOPENED -> send(bug.getAssignee(), actor, bug,
                    "Bug " + number + " was reopened: " + event.detail());
            case REJECTED -> send(bug.getReporter(), actor, bug,
                    "Bug " + number + " was rejected: " + event.detail());
            case COMMENTED -> sendToReporterAndAssignee(event, actor.getName() + " commented on bug " + number + ".");
            case MENTIONED -> send(event.target(), actor, bug,
                    actor.getName() + " mentioned you on bug " + number + ".");
            case EDITED, EDIT_UNDONE, ATTACHED, WORK_STARTED -> {
                // nobody needs to be told about these
            }
        }
    }

    private void sendToReporterAndAssignee(BugEvent event, String message) {
        Map<Long, User> recipients = new LinkedHashMap<>();
        recipients.put(event.bug().getReporter().getId(), event.bug().getReporter());
        if (event.bug().getAssignee() != null) {
            recipients.put(event.bug().getAssignee().getId(), event.bug().getAssignee());
        }
        recipients.values().forEach(user -> send(user, event.actor(), event.bug(), message));
    }

    private void send(User recipient, User actor, Bug bug, String message) {
        if (recipient == null || !recipient.isActive() || recipient.getId().equals(actor.getId())) {
            return;
        }
        notifications.save(new Notification(recipient, bug, message));
    }
}
