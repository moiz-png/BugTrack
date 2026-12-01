package com.bugtrack.service;

import com.bugtrack.domain.Notification;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import java.util.List;

/**
 * A user's in-app notifications (FR-26, FR-27). Notifications are created by the event listeners; this service only
 * reads them and marks them as read. A user only ever sees and changes their own.
 */
public interface NotificationService {

    /**
     * Lists the user's notifications, newest first.
     *
     * @param actorId the logged-in user
     * @return their notifications, read and unread
     * @throws AuthenticationException if the user is not logged in
     */
    List<Notification> list(long actorId);

    /**
     * Counts the user's unread notifications. The UI refreshes this every 30 seconds.
     *
     * @param actorId the logged-in user
     * @return the number of unread notifications
     * @throws AuthenticationException if the user is not logged in
     */
    long countUnread(long actorId);

    /**
     * Marks one of the user's notifications as read.
     *
     * @param actorId        the logged-in user
     * @param notificationId the notification
     * @throws NotFoundException         if it does not exist
     * @throws PermissionDeniedException if it belongs to someone else
     */
    void markRead(long actorId, long notificationId);

    /**
     * Marks all of the user's notifications as read.
     *
     * @param actorId the logged-in user
     * @return how many were changed
     * @throws AuthenticationException if the user is not logged in
     */
    int markAllRead(long actorId);
}
