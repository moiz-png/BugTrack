package com.bugtrack.workflow;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.ValidationException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The State pattern of FR-17: every status against every move. */
class BugStateTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User developer = user(2, "Ali Raza", Role.DEVELOPER);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);
    private final Project project = project(10, "Desktop", admin);

    /** What the class diagram says each state allows. */
    private static final Map<BugStatus, Set<LifecycleAction>> EXPECTED = new EnumMap<>(BugStatus.class);

    static {
        EXPECTED.put(BugStatus.NEW, EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.REJECT));
        EXPECTED.put(BugStatus.ASSIGNED, EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.START_WORK));
        EXPECTED.put(BugStatus.IN_PROGRESS, EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.RESOLVE));
        EXPECTED.put(BugStatus.RESOLVED, EnumSet.of(LifecycleAction.SUBMIT_TO_QA));
        EXPECTED.put(BugStatus.QA_VERIFICATION, EnumSet.of(LifecycleAction.VERIFY, LifecycleAction.REOPEN));
        EXPECTED.put(BugStatus.CLOSED, EnumSet.noneOf(LifecycleAction.class));
        EXPECTED.put(BugStatus.REOPENED, EnumSet.of(LifecycleAction.ASSIGN, LifecycleAction.START_WORK));
        EXPECTED.put(BugStatus.REJECTED, EnumSet.noneOf(LifecycleAction.class));
    }

    private Bug bugIn(BugStatus status) {
        return bug(7, project, tester, developer, status);
    }

    private Resolution fix() {
        return new Resolution(developer, "root cause", "fix", "abc1234");
    }

    private void perform(LifecycleAction action, Bug bug) {
        switch (action) {
            case ASSIGN -> bug.assign(developer);
            case START_WORK -> bug.startWork();
            case RESOLVE -> bug.resolve(fix());
            case SUBMIT_TO_QA -> bug.submitToQa();
            case VERIFY -> bug.verify();
            case REOPEN -> bug.reopen("the fix does not work");
            case REJECT -> bug.reject("duplicate of #3");
        }
    }

    // ----- the matrix -----

    @Test
    void everyStateAllowsExactlyTheMovesOfTheClassDiagram() {
        for (BugStatus status : BugStatus.values()) {
            assertEquals(EXPECTED.get(status), BugStates.of(status).allowedActions(), status.name());
        }
    }

    @ParameterizedTest
    @EnumSource(BugStatus.class)
    void aMoveSucceedsExactlyWhenTheStateAllowsIt(BugStatus status) {
        for (LifecycleAction action : LifecycleAction.values()) {
            Bug bug = bugIn(status);
            if (EXPECTED.get(status).contains(action)) {
                perform(action, bug);                      // must not throw
            } else {
                assertThrows(IllegalTransitionException.class, () -> perform(action, bug),
                        status + " must not allow " + action);
                assertEquals(status, bug.getStatus(), "a refused move changes nothing");
            }
        }
    }

    @Test
    void aNewBugCannotJumpStraightToClosed() {
        assertThrows(IllegalTransitionException.class, () -> bugIn(BugStatus.NEW).verify());
    }

    @Test
    void noBugCanBeClosedWithoutQaVerification() {
        for (BugStatus status : BugStatus.values()) {
            if (status == BugStatus.QA_VERIFICATION) {
                continue;
            }
            assertThrows(IllegalTransitionException.class, () -> bugIn(status).verify(), status.name());
        }
    }

    @ParameterizedTest
    @EnumSource(value = BugStatus.class, names = {"CLOSED", "REJECTED"})
    void aFinishedBugAllowsNothingAndSaysSo(BugStatus status) {
        BugState state = BugStates.of(status);

        assertTrue(state.allowedActions().isEmpty());
        for (LifecycleAction action : LifecycleAction.values()) {
            IllegalTransitionException e = assertThrows(IllegalTransitionException.class,
                    () -> perform(action, bugIn(status)));
            assertEquals("Bug #7 is already " + status.label() + " and cannot be changed any more.", e.getMessage());
        }
    }

    // ----- what each move does -----

    @Test
    void assigningANewBugSetsTheDeveloperAndMovesItToAssigned() {
        Bug bug = bug(7, project, tester, BugStatus.NEW);

        bug.assign(developer);

        assertSame(developer, bug.getAssignee());
        assertEquals(BugStatus.ASSIGNED, bug.getStatus());
    }

    @Test
    void reassigningChangesTheDeveloperAndNeverLeavesTheBugInProgress() {
        User other = user(3, "Bilal Ahmed", Role.DEVELOPER);
        for (BugStatus status : new BugStatus[] {BugStatus.ASSIGNED, BugStatus.IN_PROGRESS, BugStatus.REOPENED}) {
            Bug bug = bugIn(status);

            bug.assign(other);

            assertSame(other, bug.getAssignee(), status.name());
            assertEquals(BugStatus.ASSIGNED, bug.getStatus(), status + ": the new developer has not started yet");
        }
    }

    @Test
    void startingWorkMovesAssignedAndReopenedBugsToInProgress() {
        for (BugStatus status : new BugStatus[] {BugStatus.ASSIGNED, BugStatus.REOPENED}) {
            Bug bug = bugIn(status);

            bug.startWork();

            assertEquals(BugStatus.IN_PROGRESS, bug.getStatus(), status.name());
        }
    }

    @Test
    void resolvingAttachesTheFixToTheBugAndMovesItToResolved() {
        Bug bug = bugIn(BugStatus.IN_PROGRESS);
        Resolution fix = fix();

        bug.resolve(fix);

        assertEquals(BugStatus.RESOLVED, bug.getStatus());
        assertSame(bug, fix.getBug());
    }

    @Test
    void aResolvedBugMovesOnToQaVerification() {
        Bug bug = bugIn(BugStatus.RESOLVED);

        bug.submitToQa();

        assertEquals(BugStatus.QA_VERIFICATION, bug.getStatus());
    }

    @Test
    void verifyingClosesTheBug() {
        Bug bug = bugIn(BugStatus.QA_VERIFICATION);

        bug.verify();

        assertEquals(BugStatus.CLOSED, bug.getStatus());
    }

    @Test
    void reopeningCountsTheReopenAndReturnsTheBugToTheDeveloper() {
        Bug bug = bugIn(BugStatus.QA_VERIFICATION);

        bug.reopen("still fails on Windows");

        assertEquals(BugStatus.REOPENED, bug.getStatus());
        assertEquals(1, bug.getReopenCount());
        assertSame(developer, bug.getAssignee(), "it goes back to the same developer");
    }

    @Test
    void rejectingMovesANewBugToRejected() {
        Bug bug = bug(7, project, tester, BugStatus.NEW);

        bug.reject("not a bug");

        assertEquals(BugStatus.REJECTED, bug.getStatus());
        assertNull(bug.getAssignee());
    }

    // ----- input rules -----

    @Test
    void reopeningAndRejectingNeedAReason() {
        for (String reason : new String[] {null, "", "   "}) {
            assertEquals("Give a reason for reopening the bug.", assertThrows(ValidationException.class,
                    () -> bugIn(BugStatus.QA_VERIFICATION).reopen(reason)).getMessage());
            assertEquals("Give a reason for rejecting the bug.", assertThrows(ValidationException.class,
                    () -> bug(7, project, tester, BugStatus.NEW).reject(reason)).getMessage());
        }
    }

    @Test
    void aRefusedReasonLeavesTheBugUntouched() {
        Bug bug = bugIn(BugStatus.QA_VERIFICATION);

        assertThrows(ValidationException.class, () -> bug.reopen(" "));

        assertEquals(BugStatus.QA_VERIFICATION, bug.getStatus());
        assertEquals(0, bug.getReopenCount());
    }

    @Test
    void theStateIsCheckedBeforeTheReason() {
        // reopening a NEW bug is illegal whatever the reason, so the user is told that, not "give a reason"
        assertThrows(IllegalTransitionException.class, () -> bug(7, project, tester, BugStatus.NEW).reopen(null));
    }

    @Test
    void assigningNeedsADeveloperAndAResolveNeedsAFix() {
        assertThrows(ValidationException.class, () -> bug(7, project, tester, BugStatus.NEW).assign(null));
        assertThrows(ValidationException.class, () -> bugIn(BugStatus.IN_PROGRESS).resolve(null));
        assertEquals(BugStatus.IN_PROGRESS, bugIn(BugStatus.IN_PROGRESS).getStatus());
    }

    // ----- messages the UI shows as they are -----

    @Test
    void refusalMessagesSayWhatTheBugNeedsInstead() {
        assertEquals("Bug #7 cannot be assigned while it is QA Verification.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.QA_VERIFICATION).assign(developer)).getMessage());
        assertEquals("Work can only start on an assigned or reopened bug.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.NEW).startWork()).getMessage());
        assertEquals("Only bugs that are In Progress can be resolved.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.ASSIGNED).resolve(fix())).getMessage());
        assertEquals("Only resolved bugs can be sent to QA verification.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.IN_PROGRESS).submitToQa()).getMessage());
        assertEquals("Only bugs waiting in QA Verification can be closed.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.IN_PROGRESS).verify()).getMessage());
        assertEquals("Only bugs waiting in QA Verification can be reopened.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.ASSIGNED).reopen("x")).getMessage());
        assertEquals("Only new bugs can be rejected.", assertThrows(
                IllegalTransitionException.class, () -> bugIn(BugStatus.ASSIGNED).reject("x")).getMessage());
    }

    // ----- whole lifecycles -----

    @Test
    void aBugCanTravelTheWholeHappyPath() {
        Bug bug = bug(7, project, tester, BugStatus.NEW);

        bug.assign(developer);
        bug.startWork();
        bug.resolve(fix());
        bug.submitToQa();
        bug.verify();

        assertEquals(BugStatus.CLOSED, bug.getStatus());
        assertEquals(0, bug.getReopenCount());
    }

    @Test
    void aBugCanBeReopenedAndFixedAgain() {
        Bug bug = bug(7, project, tester, BugStatus.NEW);
        bug.assign(developer);

        for (int attempt = 1; attempt <= 3; attempt++) {
            bug.startWork();
            bug.resolve(fix());
            bug.submitToQa();
            if (attempt < 3) {
                bug.reopen("attempt " + attempt + " failed");
                assertEquals(BugStatus.REOPENED, bug.getStatus());
            }
        }
        bug.verify();

        assertEquals(BugStatus.CLOSED, bug.getStatus());
        assertEquals(2, bug.getReopenCount());
    }

    // ----- registry and bug delegation -----

    @Test
    void theRegistryHasOneStateForEveryStatusAndSharesIt() {
        for (BugStatus status : BugStatus.values()) {
            assertEquals(status, BugStates.of(status).status());
            assertSame(BugStates.of(status), BugStates.of(status));
        }
    }

    @Test
    void theBugsStateFollowsItsStatus() {
        Bug bug = bug(7, project, tester, BugStatus.NEW);
        assertEquals(BugStatus.NEW, bug.getState().status());

        bug.setStatus(BugStatus.CLOSED);

        assertEquals(BugStatus.CLOSED, bug.getState().status());
        assertSame(BugStates.of(BugStatus.CLOSED), bug.getState());
    }

    @Test
    void theAllowedMovesCannotBeChanged() {
        Set<LifecycleAction> allowed = BugStates.of(BugStatus.NEW).allowedActions();

        assertThrows(UnsupportedOperationException.class, () -> allowed.add(LifecycleAction.VERIFY));
    }

    @Test
    void everyActionHasAPastTenseForMessages() {
        for (LifecycleAction action : LifecycleAction.values()) {
            assertTrue(action.pastTense().length() > 3, action.name());
        }
    }
}
