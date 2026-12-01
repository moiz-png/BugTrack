package com.bugtrack.dao;

import com.bugtrack.domain.Attachment;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes {@link Attachment attachments}. Only the file's path is stored; the file itself is handled by
 * the service layer.
 */
public interface AttachmentRepository {

    /**
     * Finds an attachment with its uploader loaded.
     *
     * @param id the attachment's id
     * @return the attachment, or empty if there is none
     */
    Optional<Attachment> findById(long id);

    /**
     * Lists the attachments of a bug, oldest first, with uploader loaded.
     *
     * @param bugId the bug's id
     * @return the attachments
     */
    List<Attachment> findByBug(long bugId);

    /**
     * Saves an attachment. Set the bug first with {@link Attachment#setBug}.
     *
     * @param attachment the attachment to save
     * @return the saved attachment, with its id filled in
     */
    Attachment save(Attachment attachment);

    /**
     * Deletes an attachment's database row.
     *
     * @param attachment the attachment to delete
     */
    void delete(Attachment attachment);
}
