package com.bugtrack.dao.hibernate;

import com.bugtrack.testsupport.DatabaseTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.dao.BugSearchCriteria.SortField;
import com.bugtrack.dao.Page;
import com.bugtrack.dao.PageRequest;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Severity;
import com.bugtrack.domain.User;
import com.bugtrack.exception.DataAccessException;
import com.bugtrack.infra.HibernateUtil;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibernateBugRepositoryTest extends DatabaseTestBase {

    private HibernateBugRepository bugs;

    @BeforeEach
    void createRepository() {
        bugs = new HibernateBugRepository(sessionFactory);
    }

    private static Set<Long> ids(List<Bug> list) {
        return list.stream().map(Bug::getId).collect(Collectors.toSet());
    }

    private Set<Long> idsOf(BugSearchCriteria criteria) {
        return ids(bugs.find(criteria));
    }

    // ----- findById -----

    @Test
    void findByIdLoadsEverythingTheScreensNeedAfterTheSessionIsClosed() {
        Bug bug = bugs.findById(2).orElseThrow();

        assertEquals("Bug table does not refresh after assigning a bug", bug.getTitle());
        assertEquals("BugTrack Desktop", bug.getProject().getName());
        assertEquals("Bug Board", bug.getModule().getName());
        assertEquals("Hina Tariq", bug.getReporter().getName());
        assertEquals("Ali Raza", bug.getAssignee().getName());
        assertEquals(BugStatus.ASSIGNED, bug.getStatus());
    }

    @Test
    void unassignedBugHasNoAssignee() {
        assertNull(bugs.findById(1).orElseThrow().getAssignee());
    }

    @Test
    void findByIdOfAMissingBugIsEmpty() {
        assertTrue(bugs.findById(9999).isEmpty());
    }

    // ----- paging and ordering -----

    @Test
    void searchPagesThroughAllBugsNewestFirst() {
        Page<Bug> first = bugs.search(BugSearchCriteria.all(), PageRequest.of(0, 5));

        assertEquals(12, first.totalItems());
        assertEquals(3, first.totalPages());
        assertTrue(first.hasNext());
        assertEquals(5, first.items().size());
        assertEquals(11L, first.items().get(0).getId(), "the newest bug comes first");
        assertEquals(1L, first.items().get(1).getId());

        Page<Bug> last = bugs.search(BugSearchCriteria.all(), PageRequest.of(2, 5));
        assertEquals(2, last.items().size());
        assertFalse(last.hasNext());
        assertEquals(12L, last.items().get(1).getId(), "the oldest bug comes last");
    }

    @Test
    void pagesDoNotOverlap() {
        Set<Long> seen = new java.util.HashSet<>();
        for (int page = 0; page < 3; page++) {
            for (Bug bug : bugs.search(BugSearchCriteria.all(), PageRequest.of(page, 5)).items()) {
                assertTrue(seen.add(bug.getId()), "bug " + bug.getId() + " appeared on two pages");
            }
        }
        assertEquals(12, seen.size());
    }

    @Test
    void aPageBeyondTheEndIsEmptyButKeepsTheTotal() {
        Page<Bug> page = bugs.search(BugSearchCriteria.all(), PageRequest.of(9, 5));

        assertTrue(page.items().isEmpty());
        assertEquals(12, page.totalItems());
    }

    @Test
    void priorityIsOrderedByUrgencyNotAlphabetically() {
        List<Bug> urgentFirst = bugs.find(BugSearchCriteria.builder().sortBy(SortField.PRIORITY, false).build());
        assertEquals(Priority.CRITICAL, urgentFirst.get(0).getPriority());
        assertEquals(Priority.LOW, urgentFirst.get(urgentFirst.size() - 1).getPriority());
        // alphabetical order would put HIGH before LOW and MEDIUM before nothing; urgency order puts MEDIUM in the middle
        int firstMedium = indexOf(urgentFirst, Priority.MEDIUM);
        int firstHigh = indexOf(urgentFirst, Priority.HIGH);
        int firstLow = indexOf(urgentFirst, Priority.LOW);
        assertTrue(firstHigh < firstMedium && firstMedium < firstLow);

        List<Bug> lowFirst = bugs.find(BugSearchCriteria.builder().sortBy(SortField.PRIORITY, true).build());
        assertEquals(Priority.LOW, lowFirst.get(0).getPriority());
    }

    private static int indexOf(List<Bug> list, Priority priority) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getPriority() == priority) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void severityIsOrderedFromCosmeticToBlocker() {
        List<Bug> worstFirst = bugs.find(BugSearchCriteria.builder().sortBy(SortField.SEVERITY, false).build());
        assertEquals(Severity.BLOCKER, worstFirst.get(0).getSeverity());
        assertEquals(Severity.CRITICAL, worstFirst.get(1).getSeverity());
        assertEquals(Severity.COSMETIC, worstFirst.get(worstFirst.size() - 1).getSeverity());
    }

    @Test
    void statusIsOrderedAlongTheLifecycle() {
        List<Bug> lifecycle = bugs.find(BugSearchCriteria.builder().sortBy(SortField.STATUS, true).build());
        assertEquals(BugStatus.NEW, lifecycle.get(0).getStatus());
        assertEquals(BugStatus.REJECTED, lifecycle.get(lifecycle.size() - 1).getStatus());
    }

    @Test
    void titlesCanBeOrderedAlphabetically() {
        List<Bug> byTitle = bugs.find(BugSearchCriteria.builder().sortBy(SortField.TITLE, true).build());
        assertEquals(12L, byTitle.get(0).getId(), "\"Average resolution time...\" sorts first");
    }

    // ----- filters -----

    @Test
    void filtersByEachField() {
        assertEquals(Set.of(1L, 11L), idsOf(BugSearchCriteria.builder().status(BugStatus.NEW).build()));
        assertEquals(Set.of(7L, 8L, 9L, 10L, 11L), idsOf(BugSearchCriteria.builder().projectId(2L).build()));
        assertEquals(Set.of(7L, 10L), idsOf(BugSearchCriteria.builder().moduleId(6L).build()));
        assertEquals(Set.of(1L, 6L, 10L), idsOf(BugSearchCriteria.builder().priority(Priority.HIGH).build()));
        assertEquals(Set.of(8L), idsOf(BugSearchCriteria.builder().severity(Severity.BLOCKER).build()));
        assertEquals(Set.of(2L, 4L, 6L, 7L, 12L), idsOf(BugSearchCriteria.builder().assigneeId(2L).build()));
        assertEquals(Set.of(3L, 5L, 8L, 9L, 11L), idsOf(BugSearchCriteria.builder().reporterId(5L).build()));
    }

    @Test
    void filtersCombineWithAnd() {
        BugSearchCriteria criteria = BugSearchCriteria.builder()
                .projectId(1L).assigneeId(2L).priority(Priority.HIGH).build();

        assertEquals(Set.of(6L), idsOf(criteria));
    }

    @Test
    void openOnlyLeavesOutClosedAndRejectedBugs() {
        assertEquals(9, bugs.count(BugSearchCriteria.builder().openOnly(true).build()));
        assertEquals(Set.of(1L, 2L, 3L, 4L, 6L), ids(bugs.findOpenByProject(1)));
    }

    @Test
    void filtersByDateRange() {
        LocalDate today = LocalDate.now();
        assertEquals(Set.of(1L, 2L, 7L, 8L, 11L),
                idsOf(BugSearchCriteria.builder().createdFrom(today.minusDays(5)).build()));
        assertEquals(Set.of(5L, 9L, 12L),
                idsOf(BugSearchCriteria.builder().createdTo(today.minusDays(12)).build()));
        assertEquals(Set.of(), idsOf(BugSearchCriteria.builder()
                .createdFrom(today.plusDays(1)).createdTo(today.plusDays(2)).build()));
    }

    @Test
    void countMatchesTheNumberOfFoundBugs() {
        BugSearchCriteria criteria = BugSearchCriteria.builder().projectId(2L).build();

        assertEquals(5, bugs.count(criteria));
        assertEquals(12, bugs.count(BugSearchCriteria.all()));
    }

    // ----- text search -----

    @Test
    void textSearchFindsWordsInTheTitleIgnoringCase() {
        assertEquals(Set.of(3L), idsOf(BugSearchCriteria.builder().text("csv").build()));
        assertEquals(Set.of(3L), idsOf(BugSearchCriteria.builder().text("CSV EXPORT").build()));
        assertEquals(Set.of(7L, 10L), idsOf(BugSearchCriteria.builder().text("fee").build()));
    }

    @Test
    void textSearchFindsWordsInTheDescription() {
        assertTrue(idsOf(BugSearchCriteria.builder().text("testing the Reports module").build()).containsAll(
                Set.of(3L, 12L)));
    }

    @Test
    void aBugNumberFindsThatBug() {
        assertEquals(Set.of(7L), idsOf(BugSearchCriteria.builder().text("#7").build()));
        assertEquals(Set.of(7L), idsOf(BugSearchCriteria.builder().text("7").build()));
    }

    @Test
    void likeWildcardsInTheSearchTextAreTakenLiterally() {
        assertEquals(Set.of(), idsOf(BugSearchCriteria.builder().text("%").build()));
        assertEquals(Set.of(), idsOf(BugSearchCriteria.builder().text("_").build()));
        assertEquals(Set.of(), idsOf(BugSearchCriteria.builder().text("100%").build()));
    }

    @Test
    void sqlInTheSearchTextIsJustText() {
        assertEquals(Set.of(), idsOf(BugSearchCriteria.builder().text("x' or '1'='1").build()));
        assertEquals(Set.of(), idsOf(BugSearchCriteria.builder().text("'; drop table bugs; --").build()));
        assertEquals(12, bugs.count(BugSearchCriteria.all()), "the bugs table is still intact");
    }

    @Test
    void blankSearchTextMeansNoTextFilter() {
        assertEquals(12, bugs.count(BugSearchCriteria.builder().text("   ").build()));
    }

    // ----- save and delete -----

    @Test
    void saveInsertsANewBugWithDefaultsAndTimestamps() {
        Project project = new HibernateProjectRepository(sessionFactory).findById(1).orElseThrow();
        User reporter = new HibernateUserRepository(sessionFactory).findById(4).orElseThrow();
        Bug bug = new Bug(project, reporter, "Brand new bug", "Something is wrong", "Do the thing", Severity.MINOR);

        Bug saved = bugs.save(bug);

        assertNotNull(saved.getId());
        Bug reloaded = bugs.findById(saved.getId()).orElseThrow();
        assertEquals(BugStatus.NEW, reloaded.getStatus());
        assertEquals(Priority.MEDIUM, reloaded.getPriority());
        assertEquals(0, reloaded.getReopenCount());
        assertNotNull(reloaded.getCreatedAt());
        assertEquals(13, bugs.count(BugSearchCriteria.all()));
    }

    @Test
    void saveUpdatesAnExistingBug() {
        User developer = new HibernateUserRepository(sessionFactory).findById(3).orElseThrow();
        Bug bug = bugs.findById(1).orElseThrow();
        bug.setAssignee(developer);
        bug.setStatus(BugStatus.ASSIGNED);
        bug.setPriority(Priority.CRITICAL);
        bug.setDueDate(LocalDate.of(2026, 12, 31));

        bugs.save(bug);

        Bug reloaded = bugs.findById(1).orElseThrow();
        assertEquals("Bilal Ahmed", reloaded.getAssignee().getName());
        assertEquals(BugStatus.ASSIGNED, reloaded.getStatus());
        assertEquals(Priority.CRITICAL, reloaded.getPriority());
        assertEquals(LocalDate.of(2026, 12, 31), reloaded.getDueDate());
        assertEquals(12, bugs.count(BugSearchCriteria.all()), "an update must not add a bug");
    }

    @Test
    void aSavedBugCanBeUsedAfterwardsBecauseItsAssociationsAreLoaded() {
        Bug bug = bugs.findById(2).orElseThrow();
        bug.setPriority(Priority.CRITICAL);

        Bug saved = bugs.save(bug);

        // none of these may throw LazyInitializationException: the session is already closed
        assertEquals("BugTrack Desktop", saved.getProject().getName());
        assertEquals("Bug Board", saved.getModule().getName());
        assertEquals("Hina Tariq", saved.getReporter().getName());
        assertEquals("Ali Raza", saved.getAssignee().getName());
        assertTrue(saved.getAssignee().isActive());
    }

    @Test
    void deleteRemovesTheBugWithItsCommentsHistoryAndNotifications() {
        bugs.delete(bugs.findById(2).orElseThrow());

        assertTrue(bugs.findById(2).isEmpty());
        assertEquals(11, bugs.count(BugSearchCriteria.all()));
        assertTrue(new HibernateCommentRepository(sessionFactory).findByBug(2).isEmpty());
        assertTrue(new HibernateActivityLogRepository(sessionFactory).findByBug(2).isEmpty());
        try (Session session = sessionFactory.openSession()) {
            long notifications = session
                    .createQuery("select count(n) from Notification n where n.bug.id = 2", Long.class)
                    .getSingleResult();
            assertEquals(0, notifications);
        }
    }

    @Test
    void deletingABugThatIsAlreadyGoneDoesNothing() {
        Bug bug = bugs.findById(11).orElseThrow();
        bugs.delete(bug);

        bugs.delete(bug);

        assertEquals(11, bugs.count(BugSearchCriteria.all()));
    }

    // ----- failures -----

    @Test
    void aFailedWriteIsReportedAsDataAccessExceptionAndSavesNothing() {
        Project project = new HibernateProjectRepository(sessionFactory).findById(1).orElseThrow();
        User reporter = new HibernateUserRepository(sessionFactory).findById(4).orElseThrow();
        Bug tooLong = new Bug(project, reporter, "x".repeat(500), "d", "s", Severity.MINOR);

        assertThrows(DataAccessException.class, () -> bugs.save(tooLong));

        assertEquals(12, bugs.count(BugSearchCriteria.all()));
    }

    @Test
    void usingAClosedSessionFactoryIsReportedAsDataAccessException() {
        HibernateUtil.shutdown();

        assertThrows(DataAccessException.class, () -> bugs.findById(1));
    }
}
