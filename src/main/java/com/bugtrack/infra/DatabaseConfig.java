package com.bugtrack.infra;

import com.bugtrack.exception.DataAccessException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * The database settings, read from an external file so that credentials never live in the source code or in Git
 * (NFR-04). The template is {@code config/db.example.properties}; each developer copies it to
 * {@code config/db.properties} and fills in their own values.
 *
 * <p>The file is looked up in this order:</p>
 * <ol>
 *   <li>the path in the system property {@value #CONFIG_PROPERTY}</li>
 *   <li>the path in the environment variable {@value #CONFIG_ENV}</li>
 *   <li>{@code config/db.properties} in the working directory</li>
 * </ol>
 *
 * <p>Keys: {@code db.url}, {@code db.username}, {@code db.password} (required), {@code db.pool.maximumSize}
 * and {@code db.pool.minimumIdle} (optional). Any key that starts with {@code hibernate.} is passed straight to
 * Hibernate, for example {@code hibernate.show_sql=true}.</p>
 *
 * <p>Instances are immutable. The password is never included in {@link #toString()}.</p>
 */
public final class DatabaseConfig {

    /** System property that points to the configuration file. */
    public static final String CONFIG_PROPERTY = "bugtrack.db.config";
    /** Environment variable that points to the configuration file. */
    public static final String CONFIG_ENV = "BUGTRACK_DB_CONFIG";
    /** Default location of the configuration file, relative to the working directory. */
    public static final Path DEFAULT_PATH = Path.of("config", "db.properties");

    private static final int DEFAULT_MAXIMUM_POOL_SIZE = 10;
    private static final int DEFAULT_MINIMUM_IDLE = 2;
    private static final String HIBERNATE_PREFIX = "hibernate.";

    private final String url;
    private final String username;
    private final String password;
    private final int maximumPoolSize;
    private final int minimumIdle;
    private final Map<String, String> hibernateProperties;

    /**
     * Creates a configuration. Use {@link #load()} or {@link #fromProperties(Properties)} in normal code.
     *
     * @param url                 the JDBC URL
     * @param username            the database user
     * @param password            the database password
     * @param maximumPoolSize     the most connections the pool may open
     * @param minimumIdle         the number of idle connections the pool keeps ready
     * @param hibernateProperties extra settings passed to Hibernate (keys start with {@code hibernate.})
     */
    public DatabaseConfig(String url, String username, String password, int maximumPoolSize, int minimumIdle,
                          Map<String, String> hibernateProperties) {
        if (url == null || url.isBlank()) {
            throw new DataAccessException("db.url must not be empty");
        }
        if (maximumPoolSize < 1) {
            throw new DataAccessException("db.pool.maximumSize must be at least 1, but was " + maximumPoolSize);
        }
        if (minimumIdle < 0 || minimumIdle > maximumPoolSize) {
            throw new DataAccessException("db.pool.minimumIdle must be between 0 and db.pool.maximumSize ("
                    + maximumPoolSize + "), but was " + minimumIdle);
        }
        this.url = url;
        this.username = username;
        this.password = password;
        this.maximumPoolSize = maximumPoolSize;
        this.minimumIdle = minimumIdle;
        this.hibernateProperties = Collections.unmodifiableMap(new LinkedHashMap<>(hibernateProperties));
    }

    /**
     * Loads the configuration from the location described in the class documentation.
     *
     * @return the configuration
     * @throws DataAccessException if the file is missing, unreadable or incomplete
     */
    public static DatabaseConfig load() {
        return load(locate());
    }

    /**
     * Loads the configuration from a specific file.
     *
     * @param file the properties file
     * @return the configuration
     * @throws DataAccessException if the file is missing, unreadable or incomplete
     */
    public static DatabaseConfig load(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new DataAccessException("Database configuration not found: " + file.toAbsolutePath()
                    + ". Copy config/db.example.properties to config/db.properties and fill in your own values"
                    + " (or point -D" + CONFIG_PROPERTY + " / " + CONFIG_ENV + " at your file).");
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        } catch (IOException e) {
            throw new DataAccessException("Cannot read database configuration " + file.toAbsolutePath(), e);
        }
        return fromProperties(properties);
    }

    /**
     * Builds a configuration from already loaded properties.
     *
     * @param properties the properties, using the keys described in the class documentation
     * @return the configuration
     * @throws DataAccessException if a required key is missing or a number is invalid
     */
    public static DatabaseConfig fromProperties(Properties properties) {
        Map<String, String> hibernate = new LinkedHashMap<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith(HIBERNATE_PREFIX)) {
                hibernate.put(key, properties.getProperty(key).trim());
            }
        }
        return new DatabaseConfig(
                required(properties, "db.url"),
                required(properties, "db.username"),
                properties.getProperty("db.password", ""),
                integer(properties, "db.pool.maximumSize", DEFAULT_MAXIMUM_POOL_SIZE),
                integer(properties, "db.pool.minimumIdle", DEFAULT_MINIMUM_IDLE),
                hibernate);
    }

    private static Path locate() {
        String fromProperty = System.getProperty(CONFIG_PROPERTY);
        if (fromProperty != null && !fromProperty.isBlank()) {
            return Path.of(fromProperty);
        }
        String fromEnv = System.getenv(CONFIG_ENV);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return Path.of(fromEnv);
        }
        return DEFAULT_PATH;
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new DataAccessException("Missing required setting \"" + key + "\" in the database configuration");
        }
        return value.trim();
    }

    private static int integer(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new DataAccessException("Setting \"" + key + "\" must be a whole number, but was \"" + value + "\"", e);
        }
    }

    /** @return the JDBC URL */
    public String getUrl() {
        return url;
    }

    /** @return the database user */
    public String getUsername() {
        return username;
    }

    /** @return the database password */
    public String getPassword() {
        return password;
    }

    /** @return the most connections the pool may open */
    public int getMaximumPoolSize() {
        return maximumPoolSize;
    }

    /** @return the number of idle connections the pool keeps ready */
    public int getMinimumIdle() {
        return minimumIdle;
    }

    /** @return extra settings for Hibernate, read-only; every key starts with {@code hibernate.} */
    public Map<String, String> getHibernateProperties() {
        return hibernateProperties;
    }

    @Override
    public String toString() {
        return "DatabaseConfig{url=" + url + ", username=" + username + ", password=****, maximumPoolSize="
                + maximumPoolSize + ", minimumIdle=" + minimumIdle + '}';
    }
}
