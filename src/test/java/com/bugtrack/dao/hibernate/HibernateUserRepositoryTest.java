package com.bugtrack.dao.hibernate;

import com.bugtrack.testsupport.DatabaseTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.DataAccessException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibernateUserRepositoryTest extends DatabaseTestBase {

    private HibernateUserRepository users;

    @BeforeEach
    void createRepository() {
        users = new HibernateUserRepository(sessionFactory);
    }

    private static List<String> names(List<User> list) {
        return list.stream().map(User::getName).toList();
    }

    @Test
    void findsAUserById() {
        User admin = users.findById(1).orElseThrow();

        assertEquals("Ayesha Khan", admin.getName());
        assertEquals(Role.ADMIN, admin.getRole());
        assertTrue(users.findById(9999).isEmpty());
    }

    @Test
    void findsAUserByEmailIgnoringCaseAndSpaces() {
        assertEquals(1L, users.findByEmail("admin@bugtrack.dev").orElseThrow().getId());
        assertEquals(1L, users.findByEmail("  ADMIN@BugTrack.dev ").orElseThrow().getId());
        assertTrue(users.findByEmail("nobody@bugtrack.dev").isEmpty());
        assertTrue(users.findByEmail(null).isEmpty());
    }

    @Test
    void existsByEmailChecksForADuplicate() {
        assertTrue(users.existsByEmail("QA@bugtrack.dev"));
        assertFalse(users.existsByEmail("new@bugtrack.dev"));
    }

    @Test
    void listsUsersOrderedByName() {
        assertEquals(List.of("Ali Raza", "Ayesha Khan", "Bilal Ahmed", "Hina Tariq", "Usman Ali"),
                names(users.findAll()));
    }

    @Test
    void listsUsersByRole() {
        assertEquals(List.of("Ali Raza", "Bilal Ahmed"), names(users.findByRole(Role.DEVELOPER)));
        assertEquals(List.of("Ayesha Khan"), names(users.findByRole(Role.ADMIN)));
    }

    @Test
    void activeByRoleLeavesOutDeactivatedUsers() {
        User bilal = users.findByEmail("bilal@bugtrack.dev").orElseThrow();
        bilal.setActive(false);
        users.save(bilal);

        assertEquals(List.of("Ali Raza"), names(users.findActiveByRole(Role.DEVELOPER)));
        assertEquals(2, users.findByRole(Role.DEVELOPER).size(), "findByRole still includes inactive users");
    }

    @Test
    void savesANewUser() {
        User saved = users.save(new User("Sara Noor", "sara@bugtrack.dev", "$2a$10$hash", Role.QA_TESTER));

        assertNotNull(saved.getId());
        User reloaded = users.findById(saved.getId()).orElseThrow();
        assertEquals("sara@bugtrack.dev", reloaded.getEmail());
        assertTrue(reloaded.isActive());
        assertNotNull(reloaded.getCreatedAt());
        assertEquals(6, users.findAll().size());
    }

    @Test
    void updatesAnExistingUser() {
        User user = users.findById(2).orElseThrow();
        user.setName("Ali R. Raza");
        user.setRole(Role.QA_TESTER);

        users.save(user);

        User reloaded = users.findById(2).orElseThrow();
        assertEquals("Ali R. Raza", reloaded.getName());
        assertEquals(Role.QA_TESTER, reloaded.getRole());
        assertEquals(5, users.findAll().size(), "an update must not add a user");
    }

    @Test
    void aDuplicateEmailIsRefused() {
        User duplicate = new User("Clone", "admin@bugtrack.dev", "$2a$10$hash", Role.ADMIN);

        assertThrows(DataAccessException.class, () -> users.save(duplicate));

        assertEquals(5, users.findAll().size());
    }
}
