package com.bugtrack.dao.hibernate;

import com.bugtrack.testsupport.DatabaseTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Comments, attachments, resolutions and history: the things that belong to a bug. */
class HibernateBugChildrenRepositoryTest extends DatabaseTestBase {

    private HibernateBugRepository bugs;
    private HibernateUserRepository users;
    private HibernateCommentRepository comments;
    private HibernateAttachmentRepository attachments;
    private HibernateResolutionRepository resolutions;
    private HibernateActivityLogRepository history;

    @BeforeEach
    void createRepositories() {
        bugs = new HibernateBugRepository(sessionFactory);
        users = new HibernateUserRepository(sessionFactory);
        comments = new HibernateCommentRepository(sessionFactory);
        attachments = new HibernateAttachmentRepository(sessionFactory);
        resolutions = new HibernateResolutionRepository(sessionFactory);
        history = new HibernateActivityLogRepository(sessionFactory);
    }

    private Bug bug(long id) {
        return bugs.findById(id).orElseThrow();
    }

    private User user(long id) {
        return users.findById(id).orElseThrow();
    }

    // ----- comments -----

    @Test
    void listsCommentsOldestFirstWithAuthorAndParent() {
        List<Comment> list = comments.findByBug(2);

        assertEquals(2, list.size());
        assertEquals("Hina Tariq", list.get(0).getAuthor().getName());
        assertNull(list.get(0).getParent());
        assertEquals("Ali Raza", list.get(1).getAuthor().getName());
        assertEquals(list.get(0).getId(), list.get(1).getParent().getId());
        assertTrue(comments.findByBug(1).isEmpty());
    }

    @Test
    void savesACommentAndAReplyOnABugLoadedFromARepository() {
        Bug bug = bug(1);
        Comment comment = new Comment(user(2), "Can you attach a log, @Hina?");
        comment.setBug(bug);
        Comment saved = comments.save(comment);
        assertNotNull(saved.getId());

        Comment reply = new Comment(user(4), "Attached.");
        reply.setBug(bug);
        reply.setParent(saved);
        comments.save(reply);

        List<Comment> list = comments.findByBug(1);
        assertEquals(2, list.size());
        assertEquals("Can you attach a log, @Hina?", list.get(0).getBody());
        assertEquals(saved.getId(), list.get(1).getParent().getId());
        assertEquals("Attached.", comments.findById(list.get(1).getId()).orElseThrow().getBody());
        assertTrue(comments.findById(9999).isEmpty());
    }

    // ----- attachments -----

    @Test
    void savesListsAndDeletesAttachments() {
        Attachment first = new Attachment(user(4), "attachments/1/screenshot.png", "image/png");
        first.setBug(bug(1));
        Attachment saved = attachments.save(first);
        Attachment second = new Attachment(user(5), "attachments/1/log.txt", "text/plain");
        second.setBug(bug(1));
        attachments.save(second);

        List<Attachment> list = attachments.findByBug(1);
        assertEquals(2, list.size());
        assertEquals("Hina Tariq", list.get(0).getUploadedBy().getName());
        assertEquals("attachments/1/screenshot.png", attachments.findById(saved.getId()).orElseThrow().getFilePath());

        attachments.delete(saved);

        assertEquals(1, attachments.findByBug(1).size());
        assertTrue(attachments.findById(saved.getId()).isEmpty());
    }

    // ----- resolutions -----

    @Test
    void listsResolutionsAndFindsTheLatest() {
        List<Resolution> list = resolutions.findByBug(6);
        assertEquals(1, list.size());
        assertEquals("Ali Raza", list.get(0).getResolvedBy().getName());
        assertEquals("c3d4e5f", list.get(0).getCommitRef());
        assertTrue(resolutions.findByBug(1).isEmpty());
        assertTrue(resolutions.findLatestByBug(1).isEmpty());
    }

    @Test
    void aReopenedBugGetsASecondResolutionAndTheNewestIsTheLatest() {
        Resolution second = new Resolution(user(2), "Still off by one", "Fix the page count again", "f6a7b8c");
        second.setBug(bug(6));

        resolutions.save(second);

        assertEquals(2, resolutions.findByBug(6).size());
        assertEquals("f6a7b8c", resolutions.findLatestByBug(6).orElseThrow().getCommitRef());
        assertEquals("c3d4e5f", resolutions.findByBug(6).get(0).getCommitRef(), "oldest first");
    }

    // ----- history -----

    @Test
    void listsHistoryOldestFirstWithTheActor() {
        List<ActivityLog> list = history.findByBug(6);

        assertEquals(2, list.size());
        assertEquals("ASSIGNED", list.get(0).getAction());
        assertEquals("Ayesha Khan", list.get(0).getActor().getName());
        assertEquals("REOPENED", list.get(1).getAction());
        assertEquals("Hina Tariq", list.get(1).getActor().getName());
    }

    @Test
    void appendsAHistoryEntry() {
        ActivityLog saved = history.save(new ActivityLog(bug(1), user(1), "PRIORITY_CHANGED", "MEDIUM", "HIGH"));

        assertNotNull(saved.getId());
        List<ActivityLog> list = history.findByBug(1);
        assertEquals(1, list.size());
        assertEquals("MEDIUM", list.get(0).getOldValue());
        assertEquals("HIGH", list.get(0).getNewValue());
        assertNotNull(list.get(0).getTimestamp());
    }

    @Test
    void historyCannotBeEditedAfterItIsSaved() {
        ActivityLog saved = history.save(new ActivityLog(bug(1), user(1), "TITLE_CHANGED", "a", "b"));

        assertThrows(IllegalArgumentException.class, () -> history.save(saved));
    }
}
