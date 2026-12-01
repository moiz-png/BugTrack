package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.User;
import java.util.EnumSet;

/**
 * The bug has a developer who has not started yet. It can be reassigned or started.
 */
final class AssignedState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    AssignedState() {
        super(EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.START_WORK));
    }

    @Override
    public BugStatus status() {
        return BugStatus.ASSIGNED;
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
