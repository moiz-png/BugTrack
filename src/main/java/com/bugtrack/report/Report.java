package com.bugtrack.report;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A generated report: a small table of labelled numbers, plus when it was made and for whom.
 *
 * <p>The first column holds the label (a status, a developer, a module); every other column holds numbers. The
 * exporters print this table, and the UI draws its chart from {@link #chartValues()}.</p>
 *
 * <p>Serializable, so a report can be saved as a snapshot and reopened later exactly as it was (FR-34). It holds
 * only strings, numbers and {@code java.util} / {@code java.time} types, which keeps the snapshot file easy to
 * check against a whitelist (NFR-18).</p>
 *
 * @param type         which report this is
 * @param title        the heading
 * @param columns      the column headings; the first is the label column, so there are at least two
 * @param rows         the table rows, in display order
 * @param generatedAt  when the report was generated
 * @param generatedFor who it was generated for, for example "Ayesha Khan (Admin / PM)"
 */
public record Report(ReportType type, String title, List<String> columns, List<Row> rows,
                     LocalDateTime generatedAt, String generatedFor) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** What is printed in place of a number that does not exist, such as an average over no bugs. */
    public static final String NOT_AVAILABLE = "n/a";

    /**
     * One row of the table.
     *
     * @param label  the label, for example a developer's name
     * @param values the numbers, one per column after the label column; an element may be {@code null} when the
     *               value does not exist
     */
    public record Row(String label, List<Number> values) implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        /**
         * Copies the values so the row cannot change afterwards.
         *
         * @param label  the label
         * @param values the numbers
         */
        public Row {
            if (label == null) {
                throw new IllegalArgumentException("label must not be null");
            }
            values = Collections.unmodifiableList(new ArrayList<>(values));
        }

        /**
         * Creates a row.
         *
         * @param label  the label
         * @param values the numbers
         * @return the row
         */
        public static Row of(String label, Number... values) {
            return new Row(label, java.util.Arrays.asList(values));
        }
    }

    /**
     * Checks the table and copies its lists so the report cannot change afterwards.
     *
     * @param type         which report this is
     * @param title        the heading
     * @param columns      the column headings
     * @param rows         the table rows
     * @param generatedAt  when the report was generated
     * @param generatedFor who it was generated for
     */
    public Report {
        if (type == null || title == null || generatedAt == null || generatedFor == null) {
            throw new IllegalArgumentException("type, title, generatedAt and generatedFor are required");
        }
        if (columns == null || columns.size() < 2) {
            throw new IllegalArgumentException("a report needs a label column and at least one value column");
        }
        columns = List.copyOf(columns);
        rows = List.copyOf(rows);
        for (Row row : rows) {
            if (row.values().size() != columns.size() - 1) {
                throw new IllegalArgumentException("row \"" + row.label() + "\" has " + row.values().size()
                        + " values but the report has " + (columns.size() - 1) + " value columns");
            }
        }
    }

    /**
     * Returns the data for a chart: each row's label with the number in the first value column, rounded to a
     * whole number. A missing number counts as 0.
     *
     * @return label to number, in row order
     */
    public Map<String, Long> chartValues() {
        Map<String, Long> values = new LinkedHashMap<>();
        for (Row row : rows) {
            Number first = row.values().get(0);
            values.merge(row.label(), first == null ? 0L : Math.round(first.doubleValue()), Long::sum);
        }
        return values;
    }

    /**
     * Turns a number into the text printed in exports: whole numbers without decimals, others with one decimal,
     * and {@value #NOT_AVAILABLE} for a missing number. The result never depends on the computer's locale.
     *
     * @param number the number, or {@code null}
     * @return the text
     */
    public static String format(Number number) {
        if (number == null) {
            return NOT_AVAILABLE;
        }
        if (number instanceof Double || number instanceof Float) {
            double value = number.doubleValue();
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return NOT_AVAILABLE;
            }
            if (value == Math.rint(value)) {
                return Long.toString((long) value);
            }
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return number.toString();
    }
}
