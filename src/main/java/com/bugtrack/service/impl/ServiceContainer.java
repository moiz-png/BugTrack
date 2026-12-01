package com.bugtrack.service.impl;

import com.bugtrack.dao.ActivityLogRepository;
import com.bugtrack.dao.AssignmentDao;
import com.bugtrack.dao.AttachmentRepository;
import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.CommentRepository;
import com.bugtrack.dao.NotificationRepository;
import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.ReportDao;
import com.bugtrack.dao.ResolutionRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.dao.hibernate.HibernateActivityLogRepository;
import com.bugtrack.dao.hibernate.HibernateAttachmentRepository;
import com.bugtrack.dao.hibernate.HibernateBugRepository;
import com.bugtrack.dao.hibernate.HibernateCommentRepository;
import com.bugtrack.dao.hibernate.HibernateNotificationRepository;
import com.bugtrack.dao.hibernate.HibernateProjectRepository;
import com.bugtrack.dao.hibernate.HibernateResolutionRepository;
import com.bugtrack.dao.hibernate.HibernateUserRepository;
import com.bugtrack.dao.jdbc.JdbcAssignmentDao;
import com.bugtrack.dao.jdbc.JdbcReportDao;
import com.bugtrack.event.ActivityLogListener;
import com.bugtrack.event.BugEventPublisher;
import com.bugtrack.event.DashboardRefreshListener;
import com.bugtrack.event.NotificationListener;
import com.bugtrack.infra.ConnectionManager;
import com.bugtrack.infra.HibernateUtil;
import com.bugtrack.report.ReportService;
import com.bugtrack.report.export.CsvExportStrategy;
import com.bugtrack.report.export.PdfExportStrategy;
import com.bugtrack.security.PasswordHasher;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.BugService;
import com.bugtrack.service.CommentService;
import com.bugtrack.service.NotificationService;
import com.bugtrack.service.ProjectService;
import com.bugtrack.service.UserService;
import com.bugtrack.service.WorkflowService;
import com.bugtrack.snapshot.SettingsStore;
import com.bugtrack.snapshot.SnapshotService;
import java.util.List;
import org.hibernate.SessionFactory;

/**
 * The one place where the layers are wired together (the composition root). It creates the repositories and DAOs
 * on a session factory and a connection pool, the event publisher with its three listeners, and every service,
 * handing each one only the interfaces it depends on through its constructor (Dependency Inversion, NFR-13).
 *
 * <p>The user interface asks for the services here; it never creates a repository or a DAO itself.</p>
 */
public final class ServiceContainer {

    private final AuthService auth;
    private final UserService users;
    private final ProjectService projects;
    private final BugService bugs;
    private final WorkflowService workflow;
    private final CommentService comments;
    private final NotificationService notifications;
    private final ReportService reports;
    private final SnapshotService snapshots;
    private final SettingsStore settings;
    private final BugEventPublisher events;
    private final DashboardRefreshListener dashboard;

    private ServiceContainer(SessionFactory sessionFactory, ConnectionManager connections, SettingsStore settings,
                             PasswordHasher hasher) {
        UserRepository userRepository = new HibernateUserRepository(sessionFactory);
        ProjectRepository projectRepository = new HibernateProjectRepository(sessionFactory);
        BugRepository bugRepository = new HibernateBugRepository(sessionFactory);
        CommentRepository commentRepository = new HibernateCommentRepository(sessionFactory);
        AttachmentRepository attachmentRepository = new HibernateAttachmentRepository(sessionFactory);
        ResolutionRepository resolutionRepository = new HibernateResolutionRepository(sessionFactory);
        ActivityLogRepository activityLogRepository = new HibernateActivityLogRepository(sessionFactory);
        NotificationRepository notificationRepository = new HibernateNotificationRepository(sessionFactory);
        AssignmentDao assignmentDao = new JdbcAssignmentDao(connections);
        ReportDao reportDao = new JdbcReportDao(connections);

        this.events = new BugEventPublisher();
        this.dashboard = new DashboardRefreshListener();
        events.subscribe(new ActivityLogListener(activityLogRepository));
        events.subscribe(new NotificationListener(notificationRepository, userRepository));
        events.subscribe(dashboard);

        this.settings = settings;
        this.auth = new AuthServiceImpl(userRepository, hasher);
        this.users = new UserServiceImpl(auth, userRepository, hasher);
        this.projects = new ProjectServiceImpl(auth, projectRepository, userRepository);
        this.bugs = new BugServiceImpl(auth, bugRepository, projectRepository, attachmentRepository,
                resolutionRepository, activityLogRepository, events);
        this.workflow = new WorkflowServiceImpl(auth, bugRepository, userRepository, resolutionRepository,
                commentRepository, assignmentDao, events);
        this.comments = new CommentServiceImpl(auth, bugRepository, commentRepository, userRepository, events);
        this.notifications = new NotificationServiceImpl(auth, notificationRepository);
        this.reports = new ReportService(reportDao, List.of(new CsvExportStrategy(), new PdfExportStrategy()));
        this.snapshots = new SnapshotService(bugRepository, commentRepository, resolutionRepository,
                activityLogRepository, attachmentRepository);
    }

    /**
     * Wires everything on a given session factory and connection pool.
     *
     * @param sessionFactory where Hibernate repositories get their sessions
     * @param connections    where the JDBC DAOs get their connections
     * @param settings       where each user's settings file is kept
     * @param hasher         hashes passwords; tests pass a cheap one
     * @return the wired services
     */
    public static ServiceContainer create(SessionFactory sessionFactory, ConnectionManager connections,
                                          SettingsStore settings, PasswordHasher hasher) {
        return new ServiceContainer(sessionFactory, connections, settings, hasher);
    }

    /**
     * Wires everything on the application's shared pool and session factory, which are started from
     * {@code config/db.properties} on first use.
     *
     * @param settings where each user's settings file is kept
     * @return the wired services
     * @throws com.bugtrack.exception.DataAccessException if the database is not configured or cannot be reached
     */
    public static ServiceContainer connect(SettingsStore settings) {
        return create(HibernateUtil.getInstance().getSessionFactory(), ConnectionManager.getInstance(), settings,
                new PasswordHasher());
    }

    /** @return login, sessions and role checks */
    public AuthService auth() {
        return auth;
    }

    /** @return user accounts */
    public UserService users() {
        return users;
    }

    /** @return projects, modules and members */
    public ProjectService projects() {
        return projects;
    }

    /** @return reporting, finding and editing bugs */
    public BugService bugs() {
        return bugs;
    }

    /** @return the bug lifecycle moves */
    public WorkflowService workflow() {
        return workflow;
    }

    /** @return comments */
    public CommentService comments() {
        return comments;
    }

    /** @return notifications */
    public NotificationService notifications() {
        return notifications;
    }

    /** @return reports and their export */
    public ReportService reports() {
        return reports;
    }

    /** @return report snapshots and the offline bug export */
    public SnapshotService snapshots() {
        return snapshots;
    }

    /** @return the per-user settings files */
    public SettingsStore settings() {
        return settings;
    }

    /** @return the publisher; subscribe more listeners to it to react to bug changes */
    public BugEventPublisher events() {
        return events;
    }

    /** @return the listener that counts bug changes for the dashboards */
    public DashboardRefreshListener dashboard() {
        return dashboard;
    }
}
