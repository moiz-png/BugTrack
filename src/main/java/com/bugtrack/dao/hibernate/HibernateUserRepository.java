package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.hibernate.SessionFactory;

/**
 * {@link UserRepository} on Hibernate.
 */
public class HibernateUserRepository extends HibernateRepositorySupport implements UserRepository {

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateUserRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public Optional<User> findById(long id) {
        return read(session -> Optional.ofNullable(session.find(User.class, id)));
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return read(session -> session
                .createQuery("from User u where lower(u.email) = :email", User.class)
                .setParameter("email", normalize(email))
                .uniqueResultOptional());
    }

    @Override
    public boolean existsByEmail(String email) {
        return read(session -> session
                .createQuery("select count(u) from User u where lower(u.email) = :email", Long.class)
                .setParameter("email", normalize(email))
                .getSingleResult() > 0);
    }

    @Override
    public List<User> findAll() {
        return read(session -> session
                .createQuery("from User u order by lower(u.name), u.id", User.class)
                .list());
    }

    @Override
    public List<User> findByRole(Role role) {
        return read(session -> session
                .createQuery("from User u where u.role = :role order by lower(u.name), u.id", User.class)
                .setParameter("role", role)
                .list());
    }

    @Override
    public List<User> findActiveByRole(Role role) {
        return read(session -> session
                .createQuery("from User u where u.role = :role and u.active = true order by lower(u.name), u.id",
                        User.class)
                .setParameter("role", role)
                .list());
    }

    @Override
    public User save(User user) {
        return write(session -> persistOrMerge(session, user, user.getId()));
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
