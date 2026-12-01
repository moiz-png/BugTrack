package com.bugtrack.service.impl;

import static com.bugtrack.testsupport.Entities.project;
import static com.bugtrack.testsupport.Entities.user;
import static com.bugtrack.testsupport.Entities.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.ProjectMember;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.AuthenticationException;
import com.bugtrack.exception.NotFoundException;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.service.ProjectDraft;
import com.bugtrack.testsupport.TestAuth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProjectServiceImplTest {

    private final User admin = user(1, "Ayesha Khan", Role.ADMIN);
    private final User developer = user(2, "Ali Raza", Role.DEVELOPER);
    private final User tester = user(4, "Hina Tariq", Role.QA_TESTER);

    private ProjectRepository projects;
    private ProjectServiceImpl service;

    @BeforeEach
    void setUp() {
        TestAuth auth = new TestAuth().loggedIn(admin, developer, tester);
        projects = mock(ProjectRepository.class);
        UserRepository users = mock(UserRepository.class);
        when(users.findById(1)).thenReturn(Optional.of(admin));
        when(users.findById(2)).thenReturn(Optional.of(developer));
        when(users.findById(4)).thenReturn(Optional.of(tester));
        when(projects.save(any(Project.class))).thenAnswer(call -> call.getArgument(0));
        service = new ProjectServiceImpl(auth, projects, users);
    }

    private Project existing() {
        Project project = project(10, "Desktop", admin);
        project.addModule(withId(new Module("Login"), 1));
        project.addModule(withId(new Module("Reports"), 2));
        project.addMember(admin, "Admin / PM");
        project.addMember(developer, "Developer");
        when(projects.findById(10)).thenReturn(Optional.of(project));
        return project;
    }

    private static List<String> moduleNames(Project project) {
        return project.getModules().stream().map(Module::getName).toList();
    }

    private static List<Long> memberIds(Project project) {
        return project.getMembers().stream().map(m -> m.getUser().getId()).toList();
    }

    // ----- reading -----

    @Test
    void anyLoggedInUserCanReadProjects() {
        Project project = existing();
        when(projects.findAll()).thenReturn(List.of(project));

        assertEquals(1, service.listAll(4).size());
        assertSame(project, service.get(4, 10));
        assertThrows(NotFoundException.class, () -> service.get(4, 99));
        assertThrows(AuthenticationException.class, () -> service.listAll(99));
    }

    // ----- creating -----

    @Test
    void aNewProjectGetsItsModulesAndMembersAndTheCreator() {
        Project saved = service.save(1, new ProjectDraft(null, "  Library App ", " Book lending ", " 1.0 ",
                List.of("Catalog", "Loans"), List.of(2L, 4L)));

        assertEquals("Library App", saved.getName());
        assertEquals("Book lending", saved.getDescription());
        assertEquals("1.0", saved.getVersion());
        assertSame(admin, saved.getCreatedBy());
        assertEquals(List.of("Catalog", "Loans"), moduleNames(saved));
        assertEquals(List.of(2L, 4L), memberIds(saved));
        assertEquals("Developer", saved.getMembers().get(0).getProjectRole());
        assertEquals("QA Tester", saved.getMembers().get(1).getProjectRole());
    }

    @Test
    void anIdOfZeroAlsoMeansANewProject() {
        Project saved = service.save(1, new ProjectDraft(0L, "Library App", null, null, null, null));

        assertEquals("Library App", saved.getName());
        assertEquals(List.of(), moduleNames(saved), "no module list means no modules");
        assertEquals(List.of(), memberIds(saved));
    }

    @Test
    void blankOptionalFieldsBecomeNull() {
        Project saved = service.save(1, new ProjectDraft(null, "Library App", "   ", "", List.of(), List.of()));

        assertEquals(null, saved.getDescription());
        assertEquals(null, saved.getVersion());
    }

    // ----- updating -----

    @Test
    void updatingChangesTheFieldsAddsAndRemovesModulesAndMembers() {
        Project project = existing();

        Project saved = service.save(1, new ProjectDraft(10L, "Desktop 2", "New text", "2.0",
                List.of("Login", "Billing"), List.of(1L, 4L)));

        assertEquals("Desktop 2", saved.getName());
        assertEquals("2.0", saved.getVersion());
        assertEquals(List.of("Login", "Billing"), moduleNames(saved), "Reports was removed, Billing added");
        assertEquals(List.of(1L, 4L), memberIds(saved), "Ali was removed, Hina added");
        assertSame(project, saved);
    }

    @Test
    void aModuleKeepsItsIdWhenOnlyItsSpellingChanges() {
        Project project = existing();
        Module login = project.getModules().get(0);

        service.save(1, new ProjectDraft(10L, "Desktop", null, null, List.of("LOGIN", "Reports"), List.of(1L, 2L)));

        assertSame(login, project.getModules().get(0));
        assertEquals("LOGIN", login.getName());
        assertEquals(1L, login.getId());
    }

    @Test
    void existingMembersKeepTheirProjectRole() {
        Project project = existing();
        ProjectMember ali = project.getMembers().get(1);
        ali.setProjectRole("Lead developer");

        service.save(1, new ProjectDraft(10L, "Desktop", null, null, List.of("Login", "Reports"), List.of(1L, 2L)));

        assertEquals("Lead developer", ali.getProjectRole());
    }

    @Test
    void savingAMissingProjectIsRefused() {
        when(projects.findById(99)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> service.save(1, new ProjectDraft(99L, "Gone", null, null, List.of(), List.of())));
    }

    // ----- cleaning the draft -----

    @Test
    void moduleNamesAreTrimmedAndBlankOrRepeatedOnesDropped() {
        Project saved = service.save(1, new ProjectDraft(null, "Library", null, null,
                Arrays.asList(" Catalog ", "", null, "catalog", "CATALOG", "Loans", "   "), List.of()));

        assertEquals(List.of("Catalog", "Loans"), moduleNames(saved), "the first spelling wins");
    }

    @Test
    void repeatedMembersAreAddedOnce() {
        Project saved = service.save(1, new ProjectDraft(null, "Library", null, null, List.of(),
                new ArrayList<>(List.of(2L, 2L, 4L, 2L))));

        assertEquals(List.of(2L, 4L), memberIds(saved));
    }

    @Test
    void aMissingMemberIsRefusedAndNothingIsSaved() {
        assertThrows(NotFoundException.class, () -> service.save(1,
                new ProjectDraft(null, "Library", null, null, List.of(), List.of(2L, 99L))));

        org.mockito.Mockito.verify(projects, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void invalidFieldsAreRefusedWithAMessage() {
        assertEquals("A project needs a name.", assertThrows(ValidationException.class, () -> service.save(1,
                new ProjectDraft(null, "  ", null, null, List.of(), List.of()))).getMessage());
        assertEquals("A project needs a name.", assertThrows(ValidationException.class, () -> service.save(1,
                new ProjectDraft(null, null, null, null, List.of(), List.of()))).getMessage());
        assertThrows(ValidationException.class, () -> service.save(1,
                new ProjectDraft(null, "x".repeat(151), null, null, List.of(), List.of())));
        assertEquals("The project description must be at most 1000 characters.",
                assertThrows(ValidationException.class, () -> service.save(1,
                        new ProjectDraft(null, "ok", "x".repeat(1001), null, List.of(), List.of()))).getMessage());
        assertThrows(ValidationException.class, () -> service.save(1,
                new ProjectDraft(null, "ok", null, "x".repeat(51), List.of(), List.of())));
        assertThrows(ValidationException.class, () -> service.save(1,
                new ProjectDraft(null, "ok", null, null, List.of("x".repeat(101)), List.of())));
    }

    @Test
    void theSavedProjectIsWhatTheRepositoryReturned() {
        Project returned = project(55, "From the repository", admin);
        when(projects.save(any(Project.class))).thenReturn(returned);

        Project saved = service.save(1, new ProjectDraft(null, "Library", null, null, List.of(), List.of()));

        assertSame(returned, saved);
        ArgumentCaptor<Project> sent = ArgumentCaptor.forClass(Project.class);
        verify(projects).save(sent.capture());
        assertEquals("Library", sent.getValue().getName());
    }

    @Test
    void theConstructorRequiresItsCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new ProjectServiceImpl(null, projects, mock(UserRepository.class)));
        assertThrows(IllegalArgumentException.class, () -> new ProjectServiceImpl(new TestAuth(), null, mock(UserRepository.class)));
        assertThrows(IllegalArgumentException.class, () -> new ProjectServiceImpl(new TestAuth(), projects, null));
    }
}
