package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import java.util.EnumSet;

/**
 * The fix is submitted. This is a short stop: the bug moves on to QA verification straight away (FR-19).
 */
final class ResolvedState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    ResolvedState() {
        super(EnumSet.of(LifecycleAction.SUBMIT_TO_QA));
    }

    @Override
    public BugStatus status() {
        return BugStatus.RESOLVED;
    }

    @Override
    public void submitToQa(Bug bug) {
        bug.setStatus(BugStatus.QA_VERIFICATION);
    }
}
