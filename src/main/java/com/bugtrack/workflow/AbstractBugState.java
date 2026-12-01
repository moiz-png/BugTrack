package com.bugtrack.workflow;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.ValidationException;
import java.util.EnumSet;
import java.util.Set;

/**
 * Base class of the eight states. By default every move is illegal and throws; each state overrides only the moves
 * it allows (FR-17). The messages say what the bug needs instead, because the user interface shows them as they
 * are.
 */
abstract class AbstractBugState implements BugState {

    private final Set<LifecycleAction> allowed;

    /**
     * Creates a state.
     *
     * @param allowed the moves this state allows
     */
    protected AbstractBugState(Set<LifecycleAction> allowed) {
        this.allowed = allowed.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(allowed));
    }

    @Override
    public Set<LifecycleAction> allowedActions() {
        return allowed;
    }

    @Override
    public void assign(Bug bug, User developer) {
        throw illegal(LifecycleAction.ASSIGN, bug);
    }

    @Override
    public void startWork(Bug bug) {
        throw illegal(LifecycleAction.START_WORK, bug);
    }

    @Override
    public void resolve(Bug bug, Resolution resolution) {
        throw illegal(LifecycleAction.RESOLVE, bug);
    }

    @Override
    public void submitToQa(Bug bug) {
        throw illegal(LifecycleAction.SUBMIT_TO_QA, bug);
    }

    @Override
    public void verify(Bug bug) {
        throw illegal(LifecycleAction.VERIFY, bug);
    }

    @Override
    public void reopen(Bug bug, String reason) {
        throw illegal(LifecycleAction.REOPEN, bug);
    }

    @Override
    public void reject(Bug bug, String reason) {
        throw illegal(LifecycleAction.REJECT, bug);
    }

    /**
     * Builds the exception for a move this state does not allow.
     *
     * @param action the move that was tried
     * @param bug    the bug
     * @return the exception to throw
     */
    protected IllegalTransitionException illegal(LifecycleAction action, Bug bug) {
        if (allowed.isEmpty()) {
            return new IllegalTransitionException("Bug #" + bug.getId() + " is already " + status().label()
                    + " and cannot be changed any more.");
        }
        return new IllegalTransitionException(switch (action) {
            case ASSIGN -> "Bug #" + bug.getId() + " cannot be assigned while it is " + status().label() + ".";
            case START_WORK -> "Work can only start on an assigned or reopened bug.";
            case RESOLVE -> "Only bugs that are In Progress can be resolved.";
            case SUBMIT_TO_QA -> "Only resolved bugs can be sent to QA verification.";
            case VERIFY -> "Only bugs waiting in QA Verification can be closed.";
            case REOPEN -> "Only bugs waiting in QA Verification can be reopened.";
            case REJECT -> "Only new bugs can be rejected.";
        });
    }

    /**
     * Checks that a required reason was given.
     *
     * @param reason the text
     * @param doing  what the reason is for, for example "reopening"
     * @return the reason without surrounding spaces
     * @throws ValidationException if the reason is missing or blank
     */
    protected static String requireReason(String reason, String doing) {
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("Give a reason for " + doing + " the bug.");
        }
        return reason.trim();
    }

    /**
     * Checks that a required value was given.
     *
     * @param value the value
     * @param what  what it is, for the message
     * @throws ValidationException if the value is missing
     */
    protected static void requireGiven(Object value, String what) {
        if (value == null) {
            throw new ValidationException("A " + what + " is required.");
        }
    }
}
