package com.bugtrack.event;

/**
 * Something that wants to know when a bug changes (Observer pattern). New behaviour, such as sending an email
 * (an optional extension), is one more listener; the workflow code does not change.
 */
public interface BugEventListener {

    /**
     * Called after a bug has been changed and saved.
     *
     * @param event what happened
     */
    void onEvent(BugEvent event);
}
