package com.bugtrack.snapshot;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Keeps each user's {@link UserSettings} in their own file in a settings folder: saved when the application
 * exits, restored at login (FR-36).
 *
 * <p>Loading never fails. A new user, a missing file, or a file that cannot be read all give default settings, so
 * a bad settings file can never stop someone from logging in. A file that is damaged or from an incompatible
 * version is renamed to {@code *.bad} instead of deleted, so it can still be inspected, and the next save starts
 * a fresh file.</p>
 */
public class SettingsStore {

    private static final System.Logger LOG = System.getLogger(SettingsStore.class.getName());

    private final Path directory;

    /**
     * Creates a store that keeps its files in a folder. The folder is created on the first save.
     *
     * @param directory the settings folder
     */
    public SettingsStore(Path directory) {
        if (directory == null) {
            throw new IllegalArgumentException("directory must not be null");
        }
        this.directory = directory;
    }

    /**
     * Creates a store in the standard place: the {@code .bugtrack} folder in the user's home directory.
     *
     * @return the store
     */
    public static SettingsStore inUserHome() {
        return new SettingsStore(Path.of(System.getProperty("user.home"), ".bugtrack"));
    }

    /**
     * Returns the file that holds one user's settings.
     *
     * @param userId the user's id
     * @return the file; it may not exist yet
     */
    public Path fileFor(long userId) {
        return directory.resolve("settings-" + userId + ".ser");
    }

    /**
     * Restores a user's settings.
     *
     * @param userId the user's id
     * @return the saved settings, or the defaults if there are none or they cannot be read
     */
    public UserSettings load(long userId) {
        Path file = fileFor(userId);
        if (!Files.isRegularFile(file)) {
            return new UserSettings();
        }
        try {
            return SnapshotIO.read(file.toFile(), SnapshotKind.SETTINGS, UserSettings.class);
        } catch (InvalidSnapshotException e) {
            LOG.log(System.Logger.Level.WARNING, "Ignoring unusable settings file " + file + ": " + e.getMessage());
            setAside(file);
            return new UserSettings();
        } catch (IOException e) {
            LOG.log(System.Logger.Level.WARNING, "Cannot read settings file " + file + ": " + e.getMessage());
            return new UserSettings();
        }
    }

    /**
     * Saves a user's settings, replacing their earlier ones.
     *
     * @param userId   the user's id
     * @param settings the settings to save
     * @throws IOException if the folder or file cannot be written; the earlier settings are kept
     */
    public void save(long userId, UserSettings settings) throws IOException {
        Files.createDirectories(directory);
        File file = fileFor(userId).toFile();
        SnapshotIO.write(file, SnapshotKind.SETTINGS, settings);
    }

    private static void setAside(Path file) {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(System.Logger.Level.WARNING, "Could not set aside " + file + ": " + e.getMessage());
        }
    }
}
