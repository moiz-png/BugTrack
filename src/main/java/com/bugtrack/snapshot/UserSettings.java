package com.bugtrack.snapshot;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * One user's personal settings: theme, default project, page size, table layout and saved searches (FR-36).
 * They are saved to the user's own file when the application exits and restored when they log in, so they are
 * kept on the computer, not in the database.
 *
 * <p>The class is serializable and declares a {@code serialVersionUID}. It holds only plain values and
 * {@code java.util} collections, so it passes the snapshot whitelist (NFR-18).</p>
 */
public final class UserSettings implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The smallest allowed page size. */
    public static final int MIN_PAGE_SIZE = 5;
    /** The largest allowed page size. */
    public static final int MAX_PAGE_SIZE = 200;
    /** The page size of a user who has not chosen one. */
    public static final int DEFAULT_PAGE_SIZE = 20;

    private Theme theme = Theme.LIGHT;
    private Long defaultProjectId;
    private int pageSize = DEFAULT_PAGE_SIZE;
    private TableLayout tableLayout = TableLayout.defaults();
    private final LinkedHashMap<String, SavedSearch> savedSearches = new LinkedHashMap<>();

    /**
     * Creates settings with the defaults: light theme, no default project, 20 bugs per page, default table layout
     * and no saved searches.
     */
    public UserSettings() {
    }

    /** @return the colour theme */
    public Theme getTheme() {
        return theme;
    }

    /**
     * Sets the colour theme.
     *
     * @param theme the theme; must not be {@code null}
     */
    public void setTheme(Theme theme) {
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    /** @return the project pre-selected on the report-bug form, or {@code null} */
    public Long getDefaultProjectId() {
        return defaultProjectId;
    }

    /** @param defaultProjectId the project to pre-select, or {@code null} for none */
    public void setDefaultProjectId(Long defaultProjectId) {
        this.defaultProjectId = defaultProjectId;
    }

    /** @return how many bugs the bug list shows per page */
    public int getPageSize() {
        return pageSize;
    }

    /**
     * Sets how many bugs the bug list shows per page.
     *
     * @param pageSize a number from {@value #MIN_PAGE_SIZE} to {@value #MAX_PAGE_SIZE}
     * @throws IllegalArgumentException if the number is outside that range
     */
    public void setPageSize(int pageSize) {
        if (pageSize < MIN_PAGE_SIZE || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("pageSize must be between " + MIN_PAGE_SIZE + " and "
                    + MAX_PAGE_SIZE + ", but was " + pageSize);
        }
        this.pageSize = pageSize;
    }

    /** @return how the bug list table is arranged */
    public TableLayout getTableLayout() {
        return tableLayout;
    }

    /**
     * Sets how the bug list table is arranged.
     *
     * @param tableLayout the layout; must not be {@code null}
     */
    public void setTableLayout(TableLayout tableLayout) {
        this.tableLayout = Objects.requireNonNull(tableLayout, "tableLayout");
    }

    /**
     * Returns the saved searches by name, in the order they were saved. The map can be changed directly.
     *
     * @return the saved searches
     */
    public Map<String, SavedSearch> getSavedSearches() {
        return savedSearches;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UserSettings other)) {
            return false;
        }
        return pageSize == other.pageSize && theme == other.theme
                && Objects.equals(defaultProjectId, other.defaultProjectId)
                && tableLayout.equals(other.tableLayout) && savedSearches.equals(other.savedSearches);
    }

    @Override
    public int hashCode() {
        return Objects.hash(theme, defaultProjectId, pageSize, tableLayout, savedSearches);
    }

    @Override
    public String toString() {
        return "UserSettings{theme=" + theme + ", defaultProjectId=" + defaultProjectId + ", pageSize=" + pageSize
                + ", savedSearches=" + savedSearches.keySet() + '}';
    }
}
