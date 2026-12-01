package com.bugtrack.dao;

import com.bugtrack.domain.Notification;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes {@link Notification notifications} (FR-26, FR-27).
 */
public interface NotificationRepository {

    /**
     * Finds a notification.
     *
     * @param id the notification's id
     * @return the notification, or empty if there is none
     */
    Optional<Notification> findById(long id);

    /**
     * Lists a user's notifications, newest first, with the bug loaded.
     *
     * @param userId the recipient's id
     * @return the notifications, read and unread
     */
    List<Notification> findByUser(long userId);

    /**
     * Counts a user's unread notifications. The UI refreshes this number every 30 seconds.
     *
     * @param userId the recipient's id
     * @return the number of unread notifications
     */
    long countUnread(long userId);

    /**
     * Saves a notification.
     *
     * @param notification the notification to save
     * @return the saved notification, with its id filled in
     */
    Notification save(Notification notification);

    /**
     * Marks one notification as read.
     *
     * @param id the notification's id
     * @return {@code true} if it existed
     */
    boolean markRead(long id);

    /**
     * Marks all of a user's notifications as read.
     *
     * @param userId the recipient's id
     * @return how many notifications changed
     */
    int markAllRead(long userId);
}
