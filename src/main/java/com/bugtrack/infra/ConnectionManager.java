package com.bugtrack.infra;

import com.bugtrack.exception.DataAccessException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * The one HikariCP connection pool of the application (Singleton pattern).
 *
 * <p>Several desktop clients can use the same MySQL server at once because every request borrows a connection
 * from this pool instead of opening its own (NFR-12). The JDBC DAOs call {@link #getConnection()}; Hibernate
 * uses the same pool through {@link #getDataSource()}, so there is only ever one pool.</p>
 *
 * <p>Always borrow with try-with-resources: closing a pooled connection returns it to the pool.</p>
 * <pre>{@code
 * try (Connection c = ConnectionManager.getInstance().getConnection()) {
 *     c.setAutoCommit(false);
 *     // ... PreparedStatements ...
 *     c.commit();
 * }
 * }</pre>
 */
public final class ConnectionManager {

    private static ConnectionManager instance;

    private final HikariDataSource dataSource;

    private ConnectionManager(DatabaseConfig config) {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("bugtrack-pool");
        hikari.setJdbcUrl(config.getUrl());
        hikari.setUsername(config.getUsername());
        hikari.setPassword(config.getPassword());
        hikari.setMaximumPoolSize(config.getMaximumPoolSize());
        hikari.setMinimumIdle(config.getMinimumIdle());
        try {
            this.dataSource = new HikariDataSource(hikari);
        } catch (RuntimeException e) {
            throw new DataAccessException("Cannot connect to the database at " + config.getUrl()
                    + ". Check that the server is running and that db.url, db.username and db.password in"
                    + " config/db.properties are correct.", e);
        }
    }

    /**
     * Returns the pool, creating it on first use from {@link DatabaseConfig#load()}.
     *
     * @return the single instance
     * @throws DataAccessException if the configuration is missing or the database cannot be reached
     */
    public static synchronized ConnectionManager getInstance() {
        if (instance == null) {
            instance = new ConnectionManager(DatabaseConfig.load());
        }
        return instance;
    }

    /**
     * Starts the pool with an explicit configuration instead of the configuration file. Any pool that is already
     * running is closed first. Tests use this to point the application at an in-memory database.
     *
     * @param config the settings to use
     * @return the new single instance
     * @throws DataAccessException if the database cannot be reached
     */
    public static synchronized ConnectionManager initialize(DatabaseConfig config) {
        shutdown();
        instance = new ConnectionManager(config);
        return instance;
    }

    /**
     * Closes the pool and forgets the instance. The next {@link #getInstance()} call starts a new pool.
     * Call this when the application exits.
     */
    public static synchronized void shutdown() {
        if (instance != null) {
            instance.dataSource.close();
            instance = null;
        }
    }

    /**
     * Borrows a connection from the pool. Close it to give it back.
     *
     * @return an open connection with auto-commit on
     * @throws SQLException if no connection becomes available in time
     */
    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    /**
     * Returns the pool as a standard {@link DataSource}, which is what Hibernate needs.
     *
     * @return the pooled data source
     */
    public DataSource getDataSource() {
        return dataSource;
    }
}
