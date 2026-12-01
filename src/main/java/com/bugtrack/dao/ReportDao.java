package com.bugtrack.dao;

import com.bugtrack.domain.BugStatus;
import com.bugtrack.domain.Priority;
import java.util.List;

/**
 * The aggregate queries behind the five reports (FR-32). They count in SQL instead of loading bugs, so reports
 * stay fast with 10,000 bugs (NFR-07).
 *
 * <p>Every method takes a {@link ReportFilter}. The service layer uses it to give developers only their own work
 * and QA testers only the bugs they reported.</p>
 */
public interface ReportDao {

    /**
     * Report 1: how many bugs are in each status.
     *
     * @param filter which bugs to count
     * @return one row for every status in lifecycle order, including statuses with no bugs
     */
    List<StatusCount> bugsByStatus(ReportFilter filter);

    /**
     * Report 2: how many open bugs (not closed or rejected) have each priority.
     *
     * @param filter which bugs to count
     * @return one row for every priority from Low to Critical, including priorities with no bugs
     */
    List<PriorityCount> openBugsByPriority(ReportFilter filter);

    /**
     * Report 3: each developer's workload.
     *
     * @param filter which bugs to count
     * @return one row per developer who has at least one matching bug, busiest first
     */
    List<DeveloperWorkload> developerWorkload(ReportFilter filter);

    /**
     * Report 4: how many defects each module has.
     *
     * @param filter which bugs to count
     * @return one row per project module (and one per project for bugs without a module), most defects first
     */
    List<ModuleDefects> defectsPerModule(ReportFilter filter);

    /**
     * Report 5: overall quality figures.
     *
     * @param filter which bugs to count
     * @return the summary; all counts are zero when nothing matches
     */
    QualitySummary qualitySummary(ReportFilter filter);

    /**
     * Which bugs a report covers. Every field is optional: {@code null} means "any".
     *
     * @param projectId  only bugs in this project
     * @param assigneeId only bugs assigned to this developer
     * @param reporterId only bugs reported by this user
     */
    record ReportFilter(Long projectId, Long assigneeId, Long reporterId) {

        /**
         * Returns a filter that matches every bug.
         *
         * @return the filter
         */
        public static ReportFilter all() {
            return new ReportFilter(null, null, null);
        }

        /**
         * Returns a filter for one project.
         *
         * @param projectId the project's id
         * @return the filter
         */
        public static ReportFilter forProject(long projectId) {
            return new ReportFilter(projectId, null, null);
        }

        /**
         * Returns a filter for the bugs assigned to one developer.
         *
         * @param developerId the developer's id
         * @return the filter
         */
        public static ReportFilter assignedTo(long developerId) {
            return new ReportFilter(null, developerId, null);
        }

        /**
         * Returns a filter for the bugs reported by one user.
         *
         * @param reporterId the reporter's id
         * @return the filter
         */
        public static ReportFilter reportedBy(long reporterId) {
            return new ReportFilter(null, null, reporterId);
        }
    }

    /**
     * A row of report 1.
     *
     * @param status the status
     * @param count  the number of bugs in it
     */
    record StatusCount(BugStatus status, long count) {
    }

    /**
     * A row of report 2.
     *
     * @param priority the priority
     * @param count    the number of open bugs with it
     */
    record PriorityCount(Priority priority, long count) {
    }

    /**
     * A row of report 3.
     *
     * @param developerId the developer's id
     * @param name        the developer's name
     * @param openBugs    bugs still being worked on
     * @param closedBugs  bugs closed after QA verification
     * @param overdue     open bugs whose due date has passed
     */
    record DeveloperWorkload(long developerId, String name, long openBugs, long closedBugs, long overdue) {
    }

    /**
     * A row of report 4.
     *
     * @param projectName the project's name
     * @param moduleName  the module's name, or {@code null} for bugs filed without a module
     * @param totalBugs   all bugs in the module
     * @param openBugs    bugs in it that are not closed or rejected
     */
    record ModuleDefects(String projectName, String moduleName, long totalBugs, long openBugs) {
    }

    /**
     * Report 5.
     *
     * @param totalBugs              all matching bugs
     * @param closedBugs             bugs that were verified and closed
     * @param reopenedBugs           bugs that QA reopened at least once
     * @param averageResolutionHours the average time from reporting to the final fix of closed bugs, in hours, or
     *                               {@code null} if no closed bug has a recorded fix
     */
    record QualitySummary(long totalBugs, long closedBugs, long reopenedBugs, Double averageResolutionHours) {

        /**
         * Returns the share of bugs that were reopened.
         *
         * @return {@code reopenedBugs / totalBugs} between 0 and 1, or 0 when there are no bugs
         */
        public double reopenRate() {
            return totalBugs == 0 ? 0.0 : (double) reopenedBugs / totalBugs;
        }
    }
}
