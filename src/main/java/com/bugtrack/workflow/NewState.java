package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.User;
import java.util.EnumSet;

/**
 * The bug was just reported and waits for the Admin / PM to triage it: assign it to a developer or reject it.
 */
final class NewState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    NewState() {
        super(EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.REJECT));
    }

    @Override
    public BugStatus status() {
        return BugStatus.NEW;
    }

    @Override
    public void assign(Bug bug, User developer) {
        requireGiven(developer, "developer");
        bug.setAssignee(developer);
        bug.setStatus(BugStatus.ASSIGNED);
    }

    @Override
    public void reject(Bug bug, String reason) {
        requireReason(reason, "rejecting");
        bug.setStatus(BugStatus.REJECTED);
    }
}
