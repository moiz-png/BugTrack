# BugTrack

**Bug Tracking and Issue Management System**: a JavaFX desktop application for reporting, assigning, resolving and QA-verifying software defects.

Course project for *Software Construction and Development (SCD)*, FAST NUCES Lahore, by Team 12.
The full proposal is in [docs/BugTrack-Proposal.pdf](docs/BugTrack-Proposal.pdf). The Phase 1 design (requirements and UML diagrams) is in [docs/BugTrack-Phase1-Documentation.pdf](docs/BugTrack-Phase1-Documentation.pdf).

## Tech stack

| Concern | Technology |
|---|---|
| Language | Java 17 |
| UI | JavaFX 21 (FXML + CSS) |
| Database | MySQL 8 |
| Persistence | Hibernate 6 (entity mapping) + JDBC `PreparedStatement` (transactions, bulk updates, reports) |
| Connection pool | HikariCP |
| Build | Maven |
| Testing | JUnit 5, Mockito, JaCoCo |
| Security | jBCrypt |
| Reporting | OpenPDF, OpenCSV |

## Architecture

Strict layers, each depending only on the one below it through interfaces:

```
Presentation (JavaFX controllers, FXML)
      ↓
Service (business rules, workflow, permissions)
      ↓
Data Access (Hibernate repositories + JDBC DAOs)
      ↓
MySQL 8
```

The domain model (`User`, `Project`, `Bug`, `Comment`, ...) is shared by all layers.

## Bug lifecycle

`New → Assigned → In Progress → Resolved → QA Verification → Closed`

A bug that fails QA verification is **Reopened** and goes back to the developer. An admin can mark an invalid report **Rejected / Duplicate**.

## Project structure

```
BugTrack/
├── config/
│   └── db.example.properties   copy to db.properties (ignored by Git) and add your DB password
├── docs/
│   ├── BugTrack-Proposal.pdf
│   ├── BugTrack-Phase1-Documentation.pdf   FRs, NFRs, use case, class, ER and package diagrams
│   ├── WORK_PLAN.md            who does what
│   ├── FRONTEND.md             how the UI connects to the backend
│   └── diagrams/               ER diagram, class diagram, wireframes
└── src/
    ├── main/
    │   ├── java/com/bugtrack/
    │   │   ├── ui/             Moiz   JavaFX app, controllers, UiBackend + FakeBackend
    │   │   ├── domain/         Arham  JPA entities and enums
    │   │   ├── infra/          Arham  HibernateUtil, ConnectionManager (Singleton)
    │   │   ├── dao/            Arham  repository/DAO interfaces
    │   │   │   ├── hibernate/  Arham  Hibernate repositories (CRUD)
    │   │   │   └── jdbc/       Arham  JDBC DAOs (transactions, batch, report queries)
    │   │   ├── report/         Arham  ReportService
    │   │   │   └── export/     Arham  PDF/CSV exporters (Strategy)
    │   │   ├── snapshot/       Arham  serialization: snapshots, user settings
    │   │   ├── service/        Ahsan  service interfaces
    │   │   │   └── impl/       Ahsan  service implementations
    │   │   ├── security/       Ahsan  BCrypt, session, permission checks
    │   │   ├── workflow/       Ahsan  bug lifecycle (State)
    │   │   ├── event/          Ahsan  notifications, activity log (Observer)
    │   │   ├── factory/        Ahsan  BugFactory, UserFactory (Factory)
    │   │   ├── command/        Ahsan  undo last edit (Command, optional)
    │   │   └── exception/      shared application exceptions
    │   └── resources/
    │       ├── com/bugtrack/ui/view/   FXML screens
    │       ├── com/bugtrack/ui/css/    themes
    │       └── db/                     schema.sql, seed data
    └── test/
        ├── java/com/bugtrack/  JUnit 5 + Mockito tests, same packages as main
        └── resources/
```

Each Java package has a `package-info.java` describing what belongs in it.

## Getting started

**Requirements:** JDK 17 or newer. Maven itself is not needed: the Maven Wrapper (`mvnw`) downloads it on first use.

```bash
./mvnw clean verify     # compile, run tests, build target/bugtrack-<version>.jar
./mvnw javafx:run       # start the app (real database if config/db.properties exists, else sample data)
java -jar target/bugtrack-0.1.0-SNAPSHOT.jar   # run the packaged JAR
```

On Windows use `mvnw.cmd` instead of `./mvnw`. The JaCoCo coverage report is written to `target/site/jacoco/index.html` after `verify`.

### Database

The app needs MySQL 8. The scripts are in `src/main/resources/db/` and match the
[ER diagram](docs/diagrams/er-diagram.md).

```bash
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS bugtrack CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
mysql -u root -p bugtrack < src/main/resources/db/schema.sql
mysql -u root -p bugtrack < src/main/resources/db/seed.sql    # optional demo data
```

`seed.sql` creates the same demo accounts as the UI's `FakeBackend` (`admin@bugtrack.dev`, `dev@bugtrack.dev`,
`qa@bugtrack.dev`, password `password`). It is for development only. To start over, drop and recreate the database.

Then copy `config/db.example.properties` to `config/db.properties` and put in your own MySQL user and password.
`db.properties` is ignored by Git, so your password is never committed. When this file exists and MySQL is
reachable, the app runs on the real database; otherwise it starts with sample data and says why on the console.
Use `-Dbugtrack.backend=service` to insist on the database, or `-Dbugtrack.backend=fake` to use the sample data. To keep the file somewhere else, set the
system property `-Dbugtrack.db.config=<path>` or the environment variable `BUGTRACK_DB_CONFIG`. Any setting that
starts with `hibernate.` in the file (for example `hibernate.show_sql=true`) is passed on to Hibernate.

**MySQL in Docker (no install).** If you have Docker, this starts MySQL 8 with an empty `bugtrack` database. Use
the same password in `config/db.properties` with `db.username=bugtrack`:

```bash
docker run -d --name bugtrack-mysql --restart unless-stopped -p 3306:3306 \
  -e MYSQL_DATABASE=bugtrack -e MYSQL_USER=bugtrack -e MYSQL_PASSWORD=<password> -e MYSQL_ROOT_PASSWORD=<password> \
  mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci
docker exec -i bugtrack-mysql mysql -ubugtrack -p<password> bugtrack < src/main/resources/db/schema.sql
docker exec -i bugtrack-mysql mysql -ubugtrack -p<password> bugtrack < src/main/resources/db/seed.sql
```

### Accounts

There is no sign-up screen: accounts are managed by the Admin / Project Manager (FR-04), so nobody can give
themselves a role. Sign in as `admin@bugtrack.dev` (password `password` with the demo data), open **Users**, and
create an account with a role and a first password. The Admin can also deactivate accounts and reset passwords.

### Backups

`scripts/backup-db.sh` dumps the database to `backups/bugtrack-<date>.sql.gz` (ignored by Git) and keeps the last
14. It reads `config/db.properties`, and uses the Docker container above if `mysqldump` is not installed. To run it
every day at 2 AM, add this line with `crontab -e` (with your own path):

```
0 2 * * * /path/to/BugTrack/scripts/backup-db.sh >> /path/to/BugTrack/backups/backup.log 2>&1
```

Restore a backup with `gunzip -c backups/<file>.sql.gz | mysql -u <user> -p bugtrack`.

## Team

| Member | Area |
|---|---|
| Moiz | Frontend (JavaFX UI) |
| Arham | Database, persistence and reporting |
| Ahsan | Business logic (service layer) |

The full task split is in [docs/WORK_PLAN.md](docs/WORK_PLAN.md). The frontend guide is in [docs/FRONTEND.md](docs/FRONTEND.md).

## Git workflow

| Branch | Purpose |
|---|---|
| `main` | Released code only. One merge from `develop` per milestone, tagged `v0.1`, `v0.2`, `v1.0`. |
| `develop` | The integration branch. All finished features are merged here. |
| `feature/<short-name>` | One branch per task, e.g. `feature/login-screen` or `feature/bug-entity` |

**Rules**

1. **Start each task from `develop`:**
   ```bash
   git checkout develop
   git pull origin develop
   git checkout -b feature/<short-name>
   ```
2. **Commit small changes often** on your feature branch.
3. **Open a pull request into `develop`** when the task is done. At least one teammate reviews it before it is merged. Then delete the feature branch.
4. **Nobody pushes directly to `main` or `develop`.**
5. **At the end of each milestone,** when `develop` is stable, merge `develop` into `main` and tag the release.
6. **Use Conventional Commits.** Start each message with `feat:`, `fix:`, `test:`, `docs:`, `refactor:` or `chore:`.
