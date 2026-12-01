package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.domain.Resolution;
import java.util.List;
import java.util.Optional;
import org.hibernate.SessionFactory;

/**
 * {@link ResolutionRepository} on Hibernate.
 */
public class HibernateResolutionRepository extends HibernateRepositorySupport implements ResolutionRepository {

    private static final String SELECT_RESOLUTION = "select r from Resolution r join fetch r.resolvedBy"
            + " where r.bug.id = :bugId";

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateResolutionRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public List<Resolution> findByBug(long bugId) {
        return read(session -> session
                .createQuery(SELECT_RESOLUTION + " order by r.resolvedAt, r.id", Resolution.class)
                .setParameter("bugId", bugId)
                .list());
    }

    @Override
    public Optional<Resolution> findLatestByBug(long bugId) {
        return read(session -> session
                .createQuery(SELECT_RESOLUTION + " order by r.resolvedAt desc, r.id desc", Resolution.class)
                .setParameter("bugId", bugId)
                .setMaxResults(1)
                .uniqueResultOptional());
    }

    @Override
    public Resolution save(Resolution resolution) {
        return write(session -> persistOrMerge(session, resolution, resolution.getId()));
    }
}
