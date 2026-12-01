package com.bugtrack.ui.backend;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.exception.DataAccessException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackendsTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void noDatabaseIsConfigured() {
        Backends.closeDatabase();
        System.setProperty("bugtrack.db.config", tempDir.resolve("missing.properties").toString());
    }

    @AfterEach
    void restore() {
        System.clearProperty("bugtrack.db.config");
        System.clearProperty(Backends.MODE_PROPERTY);
        Backends.closeDatabase();
    }

    @Test
    void automaticModeFallsBackToTheSampleDataWhenThereIsNoDatabaseConfiguration() {
        assertInstanceOf(FakeBackend.class, Backends.create());
    }

    @Test
    void fakeModeAlwaysUsesTheSampleData() {
        System.setProperty(Backends.MODE_PROPERTY, "fake");

        assertInstanceOf(FakeBackend.class, Backends.create());
    }

    @Test
    void serviceModeFailsWithAClearMessageInsteadOfFallingBack() {
        System.setProperty(Backends.MODE_PROPERTY, "SERVICE");

        DataAccessException e = assertThrows(DataAccessException.class, Backends::create);

        assertTrue(e.getMessage().contains("db.example.properties"), e.getMessage());
    }

    @Test
    void closingTheDatabaseTwiceIsHarmless() {
        Backends.closeDatabase();
        Backends.closeDatabase();
    }
}
