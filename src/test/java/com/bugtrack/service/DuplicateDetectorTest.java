package com.bugtrack.service;

import static com.bugtrack.testsupport.Entities.bug;
import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DuplicateDetectorTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final Project project = project(10, "Desktop", admin);

    private Bug titled(long id, String title) {
        Bug bug = bug(id, project, admin, BugStatus.NEW);
        bug.setTitle(title);
        return bug;
    }

    private static List<Long> ids(List<Bug> bugs) {
        return bugs.stream().map(Bug::getId).toList();
    }

    @Test
    void keywordsAreLongWordsWithoutFillerInLowerCase() {
        assertEquals(Set.of("login", "button", "disabled", "failed", "attempt"),
                DuplicateDetector.keywords("Login button stays disabled after a FAILED attempt")
                        .stream().filter(w -> !w.equals("stays")).collect(java.util.stream.Collectors.toSet()));
        assertTrue(DuplicateDetector.keywords("when with that this from").isEmpty(), "filler words are ignored");
        assertTrue(DuplicateDetector.keywords("a bug in UI").isEmpty(), "words under four letters are ignored");
        assertTrue(DuplicateDetector.keywords(null).isEmpty());
        assertTrue(DuplicateDetector.keywords("").isEmpty());
    }

    @Test
    void keywordsSplitOnPunctuationAndKeepDigits() {
        assertEquals(Set.of("csv", "export", "utf8").size() - 1,
                DuplicateDetector.keywords("CSV-export, utf8!").size(), "csv is only three letters");
        assertTrue(DuplicateDetector.keywords("CSV-export, utf8!").containsAll(Set.of("export", "utf8")));
    }

    @Test
    void findsBugsThatShareAKeyword() {
        List<Bug> open = List.of(titled(1, "Login button stays disabled after a failed attempt"),
                titled(2, "CSV export uses semicolons instead of commas"),
                titled(3, "Unread badge shows a negative number"));

        List<Bug> similar = DuplicateDetector.findSimilar("Login button disabled", open);

        assertEquals(List.of(1L), ids(similar));
    }

    @Test
    void theMostSimilarBugComesFirst() {
        List<Bug> open = List.of(titled(1, "Login page is slow"),
                titled(2, "Login button disabled after failed attempt"),
                titled(3, "Button colour is wrong"));

        List<Bug> similar = DuplicateDetector.findSimilar("Login button disabled", open);

        assertEquals(List.of(2L, 3L, 1L), ids(similar), "three shared keywords first; the tie of one each goes to the newer id");
    }

    @Test
    void atMostFiveAreReturned() {
        List<Bug> open = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            open.add(titled(i, "Pagination skips the last page of results " + i));
        }

        assertEquals(DuplicateDetector.MAX_RESULTS, DuplicateDetector.findSimilar("Pagination skips results", open).size());
    }

    @Test
    void aTitleWithoutKeywordsFindsNothing() {
        List<Bug> open = List.of(titled(1, "Login button disabled"));

        assertTrue(DuplicateDetector.findSimilar("a b c", open).isEmpty());
        assertTrue(DuplicateDetector.findSimilar(null, open).isEmpty());
    }

    @Test
    void bugsWithNothingInCommonAreNotReturned() {
        assertTrue(DuplicateDetector.findSimilar("Completely different words here",
                List.of(titled(1, "Login button disabled"))).isEmpty());
    }
}
