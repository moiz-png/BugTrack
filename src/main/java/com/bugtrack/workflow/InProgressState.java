package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import java.util.EnumSet;

/**
 * The developer is working on the bug. It can be reassigned, or the developer can submit a fix.
 */
final class InProgressState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    InProgressState() {
        super(EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.RESOLVE));
    }

    @Override
    public BugStatus status() {
        return BugStatus.IN_PROGRESS;
    }

    @Override
    public void assign(Bug bug, User developer) {
        requireGiven(developer, "developer");
        bug.setAssignee(developer);
        bug.setStatus(BugStatus.ASSIGNED);   // the new developer has not started yet
    }

    @Override
    public void resolve(Bug bug, Resolution resolution) {
        requireGiven(resolution, "fix");
        resolution.setBug(bug);
        bug.setStatus(BugStatus.RESOLVED);
    }
}
