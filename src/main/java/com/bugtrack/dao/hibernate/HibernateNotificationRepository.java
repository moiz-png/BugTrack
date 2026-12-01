package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.domain.Notification;
import java.util.List;
import java.util.Optional;
import org.hibernate.SessionFactory;

/**
 * {@link NotificationRepository} on Hibernate.
 */
public class HibernateNotificationRepository extends HibernateRepositorySupport implements NotificationRepository {

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateNotificationRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public Optional<Notification> findById(long id) {
        return read(session -> session
                .createQuery("select n from Notification n join fetch n.bug where n.id = :id", Notification.class)
                .setParameter("id", id)
                .uniqueResultOptional());
    }

    @Override
    public List<Notification> findByUser(long userId) {
        return read(session -> session
                .createQuery("select n from Notification n join fetch n.bug where n.recipient.id = :userId"
                        + " order by n.createdAt desc, n.id desc", Notification.class)
                .setParameter("userId", userId)
                .list());
    }

    @Override
    public long countUnread(long userId) {
        return read(session -> session
                .createQuery("select count(n) from Notification n where n.recipient.id = :userId and n.read = false",
                        Long.class)
                .setParameter("userId", userId)
                .getSingleResult());
    }

    @Override
    public Notification save(Notification notification) {
        return write(session -> persistOrMerge(session, notification, notification.getId()));
    }

    @Override
    public boolean markRead(long id) {
        return write(session -> session
                .createMutationQuery("update Notification n set n.read = true where n.id = :id")
                .setParameter("id", id)
                .executeUpdate() > 0);
    }

    @Override
    public int markAllRead(long userId) {
        return write(session -> session
                .createMutationQuery("update Notification n set n.read = true"
                        + " where n.recipient.id = :userId and n.read = false")
                .setParameter("userId", userId)
                .executeUpdate());
    }
}
