package com.bugtrack.testsupport;

import com.bugtrack.infra.ConnectionManager;
import com.bugtrack.infra.DatabaseConfig;
import com.bugtrack.infra.HibernateUtil;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import org.h2.tools.RunScript;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * Gives every test a fresh in-memory database built from the real {@code schema.sql} and {@code seed.sql}, and
 * starts the real pool and session factory on it.
 *
 * <p>Seed ids used by the tests: users 1 Ayesha (admin), 2 Ali (developer), 3 Bilal (developer), 4 Hina (QA),
 * 5 Usman (QA); projects 1 BugTrack Desktop and 2 Campus Portal; bugs 1 to 12.</p>
 */
public abstract class DatabaseTestBase {

    /** The session factory on the test database. */
    protected SessionFactory sessionFactory;

    /** The pool on the test database. */
    protected ConnectionManager connections;

    @BeforeEach
    protected void startDatabase() throws Exception {
        String url = "jdbc:h2:mem:test" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1";
        DatabaseConfig config = new DatabaseConfig(url, "sa", "", 4, 1, Map.of());
        connections = ConnectionManager.initialize(config);
        try (Connection connection = connections.getConnection()) {
            run(connection, "/db/schema.sql");
            run(connection, "/db/seed.sql");
        }
        sessionFactory = HibernateUtil.initialize(config).getSessionFactory();
    }

    @AfterEach
    protected void stopDatabase() {
        HibernateUtil.shutdown();
        ConnectionManager.shutdown();
    }

    /**
     * Runs a query that returns one number.
     *
     * @param sql a query with a single numeric result
     * @return the number
     * @throws SQLException if the query fails
     */
    protected long scalar(String sql) throws SQLException {
        try (Connection c = connections.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /**
     * Runs a query that returns one text value.
     *
     * @param sql a query with a single text result
     * @return the text, or {@code null}
     * @throws SQLException if the query fails
     */
    protected String text(String sql) throws SQLException {
        try (Connection c = connections.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static void run(Connection connection, String resource) throws Exception {
        try (InputStream in = DatabaseTestBase.class.getResourceAsStream(resource);
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            RunScript.execute(connection, reader);
        }
    }
}
