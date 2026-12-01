package com.bugtrack.infra;

import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Notification;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.ProjectMember;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import com.bugtrack.exception.DataAccessException;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;

/**
 * Owns the one Hibernate {@link SessionFactory} of the application (Singleton pattern).
 *
 * <p>A {@code SessionFactory} is expensive to build and safe to share between threads, so it is created once.
 * Hibernate takes its connections from the {@link ConnectionManager} pool rather than opening its own, and the
 * database dialect is detected from the connection. The tables are created by {@code db/schema.sql}, not by
 * Hibernate; to change that for experiments, put {@code hibernate.hbm2ddl.auto=...} in
 * {@code config/db.properties}.</p>
 *
 * <p>Sessions are cheap and are not thread-safe: open one per unit of work and close it with try-with-resources.</p>
 * <pre>{@code
 * try (Session session = HibernateUtil.getInstance().getSessionFactory().openSession()) {
 *     Bug bug = session.find(Bug.class, 1L);
 * }
 * }</pre>
 */
public final class HibernateUtil {

    private static HibernateUtil instance;

    private final StandardServiceRegistry registry;
    private final SessionFactory sessionFactory;

    private HibernateUtil(ConnectionManager connections, DatabaseConfig config) {
        StandardServiceRegistryBuilder builder = new StandardServiceRegistryBuilder()
                .applySetting(AvailableSettings.JAKARTA_NON_JTA_DATASOURCE, connections.getDataSource());
        config.getHibernateProperties().forEach(builder::applySetting);
        this.registry = builder.build();
        try {
            this.sessionFactory = new MetadataSources(registry)
                    .addAnnotatedClass(User.class)
                    .addAnnotatedClass(Project.class)
                    .addAnnotatedClass(ProjectMember.class)
                    .addAnnotatedClass(Module.class)
                    .addAnnotatedClass(Bug.class)
                    .addAnnotatedClass(Resolution.class)
                    .addAnnotatedClass(Comment.class)
                    .addAnnotatedClass(Attachment.class)
                    .addAnnotatedClass(ActivityLog.class)
                    .addAnnotatedClass(Notification.class)
                    .buildMetadata()
                    .buildSessionFactory();
        } catch (RuntimeException e) {
            StandardServiceRegistryBuilder.destroy(registry);
            throw new DataAccessException("Cannot start Hibernate: " + e.getMessage(), e);
        }
    }

    /**
     * Returns the instance, creating it on first use. This also starts the connection pool if needed.
     *
     * @return the single instance
     * @throws DataAccessException if the configuration is missing or Hibernate cannot start
     */
    public static synchronized HibernateUtil getInstance() {
        if (instance == null) {
            instance = new HibernateUtil(ConnectionManager.getInstance(), DatabaseConfig.load());
        }
        return instance;
    }

    /**
     * Starts Hibernate on the running {@link ConnectionManager} with an explicit configuration. Any instance that
     * is already running is closed first. Tests use this together with
     * {@link ConnectionManager#initialize(DatabaseConfig)}.
     *
     * @param config the settings to use; its Hibernate properties are applied
     * @return the new single instance
     * @throws DataAccessException if Hibernate cannot start
     */
    public static synchronized HibernateUtil initialize(DatabaseConfig config) {
        shutdown();
        instance = new HibernateUtil(ConnectionManager.getInstance(), config);
        return instance;
    }

    /**
     * Closes the {@code SessionFactory} and forgets the instance. The connection pool is not closed; call
     * {@link ConnectionManager#shutdown()} for that. Call both when the application exits.
     */
    public static synchronized void shutdown() {
        if (instance != null) {
            instance.sessionFactory.close();
            StandardServiceRegistryBuilder.destroy(instance.registry);
            instance = null;
        }
    }

    /**
     * Returns the shared session factory.
     *
     * @return the session factory
     */
    public SessionFactory getSessionFactory() {
        return sessionFactory;
    }
}
