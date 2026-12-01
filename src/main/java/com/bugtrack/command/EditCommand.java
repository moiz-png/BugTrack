package com.bugtrack.command;

/**
 * An action that can be done and undone (Command pattern, FR-37). A {@link CommandHistory} keeps the commands that
 * were run so the last one can be undone.
 */
public interface EditCommand {

    /**
     * Does the action.
     */
    void execute();

    /**
     * Reverses the action.
     */
    void undo();

    /**
     * Describes the action for the change history.
     *
     * @return for example the names of the details that were edited
     */
    String description();
}
