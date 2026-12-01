package com.bugtrack.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;
import java.util.UUID;
import org.hibernate.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibernateUtilTest {

    private DatabaseConfig config;

    @BeforeEach
    void startPool() {
        config = new DatabaseConfig("jdbc:h2:mem:hu" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "",
                4, 1, Map.of("hibernate.hbm2ddl.auto", "create-drop"));
        ConnectionManager.initialize(config);
    }

    @AfterEach
    void stopEverything() {
        HibernateUtil.shutdown();
        ConnectionManager.shutdown();
    }

    @Test
    void isASingleton() {
        HibernateUtil first = HibernateUtil.initialize(config);

        assertSame(first, HibernateUtil.getInstance());
        assertSame(first.getSessionFactory(), HibernateUtil.getInstance().getSessionFactory());
    }

    @Test
    void savesAndLoadsEntitiesThroughTheSharedPool() {
        SessionFactoryHolder holder = new SessionFactoryHolder(HibernateUtil.initialize(config));

        Long id;
        try (Session session = holder.open()) {
            session.beginTransaction();
            User user = new User("Arham", "arham@bugtrack.dev", "$2a$10$hash", Role.ADMIN);
            session.persist(user);
            session.getTransaction().commit();
            id = user.getId();
        }
        try (Session session = holder.open()) {
            assertEquals("arham@bugtrack.dev", session.find(User.class, id).getEmail());
        }

        // Hibernate and JDBC share one pool, so it ends up with no leaked connections
        HikariDataSource pool = (HikariDataSource) ConnectionManager.getInstance().getDataSource();
        assertEquals(0, pool.getHikariPoolMXBean().getActiveConnections());
    }

    @Test
    void shutdownClosesTheSessionFactoryButNotThePool() {
        HibernateUtil first = HibernateUtil.initialize(config);

        HibernateUtil.shutdown();

        assertFalse(first.getSessionFactory().isOpen());
        assertFalse(((HikariDataSource) ConnectionManager.getInstance().getDataSource()).isClosed());
    }

    @Test
    void initializeReplacesTheRunningSessionFactory() {
        HibernateUtil first = HibernateUtil.initialize(config);

        HibernateUtil second = HibernateUtil.initialize(config);

        assertNotSame(first, second);
        assertFalse(first.getSessionFactory().isOpen());
        assertTrue(second.getSessionFactory().isOpen());
    }

    /** Small helper so the test reads clearly. */
    private record SessionFactoryHolder(HibernateUtil util) {
        Session open() {
            return util.getSessionFactory().openSession();
        }
    }
}
