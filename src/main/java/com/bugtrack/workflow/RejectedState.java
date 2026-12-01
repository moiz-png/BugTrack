package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import java.util.EnumSet;

/**
 * The Admin / PM rejected the bug as invalid or a duplicate. This is a final state: no move is possible.
 */
final class RejectedState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    RejectedState() {
        super(EnumSet.noneOf(LifecycleAction.class));
    }

    @Override
    public BugStatus status() {
        return BugStatus.REJECTED;
    }
}
