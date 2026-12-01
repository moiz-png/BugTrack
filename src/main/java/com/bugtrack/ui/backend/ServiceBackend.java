package com.bugtrack.ui.backend;

import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.domain.ActivityLog;
import com.bugtrack.domain.Attachment;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Comment;
import com.bugtrack.domain.Notification;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.ProjectMember;
import com.bugtrack.domain.Resolution;
import com.bugtrack.domain.User;
import com.bugtrack.event.ActivityAction;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.BusinessException;
import com.bugtrack.exception.ConcurrentUpdateException;
import com.bugtrack.exception.DataAccessException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.factory.ReportFactory;
import com.bugtrack.report.Report;
import com.bugtrack.service.BugDetail;
import com.bugtrack.service.ProjectDraft;
import com.bugtrack.service.impl.ServiceContainer;
import com.bugtrack.snapshot.SavedSearch;
import com.bugtrack.snapshot.Theme;
import com.bugtrack.snapshot.UserSettings;
import com.bugtrack.ui.model.ActivityView;
import com.bugtrack.ui.model.BugDraft;
import com.bugtrack.ui.model.BugFilter;
import com.bugtrack.ui.model.BugStatus;
import com.bugtrack.ui.model.BugView;
import com.bugtrack.ui.model.CommentView;
import com.bugtrack.ui.model.ExportFormat;
import com.bugtrack.ui.model.NotificationView;
import com.bugtrack.ui.model.OfflineExportView;
import com.bugtrack.ui.model.Priority;
import com.bugtrack.ui.model.ProjectView;
import com.bugtrack.ui.model.ReportType;
import com.bugtrack.ui.model.ReportView;
import com.bugtrack.ui.model.ResolutionView;
import com.bugtrack.ui.model.Role;
import com.bugtrack.ui.model.Severity;
import com.bugtrack.ui.model.SettingsView;
import com.bugtrack.ui.model.UserView;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The adapter that connects the screens to the real backend: it implements {@link UiBackend} by calling the
 * services ({@code AuthService}, {@code BugService}, {@code WorkflowService}, ...) and turns their domain objects
 * into the {@code ui.model} views the screens display. No screen has to change (see {@code docs/FRONTEND.md}).
 *
 * <p><b>Who is acting.</b> Several {@link UiBackend} methods, such as {@link #listUsers()}, do not say who is asking,
 * but every service needs to know. The adapter remembers the user who logged in last and uses them for those calls.
 * That is right for a desktop application with one person at a time. The services still check on every call that
 * this user has a live session and the right role, so the adapter is never trusted with a permission decision.</p>
 *
 * <p><b>Errors.</b> The screens expect {@link IllegalStateException} when an action is not allowed and
 * {@link IllegalArgumentException} when something does not exist, with a message for the user. Business-rule
 * exceptions from the services are translated that way; their messages are already written for the user.</p>
 */
public class ServiceBackend implements UiBackend {

    private static final int REPORT_CACHE_SIZE = 16;

    private final ServiceContainer services;
    private volatile Long currentUserId;

    /**
     * Remembers the full {@link Report} behind each {@link ReportView} the screens were given, so that exporting a
     * report writes all its columns even though the screen only shows the first number column. A view that was
     * not generated here, such as one opened from a snapshot file, is rebuilt from its two visible columns.
     */
    private final Map<ReportView, Report> reports = Collections.synchronizedMap(
            new LinkedHashMap<>(REPORT_CACHE_SIZE, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<ReportView, Report> eldest) {
                    return size() > REPORT_CACHE_SIZE;
                }
            });

    /**
     * Creates the adapter.
     *
     * @param services the wired services
     */
    public ServiceBackend(ServiceContainer services) {
        if (services == null) {
            throw new IllegalArgumentException("services must not be null");
        }
        this.services = services;
    }

    // ===================== Authentication =====================

    @Override
    public Optional<UserView> login(String email, String password) {
        try {
            User user = services.auth().login(email, password);
            currentUserId = user.getId();
            return Optional.of(view(user));
        } catch (AuthenticationException e) {
            return Optional.empty();
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    @Override
    public void logout(UserView user) {
        run(() -> {
            services.auth().logout(user.getId());
            services.bugs().clearUndoHistory(user.getId());
        });
        Long current = currentUserId;
        if (current != null && current == user.getId()) {
            currentUserId = null;
        }
    }

    // ===================== Users =====================

    @Override
    public List<UserView> listUsers() {
        return call(() -> services.users().listAll(actor()).stream().map(this::view).toList());
    }

    @Override
    public List<UserView> listUsersByRole(Role role) {
        return call(() -> services.users().listByRole(actor(), domain(role)).stream().map(this::view).toList());
    }

    @Override
    public UserView createUser(String name, String email, Role role, String password) {
        return call(() -> view(services.users().create(actor(), name, email, domain(role), password)));
    }

    @Override
    public UserView updateUser(UserView user) {
        return call(() -> view(services.users().update(actor(), user.getId(), user.getName(), user.getEmail(),
                domain(user.getRole()))));
    }

    @Override
    public void setUserActive(long userId, boolean active) {
        run(() -> services.users().setActive(actor(), userId, active));
    }

    @Override
    public void resetPassword(long userId, String newPassword) {
        run(() -> services.users().resetPassword(actor(), userId, newPassword));
    }

    // ===================== Projects =====================

    @Override
    public List<ProjectView> listProjects() {
        return call(() -> services.projects().listAll(actor()).stream().map(this::view).toList());
    }

    @Override
    public ProjectView saveProject(ProjectView project) {
        return call(() -> {
            ProjectDraft draft = new ProjectDraft(project.getId() == 0 ? null : project.getId(), project.getName(),
                    project.getDescription(), project.getVersion(), project.getModules(), project.getMemberIds());
            Project saved = services.projects().save(actor(), draft);
            project.setId(saved.getId());
            return view(saved);
        });
    }

    // ===================== Bugs =====================

    @Override
    public List<BugView> findBugs(BugFilter filter) {
        return call(() -> services.bugs().search(actor(), criteria(filter)).stream().map(this::listView).toList());
    }

    @Override
    public BugView getBug(long bugId) {
        return call(() -> detailView(services.bugs().get(actor(), bugId)));
    }

    @Override
    public List<BugView> findSimilarBugs(long projectId, String title) {
        return call(() -> services.bugs().findSimilar(actor(), projectId, title).stream().map(this::listView)
                .toList());
    }

    @Override
    public BugView reportBug(BugDraft draft, UserView reporter) {
        return call(() -> {
            long actorId = reporter.getId();
            Bug bug = services.bugs().report(actorId, factoryDraft(draft, actorId));
            if (draft.attachments() != null) {
                for (String path : draft.attachments()) {
                    services.bugs().addAttachment(actorId, bug.getId(), path);
                }
            }
            return detailView(services.bugs().get(actorId, bug.getId()));
        });
    }

    @Override
    public BugView updateBug(long bugId, BugDraft draft, UserView actor) {
        return call(() -> {
            services.bugs().update(actor.getId(), bugId, factoryDraft(draft, actor.getId()));
            return detailView(services.bugs().get(actor.getId(), bugId));
        });
    }

    @Override
    public Optional<BugView> undoLastEdit(UserView actor) {
        return call(() -> services.bugs().undoLastEdit(actor.getId())
                .map(bug -> detailView(services.bugs().get(actor.getId(), bug.getId()))));
    }

    @Override
    public BugView addAttachment(long bugId, String path, UserView actor) {
        return call(() -> detailView(services.bugs().addAttachment(actor.getId(), bugId, path)));
    }

    // ===================== Workflow =====================

    @Override
    public BugView assignBug(long bugId, long assigneeId, Priority priority, LocalDate dueDate, UserView actor) {
        return call(() -> {
            services.workflow().assign(actor.getId(), bugId, assigneeId, domain(priority), dueDate);
            return fresh(actor, bugId);
        });
    }

    @Override
    public BugView startWork(long bugId, UserView actor) {
        return call(() -> {
            services.workflow().startWork(actor.getId(), bugId);
            return fresh(actor, bugId);
        });
    }

    @Override
    public BugView resolveBug(long bugId, String rootCause, String fixDescription, String commitRef, UserView actor) {
        return call(() -> {
            services.workflow().resolve(actor.getId(), bugId, rootCause, fixDescription, commitRef);
            return fresh(actor, bugId);
        });
    }

    @Override
    public BugView verifyFix(long bugId, UserView actor) {
        return call(() -> {
            services.workflow().verify(actor.getId(), bugId);
            return fresh(actor, bugId);
        });
    }

    @Override
    public BugView reopenBug(long bugId, String reason, UserView actor) {
        return call(() -> {
            services.workflow().reopen(actor.getId(), bugId, reason);
            return fresh(actor, bugId);
        });
    }

    @Override
    public BugView rejectBug(long bugId, String reason, UserView actor) {
        return call(() -> {
            services.workflow().reject(actor.getId(), bugId, reason);
            return fresh(actor, bugId);
        });
    }

    @Override
    public int bulkAssign(List<Long> bugIds, long assigneeId, UserView actor) {
        return call(() -> services.workflow().bulkAssign(actor.getId(), bugIds, assigneeId));
    }

    @Override
    public int bulkClose(List<Long> bugIds, UserView actor) {
        return call(() -> services.workflow().bulkClose(actor.getId(), bugIds));
    }

    // ===================== Comments, history, notifications =====================

    @Override
    public List<CommentView> listComments(long bugId) {
        return call(() -> services.comments().list(actor(), bugId).stream().map(this::view).toList());
    }

    @Override
    public CommentView addComment(long bugId, Long parentId, String body, UserView author) {
        return call(() -> view(services.comments().add(author.getId(), bugId, parentId, body)));
    }

    @Override
    public List<ActivityView> listActivity(long bugId) {
        return call(() -> {
            List<ActivityView> entries = new ArrayList<>(
                    services.bugs().history(actor(), bugId).stream().map(this::view).toList());
            Collections.reverse(entries);                 // the screen shows the newest entry first
            return entries;
        });
    }

    @Override
    public List<NotificationView> listNotifications(long userId) {
        return call(() -> services.notifications().list(userId).stream().map(this::view).toList());
    }

    @Override
    public long countUnread(long userId) {
        return call(() -> services.notifications().countUnread(userId));
    }

    @Override
    public void markNotificationRead(long notificationId) {
        run(() -> services.notifications().markRead(actor(), notificationId));
    }

    @Override
    public void markAllRead(long userId) {
        run(() -> services.notifications().markAllRead(userId));
    }

    // ===================== Reports and snapshots =====================

    @Override
    public ReportView buildReport(ReportType type, UserView viewer) {
        return call(() -> {
            User user = services.users().get(actor(), viewer.getId());
            Report report = services.reports().generate(domain(type), user);
            return remember(report);
        });
    }

    @Override
    public void exportReport(ReportView report, ExportFormat format, File target) throws IOException {
        try {
            services.reports().export(fullReport(report), domain(format), target);
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    @Override
    public void saveSnapshot(ReportView report, File target) throws IOException {
        try {
            services.snapshots().saveReport(fullReport(report), target);
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    @Override
    public ReportView loadSnapshot(File source) throws IOException {
        try {
            return remember(services.snapshots().loadReport(source));
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    @Override
    public void exportOfflineBugs(List<Long> bugIds, UserView actor, File target) throws IOException {
        try {
            long actorId = actor();
            for (long bugId : bugIds) {
                services.bugs().get(actorId, bugId); // only bugs this user may see can be exported
            }
            services.snapshots().exportBugs(bugIds, services.users().get(actorId, actor.getId()), target);
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    @Override
    public OfflineExportView openOfflineExport(File source) throws IOException {
        try {
            return OfflineExports.open(source);
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    // ===================== Settings =====================

    @Override
    public SettingsView loadSettings(long userId) {
        UserSettings settings = services.settings().load(userId);
        SettingsView view = new SettingsView();
        view.setTheme(settings.getTheme() == Theme.DARK ? SettingsView.DARK : SettingsView.LIGHT);
        view.setDefaultProjectId(settings.getDefaultProjectId());
        view.setPageSize(settings.getPageSize());
        settings.getSavedSearches().forEach((name, search) -> view.getSavedSearches().put(name, filter(search)));
        return view;
    }

    @Override
    public void saveSettings(long userId, SettingsView view) {
        // start from the saved settings, so what the screen does not edit (the table layout) is kept
        UserSettings settings = services.settings().load(userId);
        settings.setTheme(SettingsView.DARK.equals(view.getTheme()) ? Theme.DARK : Theme.LIGHT);
        settings.setDefaultProjectId(view.getDefaultProjectId());
        settings.setPageSize(Math.max(UserSettings.MIN_PAGE_SIZE, Math.min(UserSettings.MAX_PAGE_SIZE,
                view.getPageSize())));
        settings.getSavedSearches().clear();
        view.getSavedSearches().forEach((name, filter) -> settings.getSavedSearches().put(name, search(filter)));
        try {
            services.settings().save(userId, settings);
        } catch (IOException e) {
            throw new IllegalStateException("Your settings could not be saved: " + e.getMessage(), e);
        }
    }

    // ===================== Errors and the acting user =====================

    private long actor() {
        Long id = currentUserId;
        if (id == null) {
            throw new IllegalStateException("You are not logged in. Please log in.");
        }
        return id;
    }

    private <T> T call(Supplier<T> action) {
        try {
            return action.get();
        } catch (RuntimeException e) {
            throw translate(e);
        }
    }

    private void run(Runnable action) {
        call(() -> {
            action.run();
            return null;
        });
    }

    /** Turns the services' exceptions into the two the screens understand. */
    private static RuntimeException translate(RuntimeException e) {
        if (e instanceof NotFoundException) {
            return new IllegalArgumentException(e.getMessage(), e);
        }
        if (e instanceof BusinessException || e instanceof ConcurrentUpdateException) {
            return new IllegalStateException(e.getMessage(), e);
        }
        if (e instanceof DataAccessException) {
            return new IllegalStateException("The database could not complete the request: " + e.getMessage(), e);
        }
        return e;
    }

    // ===================== Mapping: domain to views =====================

    private UserView view(User user) {
        return new UserView(user.getId(), user.getName(), user.getEmail(), ui(user.getRole()), user.isActive());
    }

    private ProjectView view(Project project) {
        ProjectView view = new ProjectView(project.getId(), project.getName(), project.getDescription(),
                project.getVersion());
        project.getModules().forEach(module -> view.getModules().add(module.getName()));
        for (ProjectMember member : project.getMembers()) {
            view.getMemberIds().add(member.getUser().getId());
        }
        return view;
    }

    /** A bug as shown in a list: without the fix and the attachments, which only the details screen shows. */
    private BugView listView(Bug bug) {
        BugView view = new BugView();
        view.setId(bug.getId());
        view.setProjectId(bug.getProject().getId());
        view.setProjectName(bug.getProject().getName());
        view.setModule(bug.getModule() == null ? null : bug.getModule().getName());
        view.setVersion(bug.getAffectedVersion());
        view.setTitle(bug.getTitle());
        view.setDescription(bug.getDescription());
        view.setSteps(bug.getStepsToReproduce());
        view.setExpected(bug.getExpectedResult());
        view.setActual(bug.getActualResult());
        view.setEnvironment(bug.getEnvironment());
        view.setSeverity(ui(bug.getSeverity()));
        view.setPriority(ui(bug.getPriority()));
        view.setStatus(ui(bug.getStatus()));
        view.setReporter(view(bug.getReporter()));
        view.setAssignee(bug.getAssignee() == null ? null : view(bug.getAssignee()));
        view.setDueDate(bug.getDueDate());
        view.setReopenCount(bug.getReopenCount());
        view.setCreatedAt(bug.getCreatedAt());
        view.setUpdatedAt(bug.getUpdatedAt());
        return view;
    }

    private BugView detailView(BugDetail detail) {
        BugView view = listView(detail.bug());
        detail.latestFix().ifPresent(fix -> view.setResolution(view(fix)));
        List<String> paths = new ArrayList<>();
        for (Attachment attachment : detail.attachments()) {
            paths.add(attachment.getFilePath());
        }
        view.setAttachments(paths);
        return view;
    }

    private BugView fresh(UserView actor, long bugId) {
        return detailView(services.bugs().get(actor.getId(), bugId));
    }

    private ResolutionView view(Resolution fix) {
        return new ResolutionView(fix.getRootCause(), fix.getFixDescription(), fix.getCommitRef(),
                fix.getResolvedBy().getName(), fix.getResolvedAt());
    }

    private CommentView view(Comment comment) {
        return new CommentView(comment.getId(), comment.getBug() == null ? 0 : comment.getBug().getId(),
                comment.getParent() == null ? null : comment.getParent().getId(), comment.getAuthor().getName(),
                comment.getBody(), comment.getCreatedAt());
    }

    private NotificationView view(Notification notification) {
        return new NotificationView(notification.getId(), notification.getRecipient().getId(),
                notification.getBug().getId(), notification.getMessage(), notification.isRead(),
                notification.getCreatedAt());
    }

    /** History as the screen shows it: a sentence for the action, and statuses by their display names. */
    private ActivityView view(ActivityLog entry) {
        String action = entry.getAction();
        String oldValue = entry.getOldValue();
        String newValue = entry.getNewValue();
        if ("STATUS_CHANGED".equals(action) || "REPORTED".equals(action)) {
            oldValue = statusLabel(oldValue);
            newValue = statusLabel(newValue);
        }
        if (("ASSIGNED".equals(action) || "REASSIGNED".equals(action)) && oldValue == null) {
            oldValue = "Unassigned";
        }
        return new ActivityView(entry.getActor().getName(), ActivityAction.labelOf(action), oldValue, newValue,
                entry.getTimestamp());
    }

    private static String statusLabel(String name) {
        if (name == null) {
            return null;
        }
        try {
            return BugStatus.valueOf(name).label();
        } catch (IllegalArgumentException e) {
            return name;
        }
    }

    private ReportView remember(Report report) {
        ReportView view = new ReportView(ui(report.type()), report.title(), report.chartValues(),
                report.generatedAt(), report.generatedFor());
        reports.put(view, report);
        return view;
    }

    private Report fullReport(ReportView view) {
        Report known = reports.get(view);
        if (known != null) {
            return known;
        }
        com.bugtrack.report.ReportType type = domain(view.type());
        List<String> columns = ReportFactory.columnsFor(type);
        List<Report.Row> rows = new ArrayList<>();
        view.values().forEach((label, value) -> rows.add(Report.Row.of(label, value)));
        return new Report(type, view.title(), List.of(columns.get(0), columns.get(1)), rows, view.generatedAt(),
                view.generatedFor());
    }

    // ===================== Mapping: views to domain =====================

    private BugSearchCriteria criteria(BugFilter filter) {
        if (filter == null) {
            filter = BugFilter.all();
        }
        return BugSearchCriteria.builder()
                .text(filter.text()).projectId(filter.projectId()).moduleName(filter.module())
                .status(domain(filter.status())).priority(domain(filter.priority()))
                .severity(domain(filter.severity())).assigneeId(filter.assigneeId())
                .reporterId(filter.reporterId()).createdFrom(filter.createdFrom()).createdTo(filter.createdTo())
                .sortBy(BugSearchCriteria.SortField.UPDATED_AT, false)
                .build();
    }

    /** Turns the form into the factory's draft; the module arrives as a name and is looked up in the project. */
    private com.bugtrack.factory.BugDraft factoryDraft(BugDraft draft, long actorId) {
        Long moduleId = null;
        if (draft.module() != null && !draft.module().isBlank()) {
            Project project = services.projects().get(actorId, draft.projectId());
            moduleId = project.getModules().stream()
                    .filter(module -> module.getName().equalsIgnoreCase(draft.module().trim()))
                    .map(com.bugtrack.domain.Module::getId)
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("The module \"" + draft.module().trim()
                            + "\" does not exist in the project " + project.getName() + "."));
        }
        return new com.bugtrack.factory.BugDraft(draft.projectId(), moduleId, draft.version(), draft.title(),
                draft.description(), draft.steps(), draft.expected(), draft.actual(), draft.environment(),
                domain(draft.severity()), domain(draft.priority()));
    }

    private static SavedSearch search(BugFilter filter) {
        return new SavedSearch(filter.text(), filter.projectId(), null, filter.module(), domain(filter.status()),
                domain(filter.priority()), domain(filter.severity()), filter.assigneeId(), filter.reporterId(),
                filter.createdFrom(), filter.createdTo(), false);
    }

    private static BugFilter filter(SavedSearch search) {
        return new BugFilter(search.text(), search.projectId(), search.moduleName(), ui(search.status()),
                ui(search.priority()), ui(search.severity()), search.assigneeId(), search.reporterId(),
                search.createdFrom(), search.createdTo());
    }

    // ===================== Enum conversion (the enums have the same constant names) =====================

    private static com.bugtrack.domain.Role domain(Role role) {
        return role == null ? null : com.bugtrack.domain.Role.valueOf(role.name());
    }

    private static com.bugtrack.domain.Priority domain(Priority priority) {
        return priority == null ? null : com.bugtrack.domain.Priority.valueOf(priority.name());
    }

    private static com.bugtrack.domain.Severity domain(Severity severity) {
        return severity == null ? null : com.bugtrack.domain.Severity.valueOf(severity.name());
    }

    private static com.bugtrack.domain.BugStatus domain(BugStatus status) {
        return status == null ? null : com.bugtrack.domain.BugStatus.valueOf(status.name());
    }

    private static com.bugtrack.report.ReportType domain(ReportType type) {
        return com.bugtrack.report.ReportType.valueOf(type.name());
    }

    private static com.bugtrack.report.ExportFormat domain(ExportFormat format) {
        return com.bugtrack.report.ExportFormat.valueOf(format.name());
    }

    private static Role ui(com.bugtrack.domain.Role role) {
        return Role.valueOf(role.name());
    }

    private static Priority ui(com.bugtrack.domain.Priority priority) {
        return priority == null ? null : Priority.valueOf(priority.name());
    }

    private static Severity ui(com.bugtrack.domain.Severity severity) {
        return severity == null ? null : Severity.valueOf(severity.name());
    }

    private static BugStatus ui(com.bugtrack.domain.BugStatus status) {
        return status == null ? null : BugStatus.valueOf(status.name());
    }

    private static ReportType ui(com.bugtrack.report.ReportType type) {
        return ReportType.valueOf(type.name());
    }
}
