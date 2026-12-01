package com.bugtrack.service.impl;

import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.User;
import com.bugtrack.event.BugEvent;
import com.bugtrack.event.BugEventPublisher;
import com.bugtrack.event.BugEventType;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.CommentService;
import com.bugtrack.service.Mentions;
import java.util.List;

/**
 * {@link CommentService}. After a comment is saved it publishes a {@code COMMENTED} event and one
 * {@code MENTIONED} event for each user the text mentions, and the notification listener does the rest.
 */
public class CommentServiceImpl implements CommentService {

    private static final int MAX_LENGTH = 2000;

    private final AuthService auth;
    private final BugRepository bugs;
    private final CommentRepository comments;
    private final UserRepository users;
    private final BugEventPublisher events;

    /**
     * Creates the service.
     *
     * @param auth     checks who is acting
     * @param bugs     where bugs are looked up
     * @param comments where comments are read and saved
     * @param users    where mentioned users are looked up
     * @param events   told about every comment
     */
    public CommentServiceImpl(AuthService auth, BugRepository bugs, CommentRepository comments, UserRepository users,
                              BugEventPublisher events) {
        if (auth == null || bugs == null || comments == null || users == null || events == null) {
            throw new IllegalArgumentException("all collaborators are required");
        }
        this.auth = auth;
        this.bugs = bugs;
        this.comments = comments;
        this.users = users;
        this.events = events;
    }

    @Override
    public List<Comment> list(long actorId, long bugId) {
        auth.authenticate(actorId);
        Lookups.bug(bugs, bugId);
        return comments.findByBug(bugId);
    }

    @Override
    public Comment add(long actorId, long bugId, Long parentId, String body) {
        User author = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        if (body == null || body.isBlank()) {
            throw new ValidationException("A comment cannot be empty.");
        }
        String text = body.trim();
        if (text.length() > MAX_LENGTH) {
            throw new ValidationException("A comment must be at most " + MAX_LENGTH + " characters.");
        }
        Comment parent = null;
        if (parentId != null) {
            parent = comments.findById(parentId)
                    .orElseThrow(() -> new NotFoundException("The comment you replied to no longer exists."));
            if (!parent.getBug().getId().equals(bugId)) {
                throw new ValidationException("The comment you replied to is on a different bug.");
            }
        }
        Comment comment = new Comment(author, text);
        comment.setBug(bug);
        comment.setParent(parent);
        Comment saved = comments.save(comment);

        events.publish(BugEvent.of(BugEventType.COMMENTED, bug, author));
        for (User mentioned : Mentions.find(text, users.findAll())) {
            if (!mentioned.getId().equals(author.getId())) {
                events.publish(BugEvent.of(BugEventType.MENTIONED, bug, author).withTarget(mentioned));
            }
        }
        return saved;
    }
}
