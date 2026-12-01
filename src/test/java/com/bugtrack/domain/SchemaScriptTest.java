package com.bugtrack.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.h2.tools.RunScript;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Runs the real {@code db/schema.sql} and {@code db/seed.sql} (on H2 in MySQL mode) and checks that the
 * result matches the ER diagram and that the Hibernate entities can read and write it.
 */
class SchemaScriptTest {

    private static final String URL =
            "jdbc:h2:mem:schemascript;MODE=MySQL;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1";

    private static StandardServiceRegistry registry;
    private static SessionFactory sessionFactory;

    @BeforeAll
    static void createDatabase() throws Exception {
        try (Connection connection = DriverManager.getConnection(URL)) {
            runScript(connection, "/db/schema.sql");
            runScript(connection, "/db/seed.sql");
        }
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.connection.url", URL)
                .applySetting("hibernate.connection.driver_class", "org.h2.Driver")
                .build();
        sessionFactory = new MetadataSources(registry)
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
    }

    @AfterAll
    static void closeDatabase() {
        if (sessionFactory != null) {
            sessionFactory.close();
        }
    }

    private static void runScript(Connection connection, String resource) throws Exception {
        try (InputStream in = SchemaScriptTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource + " must be on the classpath");
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                RunScript.execute(connection, reader);
            }
        }
    }

    private static int count(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(URL);
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void schemaHasTenTablesAndNineteenForeignKeys() throws SQLException {
        assertEquals(10, count("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'"
                + " AND TABLE_TYPE = 'BASE TABLE'"));
        assertEquals(19, count("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS"
                + " WHERE CONSTRAINT_TYPE = 'FOREIGN KEY'"));
    }

    @Test
    void schemaCanBeRunTwice() throws Exception {
        try (Connection connection = DriverManager.getConnection(URL)) {
            runScript(connection, "/db/schema.sql");
        }
    }

    @Test
    void seedDataIsLoaded() throws SQLException {
        assertEquals(5, count("SELECT COUNT(*) FROM users"));
        assertEquals(2, count("SELECT COUNT(*) FROM projects"));
        assertEquals(7, count("SELECT COUNT(*) FROM modules"));
        assertEquals(12, count("SELECT COUNT(*) FROM bugs"));
        // RESOLVED is only transitional (FR-19: a resolved bug moves to QA Verification automatically)
        assertEquals(7, count("SELECT COUNT(DISTINCT status) FROM bugs"), "every status except RESOLVED");
        assertEquals(0, count("SELECT COUNT(*) FROM bugs WHERE status = 'RESOLVED'"));
    }

    @Test
    void hibernateReadsTheSeedData() {
        try (Session session = sessionFactory.openSession()) {
            List<Bug> bugs = session.createQuery("from Bug order by id", Bug.class).list();
            assertEquals(12, bugs.size());

            Bug reopened = session.find(Bug.class, 6L);
            assertEquals(BugStatus.REOPENED, reopened.getStatus());
            assertEquals(1, reopened.getReopenCount());
            assertEquals("Bug Board", reopened.getModule().getName());
            assertEquals(Role.DEVELOPER, reopened.getAssignee().getRole());
            assertEquals(1, reopened.getResolutions().size());

            Bug withReply = session.find(Bug.class, 2L);
            assertEquals(2, withReply.getComments().size());
            assertTrue(withReply.getComments().stream().anyMatch(c -> c.getParent() != null));

            User admin = session.createQuery("from User where email = :e", User.class)
                    .setParameter("e", "admin@bugtrack.dev").getSingleResult();
            assertTrue(admin.getPasswordHash().startsWith("$2a$10$"), "only BCrypt hashes are stored");
            assertTrue(admin.isActive());
        }
    }

    @Test
    void hibernateReadsProjectMembersFromTheRealSchema() {
        // guards the @MapsId join columns: they must be project_id and user_id, as in schema.sql
        try (Session session = sessionFactory.openSession()) {
            Project project = session.find(Project.class, 1L);
            assertEquals(5, project.getMembers().size());
            assertEquals(4, project.getModules().size());
            assertTrue(project.getMembers().stream()
                    .anyMatch(m -> "Developer".equals(m.getProjectRole()) && m.getUser().getRole() == Role.DEVELOPER));
        }
    }

    @Test
    void hibernateCanSaveANewBugAndTheDatabaseFillsTheDefaults() {
        Long id;
        try (Session session = sessionFactory.openSession()) {
            session.beginTransaction();
            Project project = session.find(Project.class, 1L);
            User reporter = session.find(User.class, 4L);
            Bug bug = new Bug(project, reporter, "Brand new bug", "Description", "Steps", Severity.MINOR);
            session.persist(bug);
            session.getTransaction().commit();
            id = bug.getId();
        }
        try (Session session = sessionFactory.openSession()) {
            Bug bug = session.find(Bug.class, id);
            assertEquals(BugStatus.NEW, bug.getStatus());
            assertEquals(Priority.MEDIUM, bug.getPriority());
            assertEquals(0, bug.getReopenCount());
        }
        // remove it again so the other tests still see exactly the seed data
        try (Session session = sessionFactory.openSession()) {
            session.beginTransaction();
            session.remove(session.find(Bug.class, id));
            session.getTransaction().commit();
        }
    }

    @Test
    void databaseRejectsValuesTheEnumsDoNotAllow() throws SQLException {
        try (Connection c = DriverManager.getConnection(URL); Statement s = c.createStatement()) {
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "UPDATE bugs SET status = 'DONE' WHERE bug_id = 1"));
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "UPDATE users SET role = 'SUPERUSER' WHERE user_id = 1"));
        }
    }

    @Test
    void databaseRejectsOrphansAndDuplicateEmails() throws SQLException {
        try (Connection c = DriverManager.getConnection(URL); Statement s = c.createStatement()) {
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO comments (bug_id, user_id, body) VALUES (9999, 1, 'orphan')"));
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO users (name, email, password_hash, role)"
                            + " VALUES ('Dup', 'admin@bugtrack.dev', 'x', 'ADMIN')"));
        }
    }
}
