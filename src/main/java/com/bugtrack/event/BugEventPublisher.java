package com.bugtrack.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The subject of the Observer pattern: services publish what happened to a bug, and every subscribed
 * {@link BugEventListener} is told, in the order they subscribed.
 *
 * <p>The change that caused the event has already been saved by the time listeners run. A listener that fails
 * therefore must not undo it or stop the others: its exception is logged and the next listener still runs.</p>
 */
public class BugEventPublisher {

    private static final System.Logger LOG = System.getLogger(BugEventPublisher.class.getName());

    private final List<BugEventListener> listeners = new CopyOnWriteArrayList<>();

    /**
     * Subscribes a listener to every event.
     *
     * @param listener the listener
     */
    public void subscribe(BugEventListener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("listener must not be null");
        }
        listeners.add(listener);
    }

    /**
     * Stops telling a listener about events.
     *
     * @param listener the listener to remove
     */
    public void unsubscribe(BugEventListener listener) {
        listeners.remove(listener);
    }

    /**
     * Tells every listener about an event.
     *
     * @param event what happened
     */
    public void publish(BugEvent event) {
        for (BugEventListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.ERROR, listener.getClass().getSimpleName() + " failed on "
                        + event.type() + " of bug #" + event.bug().getId() + ": " + e.getMessage(), e);
            }
        }
    }
}
