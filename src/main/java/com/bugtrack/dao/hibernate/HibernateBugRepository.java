package com.bugtrack.dao.hibernate;

import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.BugSearchCriteria;
import com.bugtrack.dao.Page;
import com.bugtrack.dao.PageRequest;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import com.bugtrack.domain.Severity;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.query.Query;

/**
 * {@link BugRepository} on Hibernate.
 *
 * <p>Every value reaches the database through a named query parameter, never by string concatenation (NFR-02).
 * Only fixed, code-generated fragments (column names, sort order) are joined into the query text.</p>
 */
public class HibernateBugRepository extends HibernateRepositorySupport implements BugRepository {

    /** Loads the to-one associations that every screen needs, in one query. */
    private static final String SELECT_BUG = "select b from Bug b"
            + " join fetch b.project"
            + " left join fetch b.module"
            + " join fetch b.reporter"
            + " left join fetch b.assignee";

    private static final Pattern BUG_NUMBER = Pattern.compile("#?(\\d{1,18})");
    private static final char LIKE_ESCAPE = '!';
    private static final List<BugStatus> CLOSED_STATUSES = List.of(BugStatus.CLOSED, BugStatus.REJECTED);

    /**
     * Creates the repository.
     *
     * @param sessionFactory the factory to open sessions from
     */
    public HibernateBugRepository(SessionFactory sessionFactory) {
        super(sessionFactory);
    }

    @Override
    public Optional<Bug> findById(long id) {
        return read(session -> session
                .createQuery(SELECT_BUG + " where b.id = :id", Bug.class)
                .setParameter("id", id)
                .uniqueResultOptional());
    }

    @Override
    public Page<Bug> search(BugSearchCriteria criteria, PageRequest request) {
        return read(session -> {
            Filter filter = Filter.of(criteria);
            long total = filter.bind(session.createQuery("select count(b) from Bug b" + filter.where, Long.class))
                    .getSingleResult();
            List<Bug> items = List.of();
            if (total > 0) {
                items = filter.bind(session.createQuery(SELECT_BUG + filter.where + orderBy(criteria), Bug.class))
                        .setFirstResult(request.offset())
                        .setMaxResults(request.size())
                        .list();
            }
            return new Page<>(items, total, request.page(), request.size());
        });
    }

    @Override
    public List<Bug> find(BugSearchCriteria criteria) {
        return read(session -> {
            Filter filter = Filter.of(criteria);
            return filter.bind(session.createQuery(SELECT_BUG + filter.where + orderBy(criteria), Bug.class)).list();
        });
    }

    @Override
    public long count(BugSearchCriteria criteria) {
        return read(session -> {
            Filter filter = Filter.of(criteria);
            return filter.bind(session.createQuery("select count(b) from Bug b" + filter.where, Long.class))
                    .getSingleResult();
        });
    }

    @Override
    public List<Bug> findOpenByProject(long projectId) {
        return find(BugSearchCriteria.builder().projectId(projectId).openOnly(true).build());
    }

    @Override
    public Bug save(Bug bug) {
        return write(session -> {
            Bug saved = persistOrMerge(session, bug, bug.getId());
            // a merged bug comes back with lazy proxies; load them now, while the session is open
            Hibernate.initialize(saved.getProject());
            Hibernate.initialize(saved.getModule());
            Hibernate.initialize(saved.getReporter());
            Hibernate.initialize(saved.getAssignee());
            return saved;
        });
    }

    @Override
    public void delete(Bug bug) {
        write(session -> {
            Bug managed = session.find(Bug.class, bug.getId());
            if (managed != null) {
                session.remove(managed);
            }
            return null;
        });
    }

    /** The WHERE clause and parameter values for one set of criteria. */
    private static final class Filter {
        private final String where;
        private final Map<String, Object> parameters;

        private Filter(String where, Map<String, Object> parameters) {
            this.where = where;
            this.parameters = parameters;
        }

        static Filter of(BugSearchCriteria c) {
            List<String> conditions = new ArrayList<>();
            Map<String, Object> parameters = new LinkedHashMap<>();

            if (c.text() != null) {
                String like = "%" + escapeLike(c.text().toLowerCase(Locale.ROOT)) + "%";
                String textMatch = "lower(b.title) like :text escape '" + LIKE_ESCAPE + "'"
                        + " or lower(b.description) like :text escape '" + LIKE_ESCAPE + "'";
                var number = BUG_NUMBER.matcher(c.text());
                if (number.matches()) {
                    textMatch = "b.id = :textId or " + textMatch;
                    parameters.put("textId", Long.parseLong(number.group(1)));
                }
                conditions.add("(" + textMatch + ")");
                parameters.put("text", like);
            }
            if (c.projectId() != null) {
                conditions.add("b.project.id = :projectId");
                parameters.put("projectId", c.projectId());
            }
            if (c.moduleId() != null) {
                conditions.add("b.module.id = :moduleId");
                parameters.put("moduleId", c.moduleId());
            }
            if (c.moduleName() != null) {
                conditions.add("lower(b.module.name) = :moduleName");
                parameters.put("moduleName", c.moduleName().toLowerCase(Locale.ROOT));
            }
            if (c.status() != null) {
                conditions.add("b.status = :status");
                parameters.put("status", c.status());
            }
            if (c.priority() != null) {
                conditions.add("b.priority = :priority");
                parameters.put("priority", c.priority());
            }
            if (c.severity() != null) {
                conditions.add("b.severity = :severity");
                parameters.put("severity", c.severity());
            }
            if (c.assigneeId() != null) {
                conditions.add("b.assignee.id = :assigneeId");
                parameters.put("assigneeId", c.assigneeId());
            }
            if (c.reporterId() != null) {
                conditions.add("b.reporter.id = :reporterId");
                parameters.put("reporterId", c.reporterId());
            }
            if (c.createdFrom() != null) {
                conditions.add("b.createdAt >= :createdFrom");
                parameters.put("createdFrom", c.createdFrom().atStartOfDay());
            }
            if (c.createdTo() != null) {
                LocalDate dayAfter = c.createdTo().plusDays(1);
                conditions.add("b.createdAt < :createdBefore");
                parameters.put("createdBefore", dayAfter.atStartOfDay());
            }
            if (c.openOnly()) {
                conditions.add("b.status not in (:closedStatuses)");
                parameters.put("closedStatuses", CLOSED_STATUSES);
            }
            String where = conditions.isEmpty() ? "" : " where " + String.join(" and ", conditions);
            return new Filter(where, parameters);
        }

        <R> Query<R> bind(Query<R> query) {
            parameters.forEach(query::setParameter);
            return query;
        }
    }

    private static String escapeLike(String text) {
        return text.replace("" + LIKE_ESCAPE, "" + LIKE_ESCAPE + LIKE_ESCAPE)
                .replace("%", LIKE_ESCAPE + "%")
                .replace("_", LIKE_ESCAPE + "_");
    }

    /** Builds the ORDER BY from the fixed sort fields; no caller-supplied text is ever included. */
    private static String orderBy(BugSearchCriteria c) {
        String direction = c.ascending() ? "asc" : "desc";
        String expression = switch (c.sortField()) {
            case CREATED_AT -> "b.createdAt";
            case UPDATED_AT -> "b.updatedAt";
            case TITLE -> "lower(b.title)";
            case PRIORITY -> byOrdinal("b.priority", Priority.values());
            case SEVERITY -> byOrdinal("b.severity", Severity.values());
            case STATUS -> byOrdinal("b.status", BugStatus.values());
        };
        return " order by " + expression + " " + direction + ", b.id " + direction;
    }

    /** Orders an enum column by declaration order instead of alphabetically (it is stored as text). */
    private static <E extends Enum<E>> String byOrdinal(String path, E[] values) {
        StringBuilder sql = new StringBuilder("case ").append(path);
        for (E value : values) {
            sql.append(" when ").append(value.getDeclaringClass().getName()).append('.').append(value.name())
                    .append(" then ").append(value.ordinal());
        }
        return sql.append(" end").toString();
    }
}
