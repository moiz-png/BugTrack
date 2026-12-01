package com.bugtrack.ui.backend;

import com.bugtrack.exception.DataAccessException;
import com.bugtrack.infra.ConnectionManager;
import com.bugtrack.infra.HibernateUtil;
import com.bugtrack.service.impl.ServiceContainer;
import com.bugtrack.snapshot.SettingsStore;
import java.util.Locale;

/**
 * Chooses the backend the application starts with.
 *
 * <p>By default ({@code auto}) it uses the real database when {@code config/db.properties} exists and the database
 * can be reached, and falls back to the sample data of {@link FakeBackend} otherwise, saying why on the console, so
 * the application always starts. The system property {@value #MODE_PROPERTY} overrides this:</p>
 * <ul>
 *   <li>{@code fake}: always use the sample data (nothing is saved)</li>
 *   <li>{@code service}: always use the real database and fail with a clear message if it cannot be reached</li>
 * </ul>
 */
public final class Backends {

    /** The system property that forces a backend: {@code auto} (default), {@code fake} or {@code service}. */
    public static final String MODE_PROPERTY = "bugtrack.backend";

    private static final System.Logger LOG = System.getLogger(Backends.class.getName());

    private Backends() {
    }

    /**
     * Creates the backend for this run.
     *
     * @return the real {@link ServiceBackend} or the sample-data {@link FakeBackend}
     * @throws DataAccessException only in {@code service} mode, if the database is not configured or not reachable
     */
    public static UiBackend create() {
        String mode = System.getProperty(MODE_PROPERTY, "auto").trim().toLowerCase(Locale.ROOT);
        if (mode.equals("fake")) {
            LOG.log(System.Logger.Level.INFO, "Using the sample data backend (" + MODE_PROPERTY + "=fake).");
            return new FakeBackend();
        }
        try {
            ServiceBackend backend = new ServiceBackend(ServiceContainer.connect(SettingsStore.inUserHome()));
            Runtime.getRuntime().addShutdownHook(new Thread(Backends::closeDatabase, "bugtrack-shutdown"));
            LOG.log(System.Logger.Level.INFO, "Connected to the database.");
            return backend;
        } catch (DataAccessException e) {
            if (mode.equals("service")) {
                throw e;
            }
            LOG.log(System.Logger.Level.WARNING, "Using the sample data backend because the database is not"
                    + " available: " + e.getMessage());
            closeDatabase();
            return new FakeBackend();
        }
    }

    /** Closes the Hibernate session factory and the connection pool. Safe to call more than once. */
    public static void closeDatabase() {
        HibernateUtil.shutdown();
        ConnectionManager.shutdown();
    }
}
