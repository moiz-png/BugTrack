package com.bugtrack.command;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * The commands a user has run in this session, most recent last, so the last one can be undone (FR-37). It keeps
 * only the most recent {@value #LIMIT} so it cannot grow without end.
 *
 * <p>Each logged-in user has their own history. It is not thread-safe on its own; callers synchronize on it.</p>
 */
public class CommandHistory {

    /** The most commands kept; older ones are forgotten. */
    public static final int LIMIT = 20;

    private final Deque<EditCommand> done = new ArrayDeque<>();

    /**
     * Runs a command and remembers it. If it fails, it is not remembered.
     *
     * @param command the command
     */
    public void run(EditCommand command) {
        command.execute();
        done.addLast(command);
        if (done.size() > LIMIT) {
            done.removeFirst();
        }
    }

    /**
     * Undoes the most recent command. If undoing fails, the command stays in the history.
     *
     * @return the command that was undone, or empty if there is nothing to undo
     */
    public Optional<EditCommand> undoLast() {
        EditCommand last = done.peekLast();
        if (last == null) {
            return Optional.empty();
        }
        last.undo();
        done.removeLast();
        return Optional.of(last);
    }

    /**
     * Tells whether there is something to undo.
     *
     * @return {@code true} if at least one command is remembered
     */
    public boolean canUndo() {
        return !done.isEmpty();
    }

    /**
     * Returns the most recent command without undoing it.
     *
     * @return the command, or empty
     */
    public Optional<EditCommand> peek() {
        return Optional.ofNullable(done.peekLast());
    }

    /**
     * Forgets every command, for example when the user logs out.
     */
    public void clear() {
        done.clear();
    }

    /**
     * Drops the most recent command without undoing it, for when it can no longer be undone.
     */
    public void discardLast() {
        done.pollLast();
    }
}
