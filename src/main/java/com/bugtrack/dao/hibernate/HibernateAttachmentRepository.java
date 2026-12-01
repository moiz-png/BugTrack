package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.domain.Attachment;
import java.util.List;
import java.util.Optional;
import org.hibernate.SessionFactory;

/**
 * {@link AttachmentRepository} on Hibernate.
 */
public class HibernateAttachmentRepository extends HibernateRepositorySupport implements AttachmentRepository {

    private static final String SELECT_ATTACHMENT = "select a from Attachment a join fetch a.uploadedBy";

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateAttachmentRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public Optional<Attachment> findById(long id) {
        return read(session -> session
                .createQuery(SELECT_ATTACHMENT + " where a.id = :id", Attachment.class)
                .setParameter("id", id)
                .uniqueResultOptional());
    }

    @Override
    public List<Attachment> findByBug(long bugId) {
        return read(session -> session
                .createQuery(SELECT_ATTACHMENT + " where a.bug.id = :bugId order by a.uploadedAt, a.id",
                        Attachment.class)
                .setParameter("bugId", bugId)
                .list());
    }

    @Override
    public Attachment save(Attachment attachment) {
        return write(session -> persistOrMerge(session, attachment, attachment.getId()));
    }

    @Override
    public void delete(Attachment attachment) {
        write(session -> {
            Attachment managed = session.find(Attachment.class, attachment.getId());
            if (managed != null) {
                session.remove(managed);
            }
            return null;
        });
    }
}
