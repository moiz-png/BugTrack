-- ============================================================================
-- BugTrack database schema (MySQL 8, InnoDB, utf8mb4)
--
-- Source of truth: the ER diagram in docs/BugTrack-Phase1-Documentation.pdf
-- (10 tables, 19 foreign keys). Table and column names match the JPA
-- annotations in com.bugtrack.domain, so Hibernate can validate against it.
--
-- Usage (from the project root):
--   mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS bugtrack CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
--   mysql -u root -p bugtrack < src/main/resources/db/schema.sql
--   mysql -u root -p bugtrack < src/main/resources/db/seed.sql      (optional demo data)
--
-- To start over, drop and recreate the database. This script never drops tables.
--
-- Enum columns store the Java enum constant name (Hibernate EnumType.STRING);
-- CHECK constraints keep the allowed values in sync with the enums.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- users: everyone who can log in. Only the BCrypt hash of a password is stored.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id        BIGINT       NOT NULL AUTO_INCREMENT,
    name           VARCHAR(100) NOT NULL,
    email          VARCHAR(150) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'DEVELOPER', 'QA_TESTER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- projects
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS projects (
    project_id   BIGINT        NOT NULL AUTO_INCREMENT,
    name         VARCHAR(150)  NOT NULL,
    description  VARCHAR(1000),
    version      VARCHAR(50),
    created_by   BIGINT        NOT NULL,
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (project_id),
    CONSTRAINT fk_projects_created_by FOREIGN KEY (created_by) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- project_members: which users work on which project (many-to-many).
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS project_members (
    project_id    BIGINT      NOT NULL,
    user_id       BIGINT      NOT NULL,
    project_role  VARCHAR(50),
    PRIMARY KEY (project_id, user_id),
    CONSTRAINT fk_project_members_project FOREIGN KEY (project_id) REFERENCES projects (project_id) ON DELETE CASCADE,
    CONSTRAINT fk_project_members_user    FOREIGN KEY (user_id)    REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- modules: components of a project, such as "Login" or "Reports".
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS modules (
    module_id   BIGINT       NOT NULL AUTO_INCREMENT,
    project_id  BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    PRIMARY KEY (module_id),
    CONSTRAINT fk_modules_project FOREIGN KEY (project_id) REFERENCES projects (project_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- bugs: the hub of the model. updated_at is also maintained by MySQL so that
-- JDBC bulk updates (which bypass Hibernate) keep it accurate.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS bugs (
    bug_id            BIGINT        NOT NULL AUTO_INCREMENT,
    project_id        BIGINT        NOT NULL,
    module_id         BIGINT        NULL,
    reporter_id       BIGINT        NOT NULL,
    assignee_id       BIGINT        NULL,
    title             VARCHAR(200)  NOT NULL,
    description       VARCHAR(4000) NOT NULL,
    steps             VARCHAR(4000) NOT NULL,
    expected          VARCHAR(1000),
    actual            VARCHAR(1000),
    environment       VARCHAR(200),
    affected_version  VARCHAR(50),
    severity          VARCHAR(20)   NOT NULL,
    priority          VARCHAR(20)   NOT NULL DEFAULT 'MEDIUM',
    status            VARCHAR(20)   NOT NULL DEFAULT 'NEW',
    due_date          DATE          NULL,
    reopen_count      INT           NOT NULL DEFAULT 0,
    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (bug_id),
    CONSTRAINT fk_bugs_project  FOREIGN KEY (project_id)  REFERENCES projects (project_id),
    CONSTRAINT fk_bugs_module   FOREIGN KEY (module_id)   REFERENCES modules (module_id) ON DELETE SET NULL,
    CONSTRAINT fk_bugs_reporter FOREIGN KEY (reporter_id) REFERENCES users (user_id),
    CONSTRAINT fk_bugs_assignee FOREIGN KEY (assignee_id) REFERENCES users (user_id),
    CONSTRAINT ck_bugs_severity CHECK (severity IN ('COSMETIC', 'MINOR', 'MAJOR', 'CRITICAL', 'BLOCKER')),
    CONSTRAINT ck_bugs_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT ck_bugs_status CHECK (status IN ('NEW', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED',
                                                'QA_VERIFICATION', 'CLOSED', 'REOPENED', 'REJECTED')),
    CONSTRAINT ck_bugs_reopen_count CHECK (reopen_count >= 0),
    -- NFR-07: searches, filtered lists and dashboards under 1 s at 10,000 bugs
    INDEX idx_bugs_project_status (project_id, status),
    INDEX idx_bugs_assignee (assignee_id),
    INDEX idx_bugs_module (module_id),
    INDEX idx_bugs_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- resolutions: the fix a developer submits. A reopened bug can get several.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS resolutions (
    resolution_id    BIGINT        NOT NULL AUTO_INCREMENT,
    bug_id           BIGINT        NOT NULL,
    resolved_by      BIGINT        NOT NULL,
    root_cause       VARCHAR(2000) NOT NULL,
    fix_description  VARCHAR(2000) NOT NULL,
    commit_ref       VARCHAR(100),
    resolved_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (resolution_id),
    CONSTRAINT fk_resolutions_bug         FOREIGN KEY (bug_id)      REFERENCES bugs (bug_id) ON DELETE CASCADE,
    CONSTRAINT fk_resolutions_resolved_by FOREIGN KEY (resolved_by) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- comments: parent_id is set when a comment replies to another comment.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS comments (
    comment_id  BIGINT        NOT NULL AUTO_INCREMENT,
    bug_id      BIGINT        NOT NULL,
    user_id     BIGINT        NOT NULL,
    parent_id   BIGINT        NULL,
    body        VARCHAR(2000) NOT NULL,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (comment_id),
    CONSTRAINT fk_comments_bug    FOREIGN KEY (bug_id)    REFERENCES bugs (bug_id) ON DELETE CASCADE,
    CONSTRAINT fk_comments_user   FOREIGN KEY (user_id)   REFERENCES users (user_id),
    CONSTRAINT fk_comments_parent FOREIGN KEY (parent_id) REFERENCES comments (comment_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- attachments: only the path is stored; the file itself lives on disk.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS attachments (
    attachment_id  BIGINT       NOT NULL AUTO_INCREMENT,
    bug_id         BIGINT       NOT NULL,
    uploaded_by    BIGINT       NOT NULL,
    file_path      VARCHAR(500) NOT NULL,
    file_type      VARCHAR(100),
    uploaded_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (attachment_id),
    CONSTRAINT fk_attachments_bug         FOREIGN KEY (bug_id)      REFERENCES bugs (bug_id) ON DELETE CASCADE,
    CONSTRAINT fk_attachments_uploaded_by FOREIGN KEY (uploaded_by) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- activity_log: append-only history of every change to a bug (FR-28).
-- Reopen reasons are stored here too.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS activity_log (
    log_id       BIGINT        NOT NULL AUTO_INCREMENT,
    bug_id       BIGINT        NOT NULL,
    user_id      BIGINT        NOT NULL,
    action       VARCHAR(100)  NOT NULL,
    old_value    VARCHAR(1000),
    new_value    VARCHAR(1000),
    `timestamp`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (log_id),
    CONSTRAINT fk_activity_log_bug  FOREIGN KEY (bug_id)  REFERENCES bugs (bug_id) ON DELETE CASCADE,
    CONSTRAINT fk_activity_log_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    INDEX idx_activity_log_bug (bug_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- notifications: in-app messages for a user about a bug.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notifications (
    notification_id  BIGINT       NOT NULL AUTO_INCREMENT,
    user_id          BIGINT       NOT NULL,
    bug_id           BIGINT       NOT NULL,
    message          VARCHAR(500) NOT NULL,
    is_read          BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notification_id),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_notifications_bug  FOREIGN KEY (bug_id)  REFERENCES bugs (bug_id) ON DELETE CASCADE,
    INDEX idx_notifications_user_read (user_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
