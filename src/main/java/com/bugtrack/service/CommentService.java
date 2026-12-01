package com.bugtrack.service;

import com.bugtrack.domain.Comment;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.ValidationException;
import java.util.List;

/**
 * Comments on bugs (FR-25). Any logged-in user can read and write them on any bug.
 */
public interface CommentService {

    /**
     * Lists the comments of a bug, oldest first. Replies are in the same list; {@link Comment#getParent()} says
     * which comment they answer.
     *
     * @param actorId the logged-in user
     * @param bugId   the bug
     * @return the comments
     * @throws AuthenticationException if the actor is not logged in
     * @throws NotFoundException       if the bug does not exist
     */
    List<Comment> list(long actorId, long bugId);

    /**
     * Posts a comment or a reply. The bug's reporter and developer are notified, and so is every active user the
     * text mentions with {@code @name} (FR-26). Nobody is notified about their own comment.
     *
     * @param actorId  the author
     * @param bugId    the bug
     * @param parentId the comment being answered, or {@code null} for a new comment
     * @param body     the text; required, at most 2000 characters
     * @return the saved comment
     * @throws NotFoundException   if the bug or the parent comment does not exist
     * @throws ValidationException if the text is blank or too long, or the parent is on another bug
     */
    Comment add(long actorId, long bugId, Long parentId, String body);
}
