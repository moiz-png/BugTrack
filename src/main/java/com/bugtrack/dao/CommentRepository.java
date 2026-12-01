package com.bugtrack.dao;

import com.bugtrack.domain.Comment;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes {@link Comment comments}.
 */
public interface CommentRepository {

    /**
     * Finds a comment with its author loaded.
     *
     * @param id the comment's id
     * @return the comment, or empty if there is none
     */
    Optional<Comment> findById(long id);

    /**
     * Lists the comments of a bug, oldest first, with author and parent loaded. Replies are in the same list;
     * {@link Comment#getParent()} tells which comment they answer.
     *
     * @param bugId the bug's id
     * @return the comments
     */
    List<Comment> findByBug(long bugId);

    /**
     * Saves a comment. Set the bug (and the parent, for a reply) first with {@link Comment#setBug} and
     * {@link Comment#setParent}.
     *
     * @param comment the comment to save
     * @return the saved comment, with its id filled in
     */
    Comment save(Comment comment);
}
