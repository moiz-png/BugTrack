package com.bugtrack.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.report.Report;
import com.bugtrack.report.ReportType;
import com.bugtrack.security.PasswordHasher;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UserFactoryTest {

    private final PasswordHasher hasher = new PasswordHasher(4);
    private final UserFactory factory = new UserFactory(hasher);

    @Test
    void createsAnActiveUserWhosePasswordIsOnlyAHash() {
        User user = factory.create("  Ali Raza ", " Ali.Raza@BugTrack.dev ", Role.DEVELOPER, "a-good-password");

        assertEquals("Ali Raza", user.getName());
        assertEquals("ali.raza@bugtrack.dev", user.getEmail(), "emails are stored in lower case");
        assertEquals(Role.DEVELOPER, user.getRole());
        assertTrue(user.isActive());
        assertFalse(user.getPasswordHash().contains("a-good-password"));
        assertTrue(hasher.matches("a-good-password", user.getPasswordHash()));
    }

    @Test
    void aNameIsRequiredAndLimited() {
        assertEquals("A user needs a name.", assertThrows(ValidationException.class,
                () -> factory.create(" ", "a@b.co", Role.ADMIN, "a-good-password")).getMessage());
        assertEquals("A user needs a name.", assertThrows(ValidationException.class,
                () -> factory.create(null, "a@b.co", Role.ADMIN, "a-good-password")).getMessage());
        assertThrows(ValidationException.class,
                () -> factory.create("x".repeat(101), "a@b.co", Role.ADMIN, "a-good-password"));
    }

    @Test
    void anEmailIsRequired() {
        assertEquals("A user needs an email.", assertThrows(ValidationException.class,
                () -> factory.create("Ali", "  ", Role.ADMIN, "a-good-password")).getMessage());
        assertEquals("A user needs an email.", assertThrows(ValidationException.class,
                () -> factory.create("Ali", null, Role.ADMIN, "a-good-password")).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"plain", "no-at.example.com", "@example.com", "a@", "a@b", "a b@c.de", "a@@b.de"})
    void aBadlyShapedEmailIsRefused(String email) {
        ValidationException e = assertThrows(ValidationException.class,
                () -> factory.create("Ali", email, Role.ADMIN, "a-good-password"));

        assertTrue(e.getMessage().contains("is not a valid email address"), e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@b.co", "first.last+tag@sub.example.org", "x_y@example.pk"})
    void normalEmailsAreAccepted(String email) {
        assertEquals(email.toLowerCase(), UserFactory.validEmail(email));
    }

    @Test
    void aRoleIsRequired() {
        assertEquals("Choose a role for the user.", assertThrows(ValidationException.class,
                () -> factory.create("Ali", "a@b.co", null, "a-good-password")).getMessage());
    }

    @Test
    void aWeakPasswordIsRefused() {
        assertThrows(ValidationException.class, () -> factory.create("Ali", "a@b.co", Role.ADMIN, "short"));
        assertThrows(ValidationException.class, () -> factory.create("Ali", "a@b.co", Role.ADMIN, null));
    }

    @Test
    void theHasherIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> new UserFactory(null));
    }

    // ----- ReportFactory -----

    @Test
    void everyReportTypeHasColumnsWithALabelColumnFirst() {
        for (ReportType type : ReportType.values()) {
            List<String> columns = ReportFactory.columnsFor(type);
            assertTrue(columns.size() >= 2, type.name());
        }
        assertEquals(List.of("Developer", "Open bugs", "Closed bugs", "Overdue"),
                ReportFactory.columnsFor(ReportType.DEVELOPER_WORKLOAD));
    }

    @Test
    void aReportIsBuiltWithTheTitleOfItsType() {
        LocalDateTime at = LocalDateTime.of(2026, 12, 1, 10, 30);

        Report report = ReportFactory.create(ReportType.BUGS_BY_STATUS,
                List.of(Report.Row.of("New", 2L)), at, "Ayesha Khan (Admin / PM)");

        assertEquals("Bugs by status", report.title());
        assertEquals(ReportType.BUGS_BY_STATUS, report.type());
        assertEquals(List.of("Status", "Bugs"), report.columns());
        assertEquals(at, report.generatedAt());
    }
}
