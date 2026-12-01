package com.bugtrack.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A reported defect. The bug is the hub of the domain model: comments, attachments, resolutions, history
 * entries and notifications all belong to one bug (FR-09 to FR-24).
 *
 * <p>Only the {@link #getStatus() status} is stored. The State-pattern object that decides which moves are
 * legal is rebuilt from it in {@code com.bugtrack.workflow}, so it is deliberately not a field here yet.</p>
 */
@Entity
@Table(name = "bugs", indexes = {
        @Index(name = "idx_bugs_project_status", columnList = "project_id, status"),
        @Index(name = "idx_bugs_assignee", columnList = "assignee_id"),
        @Index(name = "idx_bugs_module", columnList = "module_id"),
        @Index(name = "idx_bugs_created_at", columnList = "created_at")
})
public class Bug {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "bug_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "module_id")
    private Module module;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private User assignee;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 4000)
    private String description;

    @Column(name = "steps", nullable = false, length = 4000)
    private String stepsToReproduce;

    @Column(name = "expected", length = 1000)
    private String expectedResult;

    @Column(name = "actual", length = 1000)
    private String actualResult;

    @Column(length = 200)
    private String environment;

    @Column(name = "affected_version", length = 50)
    private String affectedVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BugStatus status = BugStatus.NEW;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "reopen_count", nullable = false)
    private int reopenCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "bug", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Comment> comments = new ArrayList<>();

    @OneToMany(mappedBy = "bug", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Attachment> attachments = new ArrayList<>();

    @OneToMany(mappedBy = "bug", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Resolution> resolutions = new ArrayList<>();

    /** Required by JPA. */
    protected Bug() {
    }

    /**
     * Creates a new bug in status {@link BugStatus#NEW} with priority {@link Priority#MEDIUM}.
     *
     * @param project          the project the bug belongs to
     * @param reporter         the user who reports it
     * @param title            a short summary
     * @param description      what is wrong
     * @param stepsToReproduce how to trigger it
     * @param severity         how badly it affects the software
     */
    public Bug(Project project, User reporter, String title, String description,
               String stepsToReproduce, Severity severity) {
        this.project = project;
        this.reporter = reporter;
        this.title = title;
        this.description = description;
        this.stepsToReproduce = stepsToReproduce;
        this.severity = severity;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * Adds a comment to this bug.
     *
     * @param comment the comment to add
     */
    public void addComment(Comment comment) {
        comment.setBug(this);
        comments.add(comment);
    }

    /**
     * Adds an attachment to this bug (FR-13).
     *
     * @param attachment the attachment to add
     */
    public void addAttachment(Attachment attachment) {
        attachment.setBug(this);
        attachments.add(attachment);
    }

    /**
     * Adds a developer's fix to this bug (FR-19).
     *
     * @param resolution the resolution to add
     */
    public void addResolution(Resolution resolution) {
        resolution.setBug(this);
        resolutions.add(resolution);
    }

    /** @return the database id, or {@code null} before the bug is saved */
    public Long getId() {
        return id;
    }

    /** @return the project the bug belongs to */
    public Project getProject() {
        return project;
    }

    /** @param project the new project */
    public void setProject(Project project) {
        this.project = project;
    }

    /** @return the module the bug was filed against, or {@code null} */
    public Module getModule() {
        return module;
    }

    /** @param module the module, or {@code null} */
    public void setModule(Module module) {
        this.module = module;
    }

    /** @return the user who reported the bug */
    public User getReporter() {
        return reporter;
    }

    /** @return the developer the bug is assigned to, or {@code null} while unassigned */
    public User getAssignee() {
        return assignee;
    }

    /** @param assignee the developer, or {@code null} */
    public void setAssignee(User assignee) {
        this.assignee = assignee;
    }

    /** @return the short summary */
    public String getTitle() {
        return title;
    }

    /** @param title the new summary */
    public void setTitle(String title) {
        this.title = title;
    }

    /** @return what is wrong */
    public String getDescription() {
        return description;
    }

    /** @param description the new description */
    public void setDescription(String description) {
        this.description = description;
    }

    /** @return how to trigger the bug */
    public String getStepsToReproduce() {
        return stepsToReproduce;
    }

    /** @param stepsToReproduce the new steps */
    public void setStepsToReproduce(String stepsToReproduce) {
        this.stepsToReproduce = stepsToReproduce;
    }

    /** @return what should have happened */
    public String getExpectedResult() {
        return expectedResult;
    }

    /** @param expectedResult the expected result */
    public void setExpectedResult(String expectedResult) {
        this.expectedResult = expectedResult;
    }

    /** @return what actually happened */
    public String getActualResult() {
        return actualResult;
    }

    /** @param actualResult the actual result */
    public void setActualResult(String actualResult) {
        this.actualResult = actualResult;
    }

    /** @return the environment the bug was seen in, e.g. "Windows 11, Java 17" */
    public String getEnvironment() {
        return environment;
    }

    /** @param environment the environment */
    public void setEnvironment(String environment) {
        this.environment = environment;
    }

    /** @return the software version the bug was found in */
    public String getAffectedVersion() {
        return affectedVersion;
    }

    /** @param affectedVersion the affected version */
    public void setAffectedVersion(String affectedVersion) {
        this.affectedVersion = affectedVersion;
    }

    /** @return how badly the bug affects the software */
    public Severity getSeverity() {
        return severity;
    }

    /** @param severity the new severity */
    public void setSeverity(Severity severity) {
        this.severity = severity;
    }

    /** @return how urgently the bug should be fixed */
    public Priority getPriority() {
        return priority;
    }

    /** @param priority the new priority */
    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    /** @return the current lifecycle status */
    public BugStatus getStatus() {
        return status;
    }

    /**
     * Sets the stored status. Business rules about legal moves live in the workflow layer, not here.
     *
     * @param status the new status
     */
    public void setStatus(BugStatus status) {
        this.status = status;
    }

    /** @return the date the fix is due, or {@code null} */
    public LocalDate getDueDate() {
        return dueDate;
    }

    /** @param dueDate the due date, or {@code null} */
    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    /** @return how many times QA has reopened this bug (FR-24) */
    public int getReopenCount() {
        return reopenCount;
    }

    /** @param reopenCount the new reopen count */
    public void setReopenCount(int reopenCount) {
        this.reopenCount = reopenCount;
    }

    /** @return when the bug was reported */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** @return when the bug was last changed */
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /** @return the comments on this bug */
    public List<Comment> getComments() {
        return comments;
    }

    /** @return the files attached to this bug */
    public List<Attachment> getAttachments() {
        return attachments;
    }

    /** @return the fixes submitted for this bug, oldest first */
    public List<Resolution> getResolutions() {
        return resolutions;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Bug other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Bug{id=" + id + ", title=" + title + ", status=" + status + '}';
    }
}
