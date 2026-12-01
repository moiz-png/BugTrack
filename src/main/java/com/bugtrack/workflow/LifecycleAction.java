package com.bugtrack.workflow;

/**
 * The moves a bug can make along its lifecycle (FR-17 to FR-24). Each {@link BugState} knows which of these it
 * allows; {@link com.bugtrack.security.PermissionPolicy} knows which roles may make them.
 */
public enum LifecycleAction {
    /** Give the bug to a developer (Admin / PM). */
    ASSIGN("assigned"),
    /** The developer starts working on it. */
    START_WORK("started"),
    /** The developer submits a fix. */
    RESOLVE("resolved"),
    /** A resolved bug goes to QA; the system does this automatically. */
    SUBMIT_TO_QA("sent to QA verification"),
    /** QA confirms the fix and closes the bug. */
    VERIFY("closed"),
    /** QA sends the bug back because the fix did not work. */
    REOPEN("reopened"),
    /** The Admin rejects the bug as invalid or a duplicate. */
    REJECT("rejected");

    private final String pastTense;

    LifecycleAction(String pastTense) {
        this.pastTense = pastTense;
    }

    /**
     * Returns the action as it reads in a sentence about a finished move.
     *
     * @return for example "closed" for {@link #VERIFY}
     */
    public String pastTense() {
        return pastTense;
    }
}
