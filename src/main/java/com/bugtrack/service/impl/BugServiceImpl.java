package com.bugtrack.service.impl;

import com.bugtrack.command.BugFields;
import com.bugtrack.command.CommandHistory;
import com.bugtrack.command.EditBugCommand;
import com.bugtrack.command.EditCommand;
import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.dao.Page;
import com.bugtrack.dao.PageRequest;
import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.event.BugEvent;
import com.bugtrack.event.BugEventPublisher;
import com.bugtrack.event.BugEventType;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.PermissionDeniedException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.factory.BugDraft;
import com.bugtrack.factory.BugFactory;
import com.bugtrack.security.PermissionPolicy;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.BugDetail;
import com.bugtrack.service.BugService;
import com.bugtrack.service.DuplicateDetector;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link BugService} on the repositories. Reporting and editing go through the {@link BugFactory}, which owns the
 * field rules, and editing is a {@link EditBugCommand} so it can be undone.
 */
public class BugServiceImpl implements BugService {

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png", "jpg", "image/jpeg", "jpeg", "image/jpeg", "gif", "image/gif",
            "pdf", "application/pdf", "txt", "text/plain", "log", "text/plain", "mp4", "video/mp4",
            "webm", "video/webm", "zip", "application/zip");

    private final AuthService auth;
    private final BugRepository bugs;
    private final ProjectRepository projects;
    private final AttachmentRepository attachments;
    private final ResolutionRepository resolutions;
    private final ActivityLogRepository history;
    private final BugEventPublisher events;
    private final Map<Long, CommandHistory> undoHistories = new ConcurrentHashMap<>();

    /**
     * Creates the service.
     *
     * @param auth        checks who is acting
     * @param bugs        where bugs are read and saved
     * @param projects    where projects and modules are looked up
     * @param attachments where attachments are read and saved
     * @param resolutions where fixes are read
     * @param history     where change history is read
     * @param events      told about every change
     */
    public BugServiceImpl(AuthService auth, BugRepository bugs, ProjectRepository projects,
                          AttachmentRepository attachments, ResolutionRepository resolutions,
                          ActivityLogRepository history, BugEventPublisher events) {
        if (auth == null || bugs == null || projects == null || attachments == null || resolutions == null
                || history == null || events == null) {
            throw new IllegalArgumentException("all collaborators are required");
        }
        this.auth = auth;
        this.bugs = bugs;
        this.projects = projects;
        this.attachments = attachments;
        this.resolutions = resolutions;
        this.history = history;
        this.events = events;
    }

    @Override
    public Bug report(long actorId, BugDraft draft) {
        User actor = auth.authorize(actorId, Role.ADMIN, Role.QA_TESTER);
        Project project = Lookups.project(projects, draft.projectId());
        Module module = draft.moduleId() == null ? null : Lookups.module(projects, draft.moduleId());
        Bug saved = bugs.save(BugFactory.create(draft, actor, project, module));
        events.publish(BugEvent.of(BugEventType.REPORTED, saved, actor));
        return saved;
    }

    @Override
    public Bug update(long actorId, long bugId, BugDraft draft) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        requireMayEdit(actor, bug);
        Project project = Lookups.project(projects, draft.projectId());
        Module module = draft.moduleId() == null ? null : Lookups.module(projects, draft.moduleId());
        BugFields before = BugFields.of(bug);
        BugFields after = BugFactory.edit(before, draft, project, module, PermissionPolicy.canSetPriority(actor));
        List<String> changed = after.differencesFrom(before);
        if (changed.isEmpty()) {
            return bug;
        }
        CommandHistory undo = undoHistoryOf(actorId);
        synchronized (undo) {
            undo.run(new EditBugCommand(bugs, bugId, before, after));
        }
        Bug saved = Lookups.bug(bugs, bugId);
        events.publish(BugEvent.of(BugEventType.EDITED, saved, actor).withDetail(String.join(", ", changed)));
        return saved;
    }

    @Override
    public Optional<Bug> undoLastEdit(long actorId) {
        User actor = auth.authenticate(actorId);
        CommandHistory undo = undoHistories.get(actorId);
        if (undo == null) {
            return Optional.empty();
        }
        synchronized (undo) {
            Optional<EditCommand> last = undo.peek();
            if (last.isEmpty()) {
                return Optional.empty();
            }
            if (!(last.get() instanceof EditBugCommand edit)) {
                undo.undoLast();
                return Optional.empty();
            }
            Bug bug = Lookups.bug(bugs, edit.bugId());
            try {
                requireMayEdit(actor, bug);
            } catch (IllegalTransitionException | PermissionDeniedException e) {
                undo.discardLast();         // it can never be undone now, so do not offer it again
                throw e;
            }
            undo.undoLast();
            Bug restored = Lookups.bug(bugs, edit.bugId());
            events.publish(BugEvent.of(BugEventType.EDIT_UNDONE, restored, actor).withDetail(edit.description()));
            return Optional.of(restored);
        }
    }

    @Override
    public void clearUndoHistory(long actorId) {
        CommandHistory undo = undoHistories.remove(actorId);
        if (undo != null) {
            synchronized (undo) {
                undo.clear();
            }
        }
    }

    @Override
    public BugDetail get(long actorId, long bugId) {
        auth.authenticate(actorId);
        return detailOf(Lookups.bug(bugs, bugId));
    }

    @Override
    public List<Bug> search(long actorId, BugSearchCriteria criteria) {
        auth.authenticate(actorId);
        return bugs.find(criteria == null ? BugSearchCriteria.all() : criteria);
    }

    @Override
    public Page<Bug> search(long actorId, BugSearchCriteria criteria, PageRequest request) {
        auth.authenticate(actorId);
        return bugs.search(criteria == null ? BugSearchCriteria.all() : criteria, request);
    }

    @Override
    public List<Bug> findSimilar(long actorId, long projectId, String title) {
        auth.authenticate(actorId);
        if (DuplicateDetector.keywords(title).isEmpty()) {
            return List.of();
        }
        return DuplicateDetector.findSimilar(title, bugs.findOpenByProject(projectId));
    }

    @Override
    public BugDetail addAttachment(long actorId, long bugId, String path) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        if (path == null || path.isBlank()) {
            throw new ValidationException("Choose a file to attach.");
        }
        String fileName = fileName(path.trim());
        Attachment attachment = new Attachment(actor, path.trim(), contentType(fileName));
        attachment.setBug(bug);
        attachments.save(attachment);
        events.publish(BugEvent.of(BugEventType.ATTACHED, bug, actor).withDetail(fileName));
        return detailOf(bug);
    }

    @Override
    public List<ActivityLog> history(long actorId, long bugId) {
        auth.authenticate(actorId);
        Lookups.bug(bugs, bugId);
        return history.findByBug(bugId);
    }

    private void requireMayEdit(User actor, Bug bug) {
        if (!bug.getStatus().isOpen()) {
            throw new IllegalTransitionException("Closed or rejected bugs cannot be edited.");
        }
        if (!PermissionPolicy.canEdit(actor, bug)) {
            throw new PermissionDeniedException("Only the reporter or an Admin / PM can edit this bug.");
        }
    }

    private BugDetail detailOf(Bug bug) {
        return new BugDetail(bug, resolutions.findLatestByBug(bug.getId()), attachments.findByBug(bug.getId()));
    }

    private CommandHistory undoHistoryOf(long actorId) {
        return undoHistories.computeIfAbsent(actorId, id -> new CommandHistory());
    }

    private static String fileName(String path) {
        int cut = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return cut < 0 ? path : path.substring(cut + 1);
    }

    private static String contentType(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return CONTENT_TYPES.getOrDefault(extension, "application/octet-stream");
    }
}
