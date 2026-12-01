package com.bugtrack.service;

import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Resolution;
import java.util.List;
import java.util.Optional;

/**
 * A bug together with the things the bug details screen shows next to it: its latest fix and its attachments.
 * Comments and history are read separately, because a screen loads them in their own tabs.
 *
 * @param bug         the bug, with its project, module, reporter and assignee loaded
 * @param latestFix   the most recent fix a developer submitted, or empty if the bug was never fixed
 * @param attachments the files attached to the bug, oldest first
 */
public record BugDetail(Bug bug, Optional<Resolution> latestFix, List<Attachment> attachments) {
}
