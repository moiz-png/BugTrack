package com.bugtrack.service.impl;

import com.bugtrack.dao.BugRepository;
import com.bugtrack.dao.ProjectRepository;
import com.bugtrack.dao.UserRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.domain.Module;
import com.bugtrack.domain.Project;
import com.bugtrack.domain.User;
import com.bugtrack.exception.NotFoundException;

/**
 * Looks things up by id and turns "not found" into a {@link NotFoundException} with a message for the user, so
 * every service reports a missing bug, user or project the same way.
 */
final class Lookups {

    private Lookups() {
    }

    static Bug bug(BugRepository bugs, long id) {
        return bugs.findById(id).orElseThrow(() -> new NotFoundException("Bug #" + id + " does not exist."));
    }

    static User user(UserRepository users, long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User " + id + " does not exist."));
    }

    static Project project(ProjectRepository projects, long id) {
        return projects.findById(id).orElseThrow(() -> new NotFoundException("Project " + id + " does not exist."));
    }

    static Module module(ProjectRepository projects, long id) {
        return projects.findModuleById(id).orElseThrow(() -> new NotFoundException("Module " + id + " does not exist."));
    }
}
