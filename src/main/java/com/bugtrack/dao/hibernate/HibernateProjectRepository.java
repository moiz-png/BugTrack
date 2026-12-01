package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import java.util.List;
import java.util.Optional;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;

/**
 * {@link ProjectRepository} on Hibernate. A project is loaded with its creator, modules, members and each
 * member's user, so it can be used after the session closes.
 */
public class HibernateProjectRepository extends HibernateRepositorySupport implements ProjectRepository {

    private static final String SELECT_PROJECT = "select p from Project p join fetch p.createdBy";

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateProjectRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public Optional<Project> findById(long id) {
        return read(session -> session
                .createQuery(SELECT_PROJECT + " where p.id = :id", Project.class)
                .setParameter("id", id)
                .uniqueResultOptional()
                .map(HibernateProjectRepository::loadGraph));
    }

    @Override
    public List<Project> findAll() {
        return read(session -> session
                .createQuery(SELECT_PROJECT + " order by lower(p.name), p.id", Project.class)
                .list()
                .stream().map(HibernateProjectRepository::loadGraph).toList());
    }

    @Override
    public List<Project> findByMember(long userId) {
        return read(session -> session
                .createQuery(SELECT_PROJECT + " where p.id in"
                        + " (select m.project.id from ProjectMember m where m.user.id = :userId)"
                        + " order by lower(p.name), p.id", Project.class)
                .setParameter("userId", userId)
                .list()
                .stream().map(HibernateProjectRepository::loadGraph).toList());
    }

    @Override
    public Optional<Module> findModuleById(long moduleId) {
        return read(session -> session
                .createQuery("select m from Module m join fetch m.project where m.id = :id", Module.class)
                .setParameter("id", moduleId)
                .uniqueResultOptional());
    }

    @Override
    public Project save(Project project) {
        return write(session -> {
            // Always merge, never persist: a membership's key is derived from its project and user (@MapsId),
            // and persist refuses members whose user was loaded in an earlier session.
            Project saved = session.merge(project);
            session.flush();
            return loadGraph(saved);
        });
    }

    @Override
    public void delete(Project project) {
        write(session -> {
            Project managed = session.find(Project.class, project.getId());
            if (managed != null) {
                session.remove(managed);
            }
            return null;
        });
    }

    /** Initializes everything a caller needs while the session is still open. */
    private static Project loadGraph(Project project) {
        Hibernate.initialize(project.getCreatedBy());
        Hibernate.initialize(project.getModules());
        Hibernate.initialize(project.getMembers());
        project.getMembers().forEach(member -> Hibernate.initialize(member.getUser()));
        return project;
    }
}
