package com.bugtrack.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks that every entity maps to a schema Hibernate can create, and that a full object graph survives a
 * save and reload. Runs against an in-memory H2 database, so no MySQL server is needed.
 */
class EntityMappingTest {

    private static StandardServiceRegistry registry;
    private static SessionFactory sessionFactory;

    @BeforeAll
    static void startHibernate() {
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.connection.url", "jdbc:h2:mem:mapping;DB_CLOSE_DELAY=-1")
                .applySetting("hibernate.connection.driver_class", "org.h2.Driver")
                .applySetting("hibernate.hbm2ddl.auto", "create-drop")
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
    static void stopHibernate() {
        if (sessionFactory != null) {
            sessionFactory.close();
        }
    }

    @Test
    void fullObjectGraphRoundTrips() {
        Long bugId;
        try (Session session = sessionFactory.openSession()) {
            session.beginTransaction();

            User admin = new User("Arham", "arham@bugtrack.dev", "$2a$10$hash", Role.ADMIN);
            User dev = new User("Ahsan", "ahsan@bugtrack.dev", "$2a$10$hash", Role.DEVELOPER);
            User qa = new User("Moiz", "moiz@bugtrack.dev", "$2a$10$hash", Role.QA_TESTER);
            session.persist(admin);
            session.persist(dev);
            session.persist(qa);

            Project project = new Project("BugTrack", "Bug tracker", "1.0", admin);
            Module module = new Module("Login");
            project.addModule(module);
            session.persist(project);
            project.addMember(dev, "Lead developer");
            project.addMember(qa, "Tester");
            session.flush();

            Bug bug = new Bug(project, qa, "Login button does nothing", "Click login, nothing happens",
                    "1. Open app 2. Click Login", Severity.MAJOR);
            bug.setModule(module);
            bug.setAssignee(dev);
            bug.setDueDate(LocalDate.of(2026, 12, 20));
            Comment comment = new Comment(qa, "Seen on Windows 11");
            bug.addComment(comment);
            comment.addReply(new Comment(dev, "Looking into it"));
            bug.addAttachment(new Attachment(qa, "attachments/1/shot.png", "image/png"));
            bug.addResolution(new Resolution(dev, "Null listener", "Registered the listener", "abc1234"));
            session.persist(bug);

            session.persist(new ActivityLog(bug, admin, "ASSIGNED", null, "Ahsan"));
            session.persist(new Notification(dev, bug, "Bug assigned to you"));

            session.getTransaction().commit();
            bugId = bug.getId();
        }

        try (Session session = sessionFactory.openSession()) {
            Bug bug = session.find(Bug.class, bugId);
            assertNotNull(bug);
            assertEquals(BugStatus.NEW, bug.getStatus());
            assertEquals(Priority.MEDIUM, bug.getPriority());
            assertEquals(0, bug.getReopenCount());
            assertNotNull(bug.getCreatedAt());
            assertNotNull(bug.getUpdatedAt());
            assertEquals(LocalDate.of(2026, 12, 20), bug.getDueDate());
            assertEquals("Login", bug.getModule().getName());
            assertEquals(Role.DEVELOPER, bug.getAssignee().getRole());
            assertEquals(Role.QA_TESTER, bug.getReporter().getRole());

            assertEquals(2, bug.getComments().size());
            assertEquals(1, bug.getAttachments().size());
            assertEquals(1, bug.getResolutions().size());
            assertEquals("abc1234", bug.getResolutions().get(0).getCommitRef());

            Comment reply = bug.getComments().stream()
                    .filter(c -> c.getParent() != null)
                    .findFirst()
                    .orElseThrow();
            assertEquals("Looking into it", reply.getBody());
            assertEquals(bug, reply.getBug());

            assertEquals(2, bug.getProject().getMembers().size());
            assertEquals(1, bug.getProject().getModules().size());

            List<ActivityLog> log = session
                    .createQuery("from ActivityLog where bug = :bug", ActivityLog.class)
                    .setParameter("bug", bug)
                    .list();
            assertEquals(1, log.size());
            assertNull(log.get(0).getOldValue());
            assertEquals("Ahsan", log.get(0).getNewValue());
            assertNotNull(log.get(0).getTimestamp());

            List<Notification> unread = session
                    .createQuery("from Notification where recipient = :user and read = false", Notification.class)
                    .setParameter("user", bug.getAssignee())
                    .list();
            assertEquals(1, unread.size());
        }
    }

    @Test
    void emailMustBeUnique() {
        try (Session session = sessionFactory.openSession()) {
            session.beginTransaction();
            session.persist(new User("A", "dup@bugtrack.dev", "h", Role.ADMIN));
            session.getTransaction().commit();
        }
        try (Session session = sessionFactory.openSession()) {
            session.beginTransaction();
            boolean rejected = false;
            try {
                // With identity ids, persist() inserts immediately, so the violation surfaces here.
                session.persist(new User("B", "dup@bugtrack.dev", "h", Role.DEVELOPER));
                session.flush();
            } catch (RuntimeException e) {
                rejected = true;
            } finally {
                session.getTransaction().rollback();
            }
            assertTrue(rejected, "a second user with the same email must be rejected");
        }
    }

    @Test
    void newUserIsActiveAndOnlyHashIsStored() {
        User user = new User("C", "c@bugtrack.dev", "$2a$10$hash", Role.QA_TESTER);
        assertTrue(user.isActive());
        assertEquals("$2a$10$hash", user.getPasswordHash());
    }

    @Test
    void statusKnowsWhetherABugIsStillOpen() {
        assertTrue(BugStatus.NEW.isOpen());
        assertTrue(BugStatus.REOPENED.isOpen());
        assertFalse(BugStatus.CLOSED.isOpen());
        assertFalse(BugStatus.REJECTED.isOpen());
        assertEquals(8, BugStatus.values().length);
    }
}
