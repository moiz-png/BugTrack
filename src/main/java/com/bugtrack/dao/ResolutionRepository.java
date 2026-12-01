package com.bugtrack.dao;

import com.bugtrack.domain.Resolution;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes {@link Resolution resolutions}, the fixes developers submit (FR-19).
 */
public interface ResolutionRepository {

    /**
     * Lists the fixes submitted for a bug, oldest first, with the developer loaded. A bug that was reopened and
     * fixed again has more than one.
     *
     * @param bugId the bug's id
     * @return the resolutions
     */
    List<Resolution> findByBug(long bugId);

    /**
     * Finds the most recent fix for a bug, the one QA verifies.
     *
     * @param bugId the bug's id
     * @return the latest resolution, or empty if the bug was never fixed
     */
    Optional<Resolution> findLatestByBug(long bugId);

    /**
     * Saves a resolution. Set the bug first with {@link Resolution#setBug}.
     *
     * @param resolution the resolution to save
     * @return the saved resolution, with its id filled in
     */
    Resolution save(Resolution resolution);
}
