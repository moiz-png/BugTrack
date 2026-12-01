package com.bugtrack.dao.hibernate;

import com.bugtrack.infra.ConnectionManager;
import com.bugtrack.infra.DatabaseConfig;
import com.bugtrack.infra.HibernateUtil;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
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
abstract class RepositoryTestBase {

    protected SessionFactory sessionFactory;

    @BeforeEach
    void startDatabase() throws Exception {
        String url = "jdbc:h2:mem:repo" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1";
        DatabaseConfig config = new DatabaseConfig(url, "sa", "", 4, 1, Map.of());
        ConnectionManager.initialize(config);
        try (Connection connection = ConnectionManager.getInstance().getConnection()) {
            run(connection, "/db/schema.sql");
            run(connection, "/db/seed.sql");
        }
        sessionFactory = HibernateUtil.initialize(config).getSessionFactory();
    }

    @AfterEach
    void stopDatabase() {
        HibernateUtil.shutdown();
        ConnectionManager.shutdown();
    }

    private static void run(Connection connection, String resource) throws Exception {
        try (InputStream in = RepositoryTestBase.class.getResourceAsStream(resource);
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            RunScript.execute(connection, reader);
        }
    }
}
