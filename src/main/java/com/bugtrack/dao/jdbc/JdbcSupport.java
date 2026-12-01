package com.bugtrack.dao.jdbc;

import com.bugtrack.exception.DataAccessException;
import com.bugtrack.infra.ConnectionManager;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Shared plumbing for the JDBC DAOs: borrow a connection from the pool, run a unit of work, and translate
 * {@link SQLException} into {@link DataAccessException}.
 *
 * <p>A transaction turns auto-commit off, commits when the work finishes and rolls back if it throws anything, so
 * a half-finished change is never saved (NFR-10). The connection always goes back to the pool in auto-commit
 * mode.</p>
 */
abstract class JdbcSupport {

    /** A step that needs a connection and may throw {@link SQLException}. */
    @FunctionalInterface
    protected interface JdbcWork<T> {
        /**
         * Does the work.
         *
         * @param connection the connection to use
         * @return the result
         * @throws SQLException if a statement fails
         */
        T run(Connection connection) throws SQLException;
    }

    private final ConnectionManager connections;

    /**
     * Creates a DAO on a connection pool.
     *
     * @param connections the pool to borrow connections from
     */
    protected JdbcSupport(ConnectionManager connections) {
        if (connections == null) {
            throw new IllegalArgumentException("connections must not be null");
        }
        this.connections = connections;
    }

    /**
     * Runs read-only work on a pooled connection.
     *
     * @param work the work to do
     * @param <T>  the result type
     * @return what the work returned
     * @throws DataAccessException if the database fails
     */
    protected <T> T query(JdbcWork<T> work) {
        try (Connection connection = connections.getConnection()) {
            return work.run(connection);
        } catch (SQLException e) {
            throw new DataAccessException("Database query failed: " + e.getMessage(), e);
        }
    }

    /**
     * Runs work in one transaction: commit if it returns, roll back if it throws.
     *
     * @param work the work to do
     * @param <T>  the result type
     * @return what the work returned
     * @throws DataAccessException if the database fails or the work refuses; nothing is saved in that case
     */
    protected <T> T inTransaction(JdbcWork<T> work) {
        try (Connection connection = connections.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                rollbackQuietly(connection);
                if (e instanceof SQLException sql) {
                    throw new DataAccessException("Database transaction failed and was rolled back: "
                            + sql.getMessage(), sql);
                }
                throw (RuntimeException) e;
            } finally {
                restoreAutoCommit(connection);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Cannot get a database connection: " + e.getMessage(), e);
        }
    }

    private static void rollbackQuietly(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // the original failure is the one worth reporting
        }
    }

    private static void restoreAutoCommit(Connection connection) {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException ignored) {
            // the pool discards a connection that is no longer usable
        }
    }
}
