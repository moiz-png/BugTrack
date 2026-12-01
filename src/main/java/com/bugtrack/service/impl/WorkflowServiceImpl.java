package com.bugtrack.service.impl;

import com.bugtrack.dao.AssignmentDao;
import com.bugtrack.dao.AssignmentRequest;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.event.BugEvent;
import com.bugtrack.event.BugEventPublisher;
import com.bugtrack.event.BugEventType;
import com.bugtrack.exception.IllegalTransitionException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.security.PermissionPolicy;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.WorkflowService;
import com.bugtrack.workflow.LifecycleAction;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@link WorkflowService}. Each move is checked for the user's role ({@link PermissionPolicy}), then made by the
 * bug's own {@link com.bugtrack.workflow.BugState State}, saved, and published as an event.
 *
 * <p>Assignments are the exception to "save with the repository": they go through the {@link AssignmentDao}, which
 * saves the bug, its history entry and the developer's notification in one JDBC transaction (FR-16, FR-21). The
 * published events then say so, so the listeners do not write them a second time.</p>
 */
public class WorkflowServiceImpl implements WorkflowService {

    private final AuthService auth;
    private final BugRepository bugs;
    private final UserRepository users;
    private final ResolutionRepository resolutions;
    private final CommentRepository comments;
    private final AssignmentDao assignments;
    private final BugEventPublisher events;

    /**
     * Creates the service.
     *
     * @param auth        checks who is acting
     * @param bugs        where bugs are read and saved
     * @param users       where developers are looked up
     * @param resolutions where fixes are saved
     * @param comments    where the reopen reason is saved as a comment
     * @param assignments the transactional assignment DAO
     * @param events      told about every move
     */
    public WorkflowServiceImpl(AuthService auth, BugRepository bugs, UserRepository users,
                               ResolutionRepository resolutions, CommentRepository comments,
                               AssignmentDao assignments, BugEventPublisher events) {
        if (auth == null || bugs == null || users == null || resolutions == null || comments == null
                || assignments == null || events == null) {
            throw new IllegalArgumentException("all collaborators are required");
        }
        this.auth = auth;
        this.bugs = bugs;
        this.users = users;
        this.resolutions = resolutions;
        this.comments = comments;
        this.assignments = assignments;
        this.events = events;
    }

    @Override
    public Bug assign(long actorId, long bugId, long developerId, Priority priority, LocalDate dueDate) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        PermissionPolicy.require(LifecycleAction.ASSIGN, actor, bug);
        User developer = activeDeveloper(developerId);
        BugStatus previous = bug.getStatus();
        bug.assign(developer);                      // the State checks that the bug may be assigned now

        Priority finalPriority = priority != null ? priority : bug.getPriority();
        assignments.assign(new AssignmentRequest(bugId, developerId, actorId, finalPriority, dueDate, bug.getStatus()));

        Bug updated = Lookups.bug(bugs, bugId);
        events.publish(BugEvent.of(BugEventType.ASSIGNED, updated, actor).withPreviousStatus(previous)
                .withTarget(developer).withRecorded(true, true));
        return updated;
    }

    @Override
    public Bug startWork(long actorId, long bugId) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        PermissionPolicy.require(LifecycleAction.START_WORK, actor, bug);
        BugStatus previous = bug.getStatus();
        bug.startWork();
        Bug saved = bugs.save(bug);
        events.publish(BugEvent.of(BugEventType.WORK_STARTED, saved, actor).withPreviousStatus(previous));
        return saved;
    }

    @Override
    public Bug resolve(long actorId, long bugId, String rootCause, String fixDescription, String commitRef) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        PermissionPolicy.require(LifecycleAction.RESOLVE, actor, bug);
        if (isBlank(rootCause) || isBlank(fixDescription)) {
            throw new ValidationException("Enter the root cause and the fix description.");
        }
        String reference = isBlank(commitRef) ? null : commitRef.trim();
        if (reference != null && reference.length() > 100) {
            throw new ValidationException("The commit or build reference must be at most 100 characters.");
        }
        BugStatus previous = bug.getStatus();
        Resolution fix = new Resolution(actor, rootCause.trim(), fixDescription.trim(), reference);
        bug.resolve(fix);                           // Resolved ...
        bug.submitToQa();                           // ... and straight on to QA verification (FR-19)
        Bug saved = bugs.save(bug);
        resolutions.save(fix);
        events.publish(BugEvent.of(BugEventType.RESOLVED, saved, actor).withPreviousStatus(previous));
        return saved;
    }

    @Override
    public Bug verify(long actorId, long bugId) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        PermissionPolicy.require(LifecycleAction.VERIFY, actor, bug);
        BugStatus previous = bug.getStatus();
        bug.verify();
        Bug saved = bugs.save(bug);
        events.publish(BugEvent.of(BugEventType.VERIFIED, saved, actor).withPreviousStatus(previous));
        return saved;
    }

    @Override
    public Bug reopen(long actorId, long bugId, String reason) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        PermissionPolicy.require(LifecycleAction.REOPEN, actor, bug);
        BugStatus previous = bug.getStatus();
        bug.reopen(reason);
        Bug saved = bugs.save(bug);
        String cleanReason = reason.trim();
        Comment comment = new Comment(actor, "Reopened: " + cleanReason);
        comment.setBug(saved);
        comments.save(comment);
        events.publish(BugEvent.of(BugEventType.REOPENED, saved, actor).withPreviousStatus(previous)
                .withDetail(cleanReason));
        return saved;
    }

    @Override
    public Bug reject(long actorId, long bugId, String reason) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        PermissionPolicy.require(LifecycleAction.REJECT, actor, bug);
        BugStatus previous = bug.getStatus();
        bug.reject(reason);
        Bug saved = bugs.save(bug);
        events.publish(BugEvent.of(BugEventType.REJECTED, saved, actor).withPreviousStatus(previous)
                .withDetail(reason.trim()));
        return saved;
    }

    @Override
    public int bulkAssign(long actorId, List<Long> bugIds, long developerId) {
        User actor = auth.authorize(actorId, Role.ADMIN);
        Set<Long> unique = requireSelection(bugIds);
        User developer = activeDeveloper(developerId);

        List<Bug> selected = new ArrayList<>();
        List<BugStatus> before = new ArrayList<>();
        List<AssignmentRequest> requests = new ArrayList<>();
        for (long id : unique) {
            Bug bug = Lookups.bug(bugs, id);
            PermissionPolicy.require(LifecycleAction.ASSIGN, actor, bug);
            before.add(bug.getStatus());
            bug.assign(developer);                  // any bug that cannot be assigned stops the whole batch here
            selected.add(bug);
            requests.add(new AssignmentRequest(id, developerId, actorId, bug.getPriority(), bug.getDueDate(),
                    bug.getStatus()));
        }
        assignments.assignAll(requests);

        for (int i = 0; i < selected.size(); i++) {
            events.publish(BugEvent.of(BugEventType.ASSIGNED, selected.get(i), actor)
                    .withPreviousStatus(before.get(i)).withTarget(developer).withRecorded(true, true));
        }
        return selected.size();
    }

    @Override
    public int bulkClose(long actorId, List<Long> bugIds) {
        User actor = auth.authorize(actorId, Role.ADMIN);
        Set<Long> unique = requireSelection(bugIds);

        List<Bug> selected = new ArrayList<>();
        for (long id : unique) {
            Bug bug = Lookups.bug(bugs, id);
            if (bug.getStatus() != BugStatus.QA_VERIFICATION) {
                throw new IllegalTransitionException("Nothing was closed: bug #" + id + " is "
                        + bug.getStatus().label() + ", not waiting in QA Verification.");
            }
            bug.verify();
            selected.add(bug);
        }
        assignments.bulkUpdateStatus(new ArrayList<>(unique), BugStatus.QA_VERIFICATION, BugStatus.CLOSED, actorId);

        for (Bug bug : selected) {
            events.publish(BugEvent.of(BugEventType.VERIFIED, bug, actor)
                    .withPreviousStatus(BugStatus.QA_VERIFICATION).withRecorded(true, false));
        }
        return selected.size();
    }

    @Override
    public Set<LifecycleAction> availableActions(long actorId, long bugId) {
        User actor = auth.authenticate(actorId);
        Bug bug = Lookups.bug(bugs, bugId);
        Set<LifecycleAction> available = EnumSet.noneOf(LifecycleAction.class);
        for (LifecycleAction action : bug.getState().allowedActions()) {
            if (action != LifecycleAction.SUBMIT_TO_QA && PermissionPolicy.isAllowed(action, actor, bug)) {
                available.add(action);
            }
        }
        return available;
    }

    private User activeDeveloper(long developerId) {
        User developer = Lookups.user(users, developerId);
        if (developer.getRole() != Role.DEVELOPER || !developer.isActive()) {
            throw new ValidationException("Bugs can only be assigned to active developers.");
        }
        return developer;
    }

    private static Set<Long> requireSelection(List<Long> bugIds) {
        if (bugIds == null || bugIds.isEmpty()) {
            throw new ValidationException("Select at least one bug.");
        }
        return new LinkedHashSet<>(bugIds);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
