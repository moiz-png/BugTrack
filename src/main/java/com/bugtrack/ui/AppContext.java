package com.bugtrack.ui;

import com.bugtrack.ui.backend.Backends;
import com.bugtrack.ui.backend.UiBackend;
import javafx.application.HostServices;

import java.io.File;
import java.util.Objects;

/**
 * Holds the objects the whole UI shares: the backend and the platform's host services.
 * <p>The backend is chosen by {@link Backends#create()}: the real database when {@code config/db.properties}
 * exists, otherwise the sample data. Call {@link #useBackend(UiBackend)} to replace it.</p>
 */
public final class AppContext {

    private static UiBackend backend = Backends.create();
    private static HostServices hostServices;

    private AppContext() {
    }

    /**
     * @return the backend every screen talks to
     */
    public static UiBackend backend() {
        return backend;
    }

    /**
     * Replaces the backend, e.g. with the adapter over the real services.
     *
     * @param newBackend the backend to use from now on
     */
    public static void useBackend(UiBackend newBackend) {
        backend = Objects.requireNonNull(newBackend);
    }

    static void setHostServices(HostServices services) {
        hostServices = services;
    }

    /**
     * Opens a file (such as an attachment) in the operating system's default program.
     *
     * @param path the file to open
     */
    public static void openFile(String path) {
        if (hostServices != null) {
            hostServices.showDocument(new File(path).toURI().toString());
        }
    }
}
