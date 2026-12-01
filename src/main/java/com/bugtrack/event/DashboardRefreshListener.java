package com.bugtrack.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tells the dashboards that their numbers may be out of date (FR-31). Every bug event counts as a change. A
 * screen either registers a callback with {@link #onChange(Runnable)} or remembers {@link #version()} and reloads
 * when it differs.
 *
 * <p>Callbacks run on the thread that published the event, which is a background thread, so a JavaFX screen must
 * hand the work over with {@code Platform.runLater}.</p>
 */
public class DashboardRefreshListener implements BugEventListener {

    private final AtomicLong version = new AtomicLong();
    private final List<Runnable> callbacks = new CopyOnWriteArrayList<>();

    @Override
    public void onEvent(BugEvent event) {
        version.incrementAndGet();
        for (Runnable callback : callbacks) {
            callback.run();
        }
    }

    /**
     * Returns a number that goes up by one for every bug event.
     *
     * @return the current change count
     */
    public long version() {
        return version.get();
    }

    /**
     * Registers something to run after every bug event.
     *
     * @param callback the code to run
     */
    public void onChange(Runnable callback) {
        callbacks.add(callback);
    }
}
