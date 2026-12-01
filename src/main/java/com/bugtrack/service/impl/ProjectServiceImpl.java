package com.bugtrack.service.impl;

import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.ProjectMember;
import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import com.bugtrack.exception.ValidationException;
import com.bugtrack.service.AuthService;
import com.bugtrack.service.ProjectDraft;
import com.bugtrack.service.ProjectService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * {@link ProjectService} on a {@link ProjectRepository}. A project is saved together with its modules and team
 * members, so the draft describes the whole project and this class works out what to add, rename and remove.
 */
public class ProjectServiceImpl implements ProjectService {

    private final AuthService auth;
    private final ProjectRepository projects;
    private final UserRepository users;

    /**
     * Creates the service.
     *
     * @param auth     checks who is acting
     * @param projects where projects are read and saved
     * @param users    where team members are looked up
     */
    public ProjectServiceImpl(AuthService auth, ProjectRepository projects, UserRepository users) {
        if (auth == null || projects == null || users == null) {
            throw new IllegalArgumentException("auth, projects and users are required");
        }
        this.auth = auth;
        this.projects = projects;
        this.users = users;
    }

    @Override
    public List<Project> listAll(long actorId) {
        auth.authenticate(actorId);
        return projects.findAll();
    }

    @Override
    public Project get(long actorId, long projectId) {
        auth.authenticate(actorId);
        return Lookups.project(projects, projectId);
    }

    @Override
    public Project save(long actorId, ProjectDraft draft) {
        User actor = auth.authorize(actorId, Role.ADMIN);
        String name = required(draft.name(), "A project needs a name.", 150, "name");
        String description = optional(draft.description(), 1000, "description");
        String version = optional(draft.version(), 50, "version");
        Map<String, String> moduleNames = cleanModuleNames(draft.moduleNames());
        List<User> members = loadMembers(draft.memberIds());

        Project project;
        if (draft.id() == null || draft.id() == 0) {
            project = new Project(name, description, version, actor);
        } else {
            project = Lookups.project(projects, draft.id());
            project.setName(name);
            project.setDescription(description);
            project.setVersion(version);
        }
        syncModules(project, moduleNames);
        syncMembers(project, members);
        return projects.save(project);
    }

    private static void syncModules(Project project, Map<String, String> wanted) {
        Set<String> kept = new LinkedHashSet<>();
        for (Module module : new ArrayList<>(project.getModules())) {
            String key = module.getName().toLowerCase(Locale.ROOT);
            if (wanted.containsKey(key)) {
                module.setName(wanted.get(key));          // keep the module, in case only the spelling changed
                kept.add(key);
            } else {
                project.removeModule(module);
            }
        }
        wanted.forEach((key, spelling) -> {
            if (!kept.contains(key)) {
                project.addModule(new Module(spelling));
            }
        });
    }

    private static void syncMembers(Project project, List<User> wanted) {
        Set<Long> wantedIds = new LinkedHashSet<>();
        wanted.forEach(user -> wantedIds.add(user.getId()));
        Set<Long> existing = new LinkedHashSet<>();
        for (ProjectMember member : new ArrayList<>(project.getMembers())) {
            Long userId = member.getUser().getId();
            if (wantedIds.contains(userId)) {
                existing.add(userId);
            } else {
                project.removeMember(member.getUser());
            }
        }
        for (User user : wanted) {
            if (!existing.contains(user.getId())) {
                project.addMember(user, user.getRole().label());
            }
        }
    }

    private List<User> loadMembers(List<Long> memberIds) {
        List<User> members = new ArrayList<>();
        if (memberIds == null) {
            return members;
        }
        for (Long id : new LinkedHashSet<>(memberIds)) {
            members.add(Lookups.user(users, id));
        }
        return members;
    }

    /** Lower-case name to the spelling the user typed, without blanks or duplicates, in the order given. */
    private static Map<String, String> cleanModuleNames(List<String> names) {
        Map<String, String> clean = new LinkedHashMap<>();
        if (names == null) {
            return clean;
        }
        for (String name : names) {
            String text = name == null ? "" : name.trim();
            if (text.isEmpty()) {
                continue;
            }
            if (text.length() > 100) {
                throw new ValidationException("A module name must be at most 100 characters.");
            }
            clean.putIfAbsent(text.toLowerCase(Locale.ROOT), text);
        }
        return clean;
    }

    private static String required(String value, String message, int max, String what) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new ValidationException(message);
        }
        return limited(text, max, what);
    }

    private static String optional(String value, int max, String what) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? null : limited(text, max, what);
    }

    private static String limited(String text, int max, String what) {
        if (text.length() > max) {
            throw new ValidationException("The project " + what + " must be at most " + max + " characters.");
        }
        return text;
    }
}
