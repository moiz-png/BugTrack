package com.bugtrack.command;

import com.bugtrack.dao.BugRepository;
import com.bugtrack.domain.Bug;
import com.bugtrack.exception.NotFoundException;
import java.util.List;

/**
 * Editing a bug's details, as a command that can be undone (FR-14, FR-37). It remembers the details before and
 * after the edit; undoing writes the earlier ones back.
 *
 * <p>Both steps read the bug again from the repository, so they work on its current state and never overwrite
 * something else that changed in the meantime, such as its status or assignee.</p>
 */
public class EditBugCommand implements EditCommand {

    private final BugRepository bugs;
    private final long bugId;
    private final BugFields before;
    private final BugFields after;

    /**
     * Creates the command. Nothing is saved until {@link #execute()} runs.
     *
     * @param bugs   where the bug is read and saved
     * @param bugId  the bug being edited
     * @param before the details before the edit
     * @param after  the details after the edit
     */
    public EditBugCommand(BugRepository bugs, long bugId, BugFields before, BugFields after) {
        this.bugs = bugs;
        this.bugId = bugId;
        this.before = before;
        this.after = after;
    }

    /**
     * Returns the id of the bug this command edits.
     *
     * @return the bug id
     */
    public long bugId() {
        return bugId;
    }

    @Override
    public void execute() {
        write(after);
    }

    @Override
    public void undo() {
        write(before);
    }

    @Override
    public String description() {
        List<String> changed = after.differencesFrom(before);
        return String.join(", ", changed);
    }

    private void write(BugFields fields) {
        Bug bug = bugs.findById(bugId).orElseThrow(() -> new NotFoundException("Bug #" + bugId + " does not exist."));
        fields.applyTo(bug);
        bugs.save(bug);
    }
}
