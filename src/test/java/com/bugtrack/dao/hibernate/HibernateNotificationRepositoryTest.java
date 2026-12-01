package com.bugtrack.dao.hibernate;

import com.bugtrack.testsupport.DatabaseTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Notification;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibernateNotificationRepositoryTest extends DatabaseTestBase {

    private HibernateNotificationRepository notifications;

    @BeforeEach
    void createRepository() {
        notifications = new HibernateNotificationRepository(sessionFactory);
    }

    @Test
    void listsAUsersNotificationsNewestFirstWithTheBug() {
        List<Notification> list = notifications.findByUser(2);

        assertEquals(2, list.size());
        assertEquals(2L, list.get(0).getBug().getId(), "the assignment from 72 hours ago is newer than the reopen");
        assertEquals("Bug table does not refresh after assigning a bug", list.get(0).getBug().getTitle());
        assertEquals(6L, list.get(1).getBug().getId());
        assertTrue(notifications.findByUser(3).isEmpty());
    }

    @Test
    void countsUnreadNotifications() {
        assertEquals(2, notifications.countUnread(2));
        assertEquals(2, notifications.countUnread(1));
        assertEquals(0, notifications.countUnread(3));
    }

    @Test
    void marksOneNotificationAsRead() {
        long id = notifications.findByUser(2).get(0).getId();

        assertTrue(notifications.markRead(id));

        assertEquals(1, notifications.countUnread(2));
        assertTrue(notifications.findById(id).orElseThrow().isRead());
        assertFalse(notifications.markRead(9999));
    }

    @Test
    void marksAllOfAUsersNotificationsAsRead() {
        assertEquals(2, notifications.markAllRead(1));

        assertEquals(0, notifications.countUnread(1));
        assertEquals(2, notifications.countUnread(2), "other users are not affected");
        assertEquals(0, notifications.markAllRead(1), "nothing left to change");
    }

    @Test
    void savesANewNotification() {
        var bug = new HibernateBugRepository(sessionFactory).findById(8).orElseThrow();
        var recipient = new HibernateUserRepository(sessionFactory).findById(3).orElseThrow();

        Notification saved = notifications.save(new Notification(recipient, bug, "You have been assigned bug #8"));

        assertNotNull(saved.getId());
        assertEquals(1, notifications.countUnread(3));
        assertEquals("You have been assigned bug #8", notifications.findByUser(3).get(0).getMessage());
    }
}
