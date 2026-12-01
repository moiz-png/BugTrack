package com.bugtrack.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.exception.DataAccessException;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ConnectionManagerTest {

    private static DatabaseConfig h2(int maxPool) {
        return new DatabaseConfig("jdbc:h2:mem:cm" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "",
                maxPool, 1, Map.of());
    }

    @AfterEach
    void closePool() {
        ConnectionManager.shutdown();
    }

    @Test
    void isASingleton() {
        ConnectionManager first = ConnectionManager.initialize(h2(3));

        assertSame(first, ConnectionManager.getInstance());
        assertSame(first, ConnectionManager.getInstance());
    }

    @Test
    void handsOutWorkingConnections() throws SQLException {
        ConnectionManager pool = ConnectionManager.initialize(h2(3));

        try (Connection c = pool.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT 41 + 1")) {
            assertTrue(rs.next());
            assertEquals(42, rs.getInt(1));
        }
    }

    @Test
    void appliesTheConfiguredPoolSize() {
        ConnectionManager pool = ConnectionManager.initialize(h2(7));

        HikariDataSource hikari = (HikariDataSource) pool.getDataSource();
        assertEquals(7, hikari.getMaximumPoolSize());
        assertEquals(1, hikari.getMinimumIdle());
    }

    @Test
    void severalClientsCanWorkAtTheSameTime() throws Exception {
        ConnectionManager pool = ConnectionManager.initialize(h2(3));
        ExecutorService clients = Executors.newFixedThreadPool(5);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                final int n = i;
                results.add(clients.submit(() -> {
                    try (Connection c = pool.getConnection(); Statement s = c.createStatement();
                         ResultSet rs = s.executeQuery("SELECT " + n)) {
                        rs.next();
                        return rs.getInt(1);
                    }
                }));
            }
            for (int i = 0; i < 5; i++) {
                assertEquals(i, results.get(i).get());
            }
        } finally {
            clients.shutdownNow();
        }
    }

    @Test
    void closingAConnectionReturnsItToThePool() throws SQLException {
        ConnectionManager pool = ConnectionManager.initialize(h2(1));

        for (int i = 0; i < 3; i++) {
            try (Connection c = pool.getConnection()) {
                assertTrue(c.isValid(1));
            }
        }
        assertEquals(0, ((HikariDataSource) pool.getDataSource()).getHikariPoolMXBean().getActiveConnections());
    }

    @Test
    void shutdownClosesThePoolAndTheNextInstanceIsNew() {
        ConnectionManager first = ConnectionManager.initialize(h2(2));
        HikariDataSource firstPool = (HikariDataSource) first.getDataSource();

        ConnectionManager.shutdown();
        assertTrue(firstPool.isClosed());

        ConnectionManager second = ConnectionManager.initialize(h2(2));
        assertNotSame(first, second);
    }

    @Test
    void initializeReplacesARunningPool() {
        ConnectionManager first = ConnectionManager.initialize(h2(2));
        HikariDataSource firstPool = (HikariDataSource) first.getDataSource();

        ConnectionManager.initialize(h2(2));

        assertTrue(firstPool.isClosed());
    }

    @Test
    void anUnreachableDatabaseGivesAHelpfulMessage() {
        DatabaseConfig unreachable = new DatabaseConfig("jdbc:mysql://localhost:1/none?connectTimeout=500",
                "u", "p", 2, 0, Map.of());

        DataAccessException e = assertThrows(DataAccessException.class, () -> ConnectionManager.initialize(unreachable));

        assertTrue(e.getMessage().contains("config/db.properties"), e.getMessage());
    }
}
