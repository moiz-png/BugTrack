package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import java.util.EnumSet;

/**
 * The fix waits for a QA tester: verify it to close the bug, or reopen it.
 */
final class QAVerificationState extends AbstractBugState {

    /** Creates the state. Use {@link BugStates#of(BugStatus)}; one instance is shared by every bug. */
    QAVerificationState() {
        super(EnumSet.of(LifecycleAction.VERIFY, LifecycleAction.REOPEN));
    }

    @Override
    public BugStatus status() {
        return BugStatus.QA_VERIFICATION;
    }

    @Override
    public void verify(Bug bug) {
        bug.setStatus(BugStatus.CLOSED);
    }

    @Override
    public void reopen(Bug bug, String reason) {
        requireReason(reason, "reopening");
        bug.setReopenCount(bug.getReopenCount() + 1);
        bug.setStatus(BugStatus.REOPENED);
    }
}
