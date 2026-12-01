package com.bugtrack.workflow;

import com.bugtrack.domain.BugStatus;
import java.util.EnumMap;
import java.util.Map;

/**
 * Finds the {@link BugState} for a {@link BugStatus}. Only the status is stored in the database; the matching state
 * object is looked up from it whenever it is needed (FR-17). The states have no fields, so one instance of each is
 * shared by every bug and by every thread.
 */
public final class BugStates {

    private static final Map<BugStatus, BugState> STATES = new EnumMap<>(BugStatus.class);

    static {
        register(new NewState());
        register(new AssignedState());
        register(new InProgressState());
        register(new ResolvedState());
        register(new QAVerificationState());
        register(new ClosedState());
        register(new ReopenedState());
        register(new RejectedState());
    }

    private BugStates() {
    }

    private static void register(BugState state) {
        STATES.put(state.status(), state);
    }

    /**
     * Returns the state for a status.
     *
     * @param status the status
     * @return the state; never {@code null}, because every status has one
     */
    public static BugState of(BugStatus status) {
        return STATES.get(status);
    }
}
