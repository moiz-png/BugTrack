package com.bugtrack.service;

import java.util.List;

/**
 * What the Admin fills in on the project screen (FR-06 to FR-08).
 *
 * @param id          the project's id, or {@code null} to create a new project
 * @param name        the project name; required
 * @param description a short description, or {@code null}
 * @param version     the current version number, or {@code null}
 * @param moduleNames the names of the project's modules; modules not listed are removed
 * @param memberIds   the ids of the team members; members not listed are removed
 */
public record ProjectDraft(Long id, String name, String description, String version, List<String> moduleNames,
                           List<Long> memberIds) {
}
