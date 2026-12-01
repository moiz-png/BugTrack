package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.CommentRepository;
import com.bugtrack.domain.Comment;
import java.util.List;
import java.util.Optional;
import org.hibernate.SessionFactory;

/**
 * {@link CommentRepository} on Hibernate.
 */
public class HibernateCommentRepository extends HibernateRepositorySupport implements CommentRepository {

    private static final String SELECT_COMMENT = "select c from Comment c"
            + " join fetch c.author"
            + " left join fetch c.parent";

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateCommentRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public Optional<Comment> findById(long id) {
        return read(session -> session
                .createQuery(SELECT_COMMENT + " where c.id = :id", Comment.class)
                .setParameter("id", id)
                .uniqueResultOptional());
    }

    @Override
    public List<Comment> findByBug(long bugId) {
        return read(session -> session
                .createQuery(SELECT_COMMENT + " where c.bug.id = :bugId order by c.createdAt, c.id", Comment.class)
                .setParameter("bugId", bugId)
                .list());
    }

    @Override
    public Comment save(Comment comment) {
        return write(session -> persistOrMerge(session, comment, comment.getId()));
    }
}
