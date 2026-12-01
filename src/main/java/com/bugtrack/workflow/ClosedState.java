package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import java.util.EnumSet;

/**
 * The fix was verified. This is a final state: no move is possible.
 */
final class ClosedState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    ClosedState() {
        super(EnumSet.noneOf(LifecycleAction.class));
    }

    @Override
    public BugStatus status() {
        return BugStatus.CLOSED;
    }
}
