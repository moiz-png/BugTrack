package com.bugtrack.dao.hibernate;

import com.bugtrack.exception.DataAccessException;
import java.util.function.Function;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;

/**
 * Shared plumbing for the Hibernate repositories: one short session per operation, a transaction around every
 * write, and any Hibernate failure reported as a {@link DataAccessException}.
 *
 * <p>Sessions are not kept open between calls, so the entities a repository returns are detached. Each
 * repository therefore loads the associations that callers need before it closes the session.</p>
 */
abstract class HibernateRepositorySupport {

    private final SessionFactory sessionFactory;

    /**
     * Creates a repository on a session factory.
     *
     * @param sessionFactory the factory to open sessions from
     */
    protected HibernateRepositorySupport(SessionFactory sessionFactory) {
        if (sessionFactory == null) {
            throw new IllegalArgumentException("sessionFactory must not be null");
        }
        this.sessionFactory = sessionFactory;
    }

    /**
     * Runs a read in its own session.
     *
     * @param work the work to do
     * @param <T>  the result type
     * @return what the work returned
     * @throws DataAccessException if the database fails
     */
    protected <T> T read(Function<Session, T> work) {
        try (Session session = sessionFactory.openSession()) {
            return work.apply(session);
        } catch (DataAccessException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataAccessException("Database read failed: " + e.getMessage(), e);
        }
    }

    /**
     * Runs a write in its own session and transaction. The transaction is committed when the work returns and
     * rolled back if it throws.
     *
     * @param work the work to do
     * @param <T>  the result type
     * @return what the work returned
     * @throws DataAccessException if the database fails; nothing is saved in that case
     */
    protected <T> T write(Function<Session, T> work) {
        try (Session session = sessionFactory.openSession()) {
            Transaction tx = session.beginTransaction();
            try {
                T result = work.apply(session);
                tx.commit();
                return result;
            } catch (RuntimeException e) {
                rollbackQuietly(tx);
                if (e instanceof DataAccessException dae) {
                    throw dae;
                }
                throw new DataAccessException("Database write failed: " + e.getMessage(), e);
            }
        } catch (DataAccessException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataAccessException("Database write failed: " + e.getMessage(), e);
        }
    }

    /**
     * Inserts a new entity, or updates a stored one.
     *
     * @param session the open session
     * @param entity  the entity to save
     * @param id      the entity's id, {@code null} if it is new
     * @param <T>     the entity type
     * @return the entity that is now managed by the session: the argument itself for an insert, a merged copy for
     *         an update
     */
    protected static <T> T persistOrMerge(Session session, T entity, Object id) {
        if (id == null) {
            session.persist(entity);
            return entity;
        }
        return session.merge(entity);
    }

    private static void rollbackQuietly(Transaction tx) {
        try {
            if (tx.isActive()) {
                tx.rollback();
            }
        } catch (RuntimeException ignored) {
            // the original failure is the one worth reporting
        }
    }
}
