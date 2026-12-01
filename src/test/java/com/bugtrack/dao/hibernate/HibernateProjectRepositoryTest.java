package com.bugtrack.dao.hibernate;

import com.bugtrack.testsupport.DatabaseTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.User;
import com.bugtrack.exception.DataAccessException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HibernateProjectRepositoryTest extends DatabaseTestBase {

    private HibernateProjectRepository projects;
    private HibernateUserRepository users;

    @BeforeEach
    void createRepositories() {
        projects = new HibernateProjectRepository(sessionFactory);
        users = new HibernateUserRepository(sessionFactory);
    }

    private static Set<String> moduleNames(Project project) {
        return project.getModules().stream().map(Module::getName).collect(Collectors.toSet());
    }

    private static Set<String> memberNames(Project project) {
        return project.getMembers().stream().map(m -> m.getUser().getName()).collect(Collectors.toSet());
    }

    @Test
    void findByIdLoadsModulesAndMembersAfterTheSessionIsClosed() {
        Project project = projects.findById(1).orElseThrow();

        assertEquals("BugTrack Desktop", project.getName());
        assertEquals("0.1.0", project.getVersion());
        assertEquals("Ayesha Khan", project.getCreatedBy().getName());
        assertEquals(Set.of("Login", "Bug Board", "Reports", "Notifications"), moduleNames(project));
        assertEquals(Set.of("Ayesha Khan", "Ali Raza", "Bilal Ahmed", "Hina Tariq", "Usman Ali"),
                memberNames(project));
        assertTrue(projects.findById(9999).isEmpty());
    }

    @Test
    void findAllIsOrderedByName() {
        List<Project> all = projects.findAll();

        assertEquals(List.of("BugTrack Desktop", "Campus Portal"), all.stream().map(Project::getName).toList());
        assertEquals(3, all.get(1).getModules().size());
        assertEquals(3, all.get(1).getMembers().size());
    }

    @Test
    void findByMemberReturnsOnlyTheUsersProjects() {
        assertEquals(2, projects.findByMember(4).size());
        List<Project> bilals = projects.findByMember(3);
        assertEquals(1, bilals.size());
        assertEquals("BugTrack Desktop", bilals.get(0).getName());
        assertTrue(projects.findByMember(9999).isEmpty());
    }

    @Test
    void findModuleByIdLoadsItsProject() {
        Module fees = projects.findModuleById(6).orElseThrow();

        assertEquals("Fees", fees.getName());
        assertEquals("Campus Portal", fees.getProject().getName());
        assertTrue(projects.findModuleById(9999).isEmpty());
    }

    @Test
    void saveAddsModulesAndMembers() {
        Project project = projects.findById(2).orElseThrow();
        project.addModule(new Module("Library"));
        project.addMember(users.findById(3).orElseThrow(), "Reviewer");

        Project saved = projects.save(project);

        assertEquals(4, saved.getModules().size());
        assertTrue(saved.getModules().stream().allMatch(m -> m.getId() != null));
        Project reloaded = projects.findById(2).orElseThrow();
        assertEquals(Set.of("Enrollment", "Fees", "Timetable", "Library"), moduleNames(reloaded));
        assertEquals(Set.of("Ayesha Khan", "Ali Raza", "Hina Tariq", "Bilal Ahmed"), memberNames(reloaded));
    }

    @Test
    void saveDeletesModulesAndMembersRemovedFromTheProject() {
        Project project = projects.findById(2).orElseThrow();
        Module timetable = project.getModules().stream()
                .filter(m -> m.getName().equals("Timetable")).findFirst().orElseThrow();
        // the Timetable module has a bug, so only the member is removed here
        project.removeMember(users.findById(2).orElseThrow());
        project.setDescription("Updated description");

        projects.save(project);

        Project reloaded = projects.findById(2).orElseThrow();
        assertEquals("Updated description", reloaded.getDescription());
        assertEquals(Set.of("Ayesha Khan", "Hina Tariq"), memberNames(reloaded));
        assertEquals(3, reloaded.getModules().size());
        assertNotNull(timetable.getId());
    }

    @Test
    void removingAModuleLeavesItsBugsWithoutAModule() {
        Project project = projects.findById(2).orElseThrow();
        Module timetable = project.getModules().stream()
                .filter(m -> m.getName().equals("Timetable")).findFirst().orElseThrow();
        project.removeModule(timetable);

        projects.save(project);

        assertEquals(Set.of("Enrollment", "Fees"), moduleNames(projects.findById(2).orElseThrow()));
        var bug9 = new HibernateBugRepository(sessionFactory).findById(9).orElseThrow();
        assertEquals(null, bug9.getModule(), "bug 9 was in the Timetable module and keeps existing");
    }

    @Test
    void saveInsertsANewProjectWithItsModulesAndMembers() {
        User admin = users.findById(1).orElseThrow();
        Project project = new Project("Library App", "Book lending", "1.0", admin);
        project.addModule(new Module("Catalog"));
        project.addMember(users.findById(2).orElseThrow(), "Developer");

        Project saved = projects.save(project);

        assertNotNull(saved.getId());
        Project reloaded = projects.findById(saved.getId()).orElseThrow();
        assertEquals(Set.of("Catalog"), moduleNames(reloaded));
        assertEquals(Set.of("Ali Raza"), memberNames(reloaded));
        assertEquals(3, projects.findAll().size());
    }

    @Test
    void deleteRemovesAProjectWithItsModulesAndMembers() {
        Project saved = projects.save(new Project("Temp", "t", "1", users.findById(1).orElseThrow()));
        saved.addModule(new Module("M"));
        saved = projects.save(saved);

        projects.delete(saved);

        assertTrue(projects.findById(saved.getId()).isEmpty());
        assertTrue(projects.findModuleById(saved.getModules().get(0).getId()).isEmpty());
    }

    @Test
    void aProjectThatStillHasBugsCannotBeDeleted() {
        Project project = projects.findById(1).orElseThrow();

        assertThrows(DataAccessException.class, () -> projects.delete(project));

        assertTrue(projects.findById(1).isPresent());
    }
}
