package com.bugtrack.event;

/**
 * The kinds of entry in a bug's change history (FR-28). The history stores the constant's name; {@link #label()}
 * is the sentence the user interface shows.
 */
public enum ActivityAction {
    /** The bug was reported. The new value is its first status. */
    REPORTED("Reported the bug"),
    /** The bug's details were edited. */
    EDITED("Edited the bug details"),
    /** An earlier edit was undone (FR-37). */
    EDIT_UNDONE("Undid the last edit"),
    /** A file was attached. The new value is the file name. */
    ATTACHMENT_ADDED("Attached a file"),
    /** The bug was assigned for the first time. Old value empty, new value the developer. */
    ASSIGNED("Assigned the bug"),
    /** The bug was given to another developer. Old and new value are the two developers. */
    REASSIGNED("Reassigned the bug"),
    /** The status changed. Old and new value are the two statuses (as constant names). */
    STATUS_CHANGED("Changed status"),
    /** QA's reason for reopening a bug (FR-24). The new value is the reason. */
    REOPEN_REASON("Reopen reason"),
    /** The Admin's reason for rejecting a bug (FR-20). The new value is the reason. */
    REJECT_REASON("Reject reason");

    private final String label;

    ActivityAction(String label) {
        this.label = label;
    }

    /**
     * Returns the sentence shown to the user.
     *
     * @return for example "Changed status"
     */
    public String label() {
        return label;
    }

    /**
     * Turns a stored action name into its sentence. A name that is not (or no longer) known is returned unchanged,
     * so old history never fails to display.
     *
     * @param name the stored action, for example {@code STATUS_CHANGED}
     * @return the sentence, or {@code name} itself if it is unknown
     */
    public static String labelOf(String name) {
        for (ActivityAction action : values()) {
            if (action.name().equals(name)) {
                return action.label;
            }
        }
        return name;
    }
}
