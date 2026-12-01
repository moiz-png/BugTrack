package com.bugtrack.event;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BugEventPublisherTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);
    private final Bug bug = bug(7, project(10, "Desktop", admin), tester, BugStatus.NEW);
    private final BugEventPublisher publisher = new BugEventPublisher();

    private BugEvent event() {
        return BugEvent.of(BugEventType.REPORTED, bug, tester);
    }

    @Test
    void tellsEveryListenerInTheOrderTheySubscribed() {
        List<String> calls = new ArrayList<>();
        publisher.subscribe(e -> calls.add("first"));
        publisher.subscribe(e -> calls.add("second"));
        publisher.subscribe(e -> calls.add("third"));

        publisher.publish(event());

        assertEquals(List.of("first", "second", "third"), calls);
    }

    @Test
    void everyListenerReceivesTheSameEvent() {
        List<BugEvent> received = new ArrayList<>();
        publisher.subscribe(received::add);
        publisher.subscribe(received::add);
        BugEvent event = event();

        publisher.publish(event);

        assertEquals(2, received.size());
        assertSame(event, received.get(0));
        assertSame(event, received.get(1));
    }

    @Test
    void aFailingListenerDoesNotStopTheOthersOrTheCaller() {
        List<String> calls = new ArrayList<>();
        publisher.subscribe(e -> calls.add("before"));
        publisher.subscribe(e -> {
            throw new IllegalStateException("listener broke");
        });
        publisher.subscribe(e -> calls.add("after"));

        publisher.publish(event());     // must not throw

        assertEquals(List.of("before", "after"), calls);
    }

    @Test
    void anUnsubscribedListenerIsNotTold() {
        List<String> calls = new ArrayList<>();
        BugEventListener listener = e -> calls.add("told");
        publisher.subscribe(listener);
        publisher.unsubscribe(listener);

        publisher.publish(event());

        assertTrue(calls.isEmpty());
    }

    @Test
    void publishingWithNobodyListeningIsHarmless() {
        publisher.publish(event());
    }

    @Test
    void aNullListenerIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> publisher.subscribe(null));
    }

    // ----- BugEvent -----

    @Test
    void anEventNeedsATypeABugAndAnActor() {
        assertThrows(IllegalArgumentException.class, () -> BugEvent.of(null, bug, tester));
        assertThrows(IllegalArgumentException.class, () -> BugEvent.of(BugEventType.REPORTED, null, tester));
        assertThrows(IllegalArgumentException.class, () -> BugEvent.of(BugEventType.REPORTED, bug, null));
    }

    @Test
    void theWithMethodsReturnChangedCopiesAndLeaveTheOriginalAlone() {
        BugEvent plain = event();

        BugEvent full = plain.withPreviousStatus(BugStatus.NEW).withDetail("why").withTarget(admin)
                .withRecorded(true, true);

        assertNull(plain.previousStatus());
        assertNull(plain.detail());
        assertNull(plain.target());
        assertFalse(plain.historyRecorded());
        assertFalse(plain.notificationRecorded());
        assertEquals(BugStatus.NEW, full.previousStatus());
        assertEquals("why", full.detail());
        assertSame(admin, full.target());
        assertTrue(full.historyRecorded());
        assertTrue(full.notificationRecorded());
        assertEquals(BugEventType.REPORTED, full.type());
        assertSame(bug, full.bug());
        assertSame(tester, full.actor());
    }

    @Test
    void historyActionsHaveSentencesAndUnknownOnesFallBackToTheirName() {
        assertEquals("Changed status", ActivityAction.labelOf("STATUS_CHANGED"));
        assertEquals("Reported the bug", ActivityAction.labelOf("REPORTED"));
        assertEquals("OLD_ACTION_FROM_A_PAST_VERSION", ActivityAction.labelOf("OLD_ACTION_FROM_A_PAST_VERSION"));
        for (ActivityAction action : ActivityAction.values()) {
            assertEquals(action.label(), ActivityAction.labelOf(action.name()));
        }
    }

    @Test
    void theDashboardListenerCountsEventsAndCallsBack() {
        DashboardRefreshListener dashboard = new DashboardRefreshListener();
        List<String> calls = new ArrayList<>();
        dashboard.onChange(() -> calls.add("refresh"));
        publisher.subscribe(dashboard);

        assertEquals(0, dashboard.version());
        publisher.publish(event());
        publisher.publish(event());

        assertEquals(2, dashboard.version());
        assertEquals(List.of("refresh", "refresh"), calls);
    }
}
