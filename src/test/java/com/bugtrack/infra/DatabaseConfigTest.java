package com.bugtrack.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.exception.DataAccessException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseConfigTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearSystemProperty() {
        System.clearProperty(DatabaseConfig.CONFIG_PROPERTY);
    }

    private Path write(String content) throws IOException {
        Path file = tempDir.resolve("db.properties");
        Files.writeString(file, content);
        return file;
    }

    @Test
    void loadsAllValuesFromAFile() throws IOException {
        Path file = write("""
                db.url=jdbc:mysql://localhost:3306/bugtrack
                db.username=bugtrack
                db.password=s3cret
                db.pool.maximumSize=20
                db.pool.minimumIdle=5
                """);

        DatabaseConfig config = DatabaseConfig.load(file);

        assertEquals("jdbc:mysql://localhost:3306/bugtrack", config.getUrl());
        assertEquals("bugtrack", config.getUsername());
        assertEquals("s3cret", config.getPassword());
        assertEquals(20, config.getMaximumPoolSize());
        assertEquals(5, config.getMinimumIdle());
    }

    @Test
    void poolSettingsAreOptional() throws IOException {
        DatabaseConfig config = DatabaseConfig.load(write("db.url=jdbc:h2:mem:x\ndb.username=sa\n"));

        assertEquals(10, config.getMaximumPoolSize());
        assertEquals(2, config.getMinimumIdle());
        assertEquals("", config.getPassword());
    }

    @Test
    void hibernateSettingsArePassedThrough() throws IOException {
        DatabaseConfig config = DatabaseConfig.load(write("""
                db.url=jdbc:h2:mem:x
                db.username=sa
                hibernate.show_sql=true
                hibernate.hbm2ddl.auto = validate
                other.setting=ignored
                """));

        assertEquals(2, config.getHibernateProperties().size());
        assertEquals("true", config.getHibernateProperties().get("hibernate.show_sql"));
        assertEquals("validate", config.getHibernateProperties().get("hibernate.hbm2ddl.auto"));
    }

    @Test
    void missingFileExplainsWhatToDo() {
        DataAccessException e = assertThrows(DataAccessException.class,
                () -> DatabaseConfig.load(tempDir.resolve("nope.properties")));

        assertTrue(e.getMessage().contains("db.example.properties"), e.getMessage());
    }

    @Test
    void missingRequiredSettingNamesTheKey() throws IOException {
        Path file = write("db.username=sa\n");

        DataAccessException e = assertThrows(DataAccessException.class, () -> DatabaseConfig.load(file));

        assertTrue(e.getMessage().contains("db.url"), e.getMessage());
    }

    @Test
    void rejectsNumbersThatAreNotNumbers() throws IOException {
        Path file = write("db.url=jdbc:h2:mem:x\ndb.username=sa\ndb.pool.maximumSize=lots\n");

        DataAccessException e = assertThrows(DataAccessException.class, () -> DatabaseConfig.load(file));

        assertTrue(e.getMessage().contains("db.pool.maximumSize"), e.getMessage());
    }

    @Test
    void rejectsMinimumIdleAboveMaximumPoolSize() {
        Properties p = new Properties();
        p.setProperty("db.url", "jdbc:h2:mem:x");
        p.setProperty("db.username", "sa");
        p.setProperty("db.pool.maximumSize", "3");
        p.setProperty("db.pool.minimumIdle", "4");

        assertThrows(DataAccessException.class, () -> DatabaseConfig.fromProperties(p));
    }

    @Test
    void passwordIsNeverPrinted() throws IOException {
        DatabaseConfig config = DatabaseConfig.load(write("db.url=jdbc:h2:mem:x\ndb.username=sa\ndb.password=s3cret\n"));

        assertFalse(config.toString().contains("s3cret"));
    }

    @Test
    void systemPropertyOverridesTheDefaultLocation() throws IOException {
        Path file = write("db.url=jdbc:h2:mem:fromproperty\ndb.username=sa\n");
        System.setProperty(DatabaseConfig.CONFIG_PROPERTY, file.toString());

        assertEquals("jdbc:h2:mem:fromproperty", DatabaseConfig.load().getUrl());
    }

    @Test
    void theShippedTemplateIsValid() {
        DatabaseConfig config = DatabaseConfig.load(Path.of("config", "db.example.properties"));

        assertTrue(config.getUrl().startsWith("jdbc:mysql://"));
        assertEquals("bugtrack", config.getUsername());
        assertEquals(10, config.getMaximumPoolSize());
    }
}
