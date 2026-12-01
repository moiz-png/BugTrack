package com.bugtrack.service.impl;

import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.domain.Notification;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.NotificationService;
import java.util.List;

/**
 * {@link NotificationService} on a {@link NotificationRepository}. A user can only read and change their own
 * notifications.
 */
public class NotificationServiceImpl implements NotificationService {

    private final AuthService auth;
    private final NotificationRepository notifications;

    /**
     * Creates the service.
     *
     * @param auth          checks who is acting
     * @param notifications where notifications are read and changed
     */
    public NotificationServiceImpl(AuthService auth, NotificationRepository notifications) {
        if (auth == null || notifications == null) {
            throw new IllegalArgumentException("auth and notifications are required");
        }
        this.auth = auth;
        this.notifications = notifications;
    }

    @Override
    public List<Notification> list(long actorId) {
        auth.authenticate(actorId);
        return notifications.findByUser(actorId);
    }

    @Override
    public long countUnread(long actorId) {
        auth.authenticate(actorId);
        return notifications.countUnread(actorId);
    }

    @Override
    public void markRead(long actorId, long notificationId) {
        auth.authenticate(actorId);
        Notification notification = notifications.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("The notification does not exist."));
        if (!notification.getRecipient().getId().equals(actorId)) {
            throw new PermissionDeniedException("You can only mark your own notifications as read.");
        }
        notifications.markRead(notificationId);
    }

    @Override
    public int markAllRead(long actorId) {
        auth.authenticate(actorId);
        return notifications.markAllRead(actorId);
    }
}
