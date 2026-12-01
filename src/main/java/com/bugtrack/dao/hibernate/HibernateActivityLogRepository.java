package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.domain.ActivityLog;
import java.util.List;
import org.hibernate.SessionFactory;

/**
 * {@link ActivityLogRepository} on Hibernate. The history is append-only, so saving an entry that already has an
 * id is refused.
 */
public class HibernateActivityLogRepository extends HibernateRepositorySupport implements ActivityLogRepository {

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateActivityLogRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public List<ActivityLog> findByBug(long bugId) {
        return read(session -> session
                .createQuery("select l from ActivityLog l join fetch l.actor where l.bug.id = :bugId"
                        + " order by l.timestamp, l.id", ActivityLog.class)
                .setParameter("bugId", bugId)
                .list());
    }

    @Override
    public ActivityLog save(ActivityLog entry) {
        if (entry.getId() != null) {
            throw new IllegalArgumentException("History entries are append-only and cannot be updated: " + entry);
        }
        return write(session -> {
            session.persist(entry);
            return entry;
        });
    }
}
