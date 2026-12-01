package com.bugtrack.snapshot;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How the user arranged the bug list table: column order, hidden columns, column widths and the sort (FR-36).
 * Columns are named by their heading, so the layout still works if a column is added later. An empty layout
 * means "use the default".
 *
 * @param columnOrder   column names from left to right; columns not listed keep their default place after these
 * @param hiddenColumns column names the user hid
 * @param columnWidths  column name to width in pixels
 * @param sortColumn    the column the table is sorted by, or {@code null}
 * @param sortAscending {@code true} for ascending order
 */
public record TableLayout(List<String> columnOrder, Set<String> hiddenColumns, Map<String, Double> columnWidths,
                          String sortColumn, boolean sortAscending) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Copies the collections so the layout cannot be changed afterwards.
     *
     * @param columnOrder   column names from left to right
     * @param hiddenColumns column names the user hid
     * @param columnWidths  column name to width in pixels
     * @param sortColumn    the sort column, or {@code null}
     * @param sortAscending {@code true} for ascending order
     */
    public TableLayout {
        columnOrder = Collections.unmodifiableList(new ArrayList<>(columnOrder));
        hiddenColumns = Collections.unmodifiableSet(new LinkedHashSet<>(hiddenColumns));
        columnWidths = Collections.unmodifiableMap(new LinkedHashMap<>(columnWidths));
    }

    /**
     * Returns the default layout: nothing reordered or hidden, no explicit widths or sort.
     *
     * @return the default layout
     */
    public static TableLayout defaults() {
        return new TableLayout(List.of(), Set.of(), Map.of(), null, true);
    }
}
