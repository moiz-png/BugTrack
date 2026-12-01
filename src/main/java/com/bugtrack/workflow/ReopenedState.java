package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.User;
import java.util.EnumSet;

/**
 * QA sent the bug back. It returns to its developer, or can be reassigned.
 */
final class ReopenedState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    ReopenedState() {
        super(EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.START_WORK));
    }

    @Override
    public BugStatus status() {
        return BugStatus.REOPENED;
    }

    @Override
    public void assign(Bug bug, User developer) {
        requireGiven(developer, "developer");
        bug.setAssignee(developer);
        bug.setStatus(BugStatus.ASSIGNED);
    }

    @Override
    public void startWork(Bug bug) {
        bug.setStatus(BugStatus.IN_PROGRESS);
    }
}
