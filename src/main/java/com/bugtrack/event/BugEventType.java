package com.bugtrack.event;

/**
 * What happened to a bug. The workflow and the services publish one of these; the listeners decide what to do
 * about it (Observer pattern).
 */
public enum BugEventType {
    /** A new bug was reported. */
    REPORTED,
    /** A bug's details were edited. */
    EDITED,
    /** An edit was undone. */
    EDIT_UNDONE,
    /** A file was attached. */
    ATTACHED,
    /** A bug was assigned or reassigned. */
    ASSIGNED,
    /** The developer started work. */
    WORK_STARTED,
    /** The developer submitted a fix; the bug is now in QA verification. */
    RESOLVED,
    /** QA verified the fix and the bug was closed. */
    VERIFIED,
    /** QA reopened the bug. */
    REOPENED,
    /** The Admin rejected the bug. */
    REJECTED,
    /** A comment was posted. */
    COMMENTED,
    /** A user was mentioned in a comment. */
    MENTIONED
}
