# BugTrack entity-relationship diagram

MySQL 8 (InnoDB): 10 tables and 19 foreign keys. This is the same model as section 5 of
[BugTrack-Phase1-Documentation.pdf](../BugTrack-Phase1-Documentation.pdf), written as text so it renders on
GitHub and changes show up in pull requests. The SQL is in
[`src/main/resources/db/schema.sql`](../../src/main/resources/db/schema.sql).

```mermaid
erDiagram
    users ||--o{ projects : "creates (created_by)"
    users ||--o{ project_members : "is member"
    projects ||--o{ project_members : "has members"
    projects ||--o{ modules : "has"
    projects ||--o{ bugs : "has"
    modules |o--o{ bugs : "optionally groups"
    users ||--o{ bugs : "reports (reporter_id)"
    users |o--o{ bugs : "is assigned (assignee_id)"
    bugs ||--o{ comments : "has"
    users ||--o{ comments : "writes"
    comments |o--o{ comments : "replies to (parent_id)"
    bugs ||--o{ attachments : "has"
    users ||--o{ attachments : "uploads"
    bugs ||--o{ resolutions : "fixed by"
    users ||--o{ resolutions : "resolves"
    bugs ||--o{ activity_log : "history"
    users ||--o{ activity_log : "acts"
    bugs ||--o{ notifications : "about"
    users ||--o{ notifications : "receives"

    users {
        bigint user_id PK
        varchar name
        varchar email UK
        varchar password_hash
        varchar role "ADMIN, DEVELOPER, QA_TESTER"
        boolean is_active
        datetime created_at
    }
    projects {
        bigint project_id PK
        varchar name
        varchar description
        varchar version
        bigint created_by FK
        datetime created_at
    }
    project_members {
        bigint project_id PK, FK
        bigint user_id PK, FK
        varchar project_role
    }
    modules {
        bigint module_id PK
        bigint project_id FK
        varchar name
    }
    bugs {
        bigint bug_id PK
        bigint project_id FK
        bigint module_id FK "nullable"
        bigint reporter_id FK
        bigint assignee_id FK "nullable"
        varchar title
        varchar description
        varchar steps
        varchar expected
        varchar actual
        varchar environment
        varchar affected_version
        varchar severity "COSMETIC to BLOCKER"
        varchar priority "LOW to CRITICAL"
        varchar status "8 lifecycle states"
        date due_date
        int reopen_count
        datetime created_at
        datetime updated_at
    }
    resolutions {
        bigint resolution_id PK
        bigint bug_id FK
        bigint resolved_by FK
        varchar root_cause
        varchar fix_description
        varchar commit_ref
        datetime resolved_at
    }
    comments {
        bigint comment_id PK
        bigint bug_id FK
        bigint user_id FK
        bigint parent_id FK "nullable"
        varchar body
        datetime created_at
    }
    attachments {
        bigint attachment_id PK
        bigint bug_id FK
        bigint uploaded_by FK
        varchar file_path
        varchar file_type
        datetime uploaded_at
    }
    activity_log {
        bigint log_id PK
        bigint bug_id FK
        bigint user_id FK
        varchar action
        varchar old_value
        varchar new_value
        datetime timestamp
    }
    notifications {
        bigint notification_id PK
        bigint user_id FK
        bigint bug_id FK
        varchar message
        boolean is_read
        datetime created_at
    }
```

## Indexes

Primary keys, unique keys and foreign keys are indexed by InnoDB. The extra indexes serve the search,
filter and dashboard queries (NFR-07):

| Index | Columns | Used by |
|---|---|---|
| `idx_bugs_project_status` | `bugs(project_id, status)` | bug list filter, dashboards, reports |
| `idx_bugs_assignee` | `bugs(assignee_id)` | a developer's work list |
| `idx_bugs_module` | `bugs(module_id)` | defects per module report |
| `idx_bugs_created_at` | `bugs(created_at)` | sorting and date filters |
| `idx_activity_log_bug` | `activity_log(bug_id)` | a bug's history tab |
| `idx_notifications_user_read` | `notifications(user_id, is_read)` | the unread-notification badge |

## Delete rules

- Everything that belongs to a bug (comments, attachments, resolutions, history, notifications) is deleted with
  the bug (`ON DELETE CASCADE`). A project's modules and member rows go with the project.
- A module that is deleted leaves its bugs in place with `module_id = NULL`.
- Users, and projects that still have bugs, cannot be deleted. Users are deactivated instead (`is_active`).

## Design notes

- Enum columns hold the Java constant name. `CHECK` constraints keep the allowed values in step with the enums
  in `com.bugtrack.domain`.
- Saved searches, user settings and report snapshots are serialized files, not tables.
- Reopen reasons are stored as `activity_log` rows.
- `bugs.updated_at` is also maintained by MySQL (`ON UPDATE CURRENT_TIMESTAMP`), so JDBC bulk updates that bypass
  Hibernate keep it accurate.
