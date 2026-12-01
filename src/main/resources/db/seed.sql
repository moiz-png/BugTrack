-- ============================================================================
-- BugTrack demo data. Run after schema.sql, on an empty database.
--
-- Mirrors the sample data of the UI's FakeBackend, so screens look the same
-- before and after the real database is connected.
--
-- DEMO ONLY: every account below has the password "password" (BCrypt hashes,
-- each with its own salt). Never load this file into a real deployment.
--
--   admin@bugtrack.dev   Admin / PM
--   dev@bugtrack.dev     Developer
--   bilal@bugtrack.dev   Developer
--   qa@bugtrack.dev      QA Tester
--   usman@bugtrack.dev   QA Tester
--
-- Dates are relative to the moment the script runs.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- Users
-- ---------------------------------------------------------------------------
INSERT INTO users (user_id, name, email, password_hash, role) VALUES
    (1, 'Ayesha Khan', 'admin@bugtrack.dev', '$2a$10$QiJ476ITA4pqpfQqEn2cK.rPIcFfPPEVMx2BwvWmYjbdoKEJVIxui', 'ADMIN'),
    (2, 'Ali Raza',    'dev@bugtrack.dev',   '$2a$10$1PE2TtGdV9Zhdx9iYNF2F.uQFrlgiF1985l0cysRrxn7k.s7eYnIy', 'DEVELOPER'),
    (3, 'Bilal Ahmed', 'bilal@bugtrack.dev', '$2a$10$lSTP4SDXeBKkKHGiUtULxONxNHsluS6fu7g2MpvRJFTutLsccXZZa', 'DEVELOPER'),
    (4, 'Hina Tariq',  'qa@bugtrack.dev',    '$2a$10$TS.oHEFtN369sTEGhoClsOEqN/PE2ZvtgTNvyKRsK5sqYv4aDJ9tW', 'QA_TESTER'),
    (5, 'Usman Ali',   'usman@bugtrack.dev', '$2a$10$8bK8bpDdGl0mphwExiCOU.DHSkKjTbcFrD8B.J4HSuiB/RLWmVx1a', 'QA_TESTER');

-- ---------------------------------------------------------------------------
-- Projects, modules and team members
-- ---------------------------------------------------------------------------
INSERT INTO projects (project_id, name, description, version, created_by) VALUES
    (1, 'BugTrack Desktop', 'The bug tracker itself (dogfooding).', '0.1.0', 1),
    (2, 'Campus Portal',    'Student enrollment and fee portal.',    '2.3.1', 1);

INSERT INTO modules (module_id, project_id, name) VALUES
    (1, 1, 'Login'),
    (2, 1, 'Bug Board'),
    (3, 1, 'Reports'),
    (4, 1, 'Notifications'),
    (5, 2, 'Enrollment'),
    (6, 2, 'Fees'),
    (7, 2, 'Timetable');

INSERT INTO project_members (project_id, user_id, project_role) VALUES
    (1, 1, 'Project manager'),
    (1, 2, 'Developer'),
    (1, 3, 'Developer'),
    (1, 4, 'QA tester'),
    (1, 5, 'QA tester'),
    (2, 1, 'Project manager'),
    (2, 2, 'Developer'),
    (2, 4, 'QA tester');

-- ---------------------------------------------------------------------------
-- Bugs: every lifecycle status except RESOLVED, which is transitional
-- (a resolved bug moves to QA_VERIFICATION automatically, FR-19).
-- created_at is "hours ago"; updated_at is a little later.
-- ---------------------------------------------------------------------------
INSERT INTO bugs (bug_id, project_id, module_id, reporter_id, assignee_id, title, description, steps,
                  expected, actual, environment, affected_version, severity, priority, status,
                  due_date, reopen_count, created_at, updated_at) VALUES
    (1, 1, 1, 4, NULL,
     'Login button stays disabled after a failed attempt',
     'Found while testing the Login module: login button stays disabled after a failed attempt.',
     '1. Open the Login module. 2. Enter a wrong password and press Login. 3. Try again.',
     'The button is enabled again so the user can retry.',
     'The button stays disabled until the app is restarted.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'MAJOR', 'HIGH', 'NEW',
     NULL, 0, TIMESTAMPADD(HOUR, -27, NOW()), TIMESTAMPADD(HOUR, -7, NOW())),

    (2, 1, 2, 4, 2,
     'Bug table does not refresh after assigning a bug',
     'Found while testing the Bug Board module: bug table does not refresh after assigning a bug.',
     '1. Open the Bug Board. 2. Assign a bug to a developer. 3. Look at the table.',
     'The row shows the new assignee immediately.',
     'The row keeps showing the old assignee until the screen is reopened.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'MINOR', 'MEDIUM', 'ASSIGNED',
     TIMESTAMPADD(DAY, 4, CURDATE()), 0, TIMESTAMPADD(HOUR, -75, NOW()), TIMESTAMPADD(HOUR, -55, NOW())),

    (3, 1, 3, 5, 3,
     'CSV export uses semicolons instead of commas',
     'Found while testing the Reports module: csv export uses semicolons instead of commas.',
     '1. Open Reports. 2. Export any report to CSV. 3. Open the file in a text editor.',
     'Values are separated by commas.',
     'Values are separated by semicolons.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'MINOR', 'LOW', 'IN_PROGRESS',
     TIMESTAMPADD(DAY, 7, CURDATE()), 0, TIMESTAMPADD(HOUR, -147, NOW()), TIMESTAMPADD(HOUR, -127, NOW())),

    (4, 1, 4, 4, 2,
     'Unread badge shows a negative number',
     'Found while testing the Notifications module: unread badge shows a negative number.',
     '1. Open Notifications. 2. Mark every notification as read twice.',
     'The badge shows 0 or is hidden.',
     'The badge shows -1.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'COSMETIC', 'LOW', 'QA_VERIFICATION',
     NULL, 0, TIMESTAMPADD(HOUR, -195, NOW()), TIMESTAMPADD(HOUR, -175, NOW())),

    (5, 1, 1, 5, 3,
     'Password field accepts more than 128 characters',
     'Found while testing the Login module: password field accepts more than 128 characters.',
     '1. Open the Login module. 2. Paste 200 characters into the password field.',
     'Input is limited to 128 characters.',
     'All 200 characters are accepted.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'MINOR', 'MEDIUM', 'CLOSED',
     NULL, 0, TIMESTAMPADD(HOUR, -363, NOW()), TIMESTAMPADD(HOUR, -343, NOW())),

    (6, 1, 2, 4, 2,
     'Pagination skips the last page of results',
     'Found while testing the Bug Board module: pagination skips the last page of results.',
     '1. Open the Bug Board. 2. Go to the last page of results.',
     'The last page shows the remaining bugs.',
     'The last page is missing.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'MAJOR', 'HIGH', 'REOPENED',
     TIMESTAMPADD(DAY, 2, CURDATE()), 1, TIMESTAMPADD(HOUR, -243, NOW()), TIMESTAMPADD(HOUR, -223, NOW())),

    (7, 2, 6, 4, 2,
     'Fee voucher shows the wrong due date',
     'Found while testing the Fees module: fee voucher shows the wrong due date.',
     '1. Open the Fees module. 2. Generate a fee voucher.',
     'The due date matches the fee schedule.',
     'The due date is one month too early.',
     'Windows 11, Java 17, 1920x1080', '2.3.1', 'CRITICAL', 'CRITICAL', 'IN_PROGRESS',
     TIMESTAMPADD(DAY, 1, CURDATE()), 0, TIMESTAMPADD(HOUR, -99, NOW()), TIMESTAMPADD(HOUR, -79, NOW())),

    (8, 2, 5, 5, 3,
     'Enrollment fails when a course has no section',
     'Found while testing the Enrollment module: enrollment fails when a course has no section.',
     '1. Open Enrollment. 2. Pick a course that has no section. 3. Press Enroll.',
     'A clear message explains that no section is available.',
     'The application throws an error and the page stays blank.',
     'Windows 11, Java 17, 1920x1080', '2.3.1', 'BLOCKER', 'CRITICAL', 'ASSIGNED',
     TIMESTAMPADD(DAY, 1, CURDATE()), 0, TIMESTAMPADD(HOUR, -51, NOW()), TIMESTAMPADD(HOUR, -31, NOW())),

    (9, 2, 7, 5, NULL,
     'Timetable clash warning appears twice',
     'Found while testing the Timetable module: timetable clash warning appears twice.',
     '1. Open Timetable. 2. Add two classes at the same time.',
     'One clash warning is shown.',
     'The same warning appears twice.',
     'Windows 11, Java 17, 1920x1080', '2.3.1', 'COSMETIC', 'LOW', 'REJECTED',
     NULL, 0, TIMESTAMPADD(HOUR, -291, NOW()), TIMESTAMPADD(HOUR, -271, NOW())),

    (10, 2, 6, 4, 3,
     'Late fee is added twice after payment',
     'Found while testing the Fees module: late fee is added twice after payment.',
     '1. Open Fees. 2. Pay an overdue voucher. 3. Open the statement.',
     'The late fee appears once.',
     'The late fee appears twice.',
     'Windows 11, Java 17, 1920x1080', '2.3.1', 'MAJOR', 'HIGH', 'QA_VERIFICATION',
     NULL, 0, TIMESTAMPADD(HOUR, -219, NOW()), TIMESTAMPADD(HOUR, -199, NOW())),

    (11, 2, 5, 5, NULL,
     'Course search ignores lowercase input',
     'Found while testing the Enrollment module: course search ignores lowercase input.',
     '1. Open Enrollment. 2. Search for "math" in lowercase.',
     'Courses whose names contain "Math" are listed.',
     'No results are shown.',
     'Windows 11, Java 17, 1920x1080', '2.3.1', 'MINOR', 'MEDIUM', 'NEW',
     NULL, 0, TIMESTAMPADD(HOUR, -3, NOW()), TIMESTAMPADD(HOUR, -2, NOW())),

    (12, 1, 3, 4, 2,
     'Average resolution time shows NaN with no data',
     'Found while testing the Reports module: average resolution time shows nan with no data.',
     '1. Open Reports. 2. Choose the quality summary for a project with no closed bugs.',
     'The average resolution time shows a dash.',
     'The average resolution time shows NaN.',
     'Windows 11, Java 17, 1920x1080', '0.1.0', 'MINOR', 'MEDIUM', 'CLOSED',
     NULL, 0, TIMESTAMPADD(HOUR, -483, NOW()), TIMESTAMPADD(HOUR, -463, NOW()));

-- ---------------------------------------------------------------------------
-- Resolutions: bugs that were fixed (4, 10 waiting for QA; 5, 12 closed; 6 fixed once, then reopened).
-- ---------------------------------------------------------------------------
INSERT INTO resolutions (bug_id, resolved_by, root_cause, fix_description, commit_ref, resolved_at) VALUES
    (4,  2, 'The counter was decremented on every click, even when already zero.',
            'Clamp the unread count at zero.', 'a1b2c3d', TIMESTAMPADD(HOUR, -180, NOW())),
    (5,  3, 'The password field had no maximum length.',
            'Limit the field to 128 characters.', 'b2c3d4e', TIMESTAMPADD(HOUR, -350, NOW())),
    (6,  2, 'Off-by-one in the page count.',
            'Use ceiling division when counting pages.', 'c3d4e5f', TIMESTAMPADD(HOUR, -230, NOW())),
    (10, 3, 'The late fee was added both on overdue and on payment.',
            'Add the late fee only when the voucher becomes overdue.', 'd4e5f6a', TIMESTAMPADD(HOUR, -205, NOW())),
    (12, 2, 'Division by zero when no bug was closed.',
            'Return an empty value when there are no closed bugs.', 'e5f6a7b', TIMESTAMPADD(HOUR, -470, NOW()));

-- ---------------------------------------------------------------------------
-- Comments (the second is a reply to the first)
-- ---------------------------------------------------------------------------
INSERT INTO comments (comment_id, bug_id, user_id, parent_id, body, created_at) VALUES
    (1, 2, 4, NULL, 'Assign any bug and look at the table: the row keeps showing the old assignee until you reopen the screen.',
        TIMESTAMPADD(HOUR, -74, NOW())),
    (2, 2, 2, 1,    '@Hina thanks, I can reproduce it. Looking into it today.',
        TIMESTAMPADD(HOUR, -70, NOW()));

-- ---------------------------------------------------------------------------
-- Activity log: assignments, and the reopen of bug 6 with its reason.
-- ---------------------------------------------------------------------------
INSERT INTO activity_log (bug_id, user_id, action, old_value, new_value, `timestamp`) VALUES
    (2, 1, 'ASSIGNED',       NULL,          'Ali Raza',   TIMESTAMPADD(HOUR, -72, NOW())),
    (3, 1, 'ASSIGNED',       NULL,          'Bilal Ahmed', TIMESTAMPADD(HOUR, -140, NOW())),
    (4, 1, 'ASSIGNED',       NULL,          'Ali Raza',   TIMESTAMPADD(HOUR, -190, NOW())),
    (4, 2, 'STATUS_CHANGED', 'RESOLVED',    'QA_VERIFICATION', TIMESTAMPADD(HOUR, -180, NOW())),
    (6, 1, 'ASSIGNED',       NULL,          'Ali Raza',   TIMESTAMPADD(HOUR, -240, NOW())),
    (6, 4, 'REOPENED',       'QA_VERIFICATION', 'REOPENED: the last page is still missing.', TIMESTAMPADD(HOUR, -223, NOW())),
    (7, 1, 'ASSIGNED',       NULL,          'Ali Raza',   TIMESTAMPADD(HOUR, -95, NOW())),
    (8, 1, 'ASSIGNED',       NULL,          'Bilal Ahmed', TIMESTAMPADD(HOUR, -45, NOW()));

-- ---------------------------------------------------------------------------
-- Notifications
-- ---------------------------------------------------------------------------
INSERT INTO notifications (user_id, bug_id, message, is_read, created_at) VALUES
    (2, 2,  'You have been assigned bug #2: Bug table does not refresh after assigning a bug', FALSE, TIMESTAMPADD(HOUR, -72, NOW())),
    (2, 6,  'Bug #6 was reopened: the last page is still missing.',                           FALSE, TIMESTAMPADD(HOUR, -223, NOW())),
    (4, 4,  'Bug #4 has a fix waiting for your verification.',                                FALSE, TIMESTAMPADD(HOUR, -180, NOW())),
    (1, 1,  'New bug #1 needs triage: Login button stays disabled after a failed attempt',    FALSE, TIMESTAMPADD(HOUR, -27, NOW())),
    (1, 11, 'New bug #11 needs triage: Course search ignores lowercase input',                FALSE, TIMESTAMPADD(HOUR, -3, NOW()));
