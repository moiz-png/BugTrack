package com.bugtrack.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 12, 1, 10, 30);

    private static Report report(List<Report.Row> rows) {
        return new Report(ReportType.DEVELOPER_WORKLOAD, "Developer workload",
                List.of("Developer", "Open bugs", "Closed bugs"), rows, WHEN, "Ayesha Khan (Admin / PM)");
    }

    @Test
    void formatsNumbersTheSameWayOnEveryComputer() {
        assertEquals("12", Report.format(12L));
        assertEquals("12", Report.format(12));
        assertEquals("13", Report.format(13.0));
        assertEquals("8.3", Report.format(8.333));
        assertEquals("0.1", Report.format(0.05 + 0.05));
        assertEquals("1234567", Report.format(1234567L), "no thousands separator");
        assertEquals("n/a", Report.format(null));
        assertEquals("n/a", Report.format(Double.NaN));
        assertEquals("n/a", Report.format(Double.POSITIVE_INFINITY));
    }

    @Test
    void chartValuesUseTheFirstValueColumnRoundedToWholeNumbers() {
        Report report = report(List.of(
                Report.Row.of("Ali", 4L, 1L),
                Report.Row.of("Bilal", 2.6, 0L),
                Report.Row.of("Sara", (Number) null, 0L)));

        Map<String, Long> chart = report.chartValues();

        assertEquals(List.of("Ali", "Bilal", "Sara"), List.copyOf(chart.keySet()));
        assertEquals(4L, chart.get("Ali"));
        assertEquals(3L, chart.get("Bilal"));
        assertEquals(0L, chart.get("Sara"), "a missing number counts as 0");
    }

    @Test
    void aRowMustHaveOneValuePerValueColumn() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> report(List.of(Report.Row.of("Ali", 4L))));

        assertTrue(e.getMessage().contains("Ali"), e.getMessage());
    }

    @Test
    void aReportNeedsALabelColumnAndAValueColumn() {
        assertThrows(IllegalArgumentException.class, () -> new Report(ReportType.BUGS_BY_STATUS, "t",
                List.of("Only one"), List.of(), WHEN, "x"));
        assertThrows(IllegalArgumentException.class, () -> new Report(null, "t",
                List.of("A", "B"), List.of(), WHEN, "x"));
    }

    @Test
    void aReportCannotBeChangedAfterItIsCreated() {
        List<Report.Row> rows = new ArrayList<>(List.of(Report.Row.of("Ali", 4L, 1L)));
        Report report = report(rows);

        rows.add(Report.Row.of("Bilal", 1L, 1L));

        assertEquals(1, report.rows().size());
        assertThrows(UnsupportedOperationException.class, () -> report.rows().clear());
        assertThrows(UnsupportedOperationException.class, () -> report.rows().get(0).values().clear());
        assertThrows(UnsupportedOperationException.class, () -> report.columns().clear());
    }

    @Test
    void survivesSerializationThroughAWhitelistOfOnlyJavaAndReportClasses() throws Exception {
        Report original = report(List.of(Report.Row.of("Ali", 4L, 1L), Report.Row.of("Bilal", 2.5, (Number) null)));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(original);
        }
        Object copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "com.bugtrack.report.*;java.util.*;java.time.*;java.lang.*;!*"));
            copy = in.readObject();
        }

        assertEquals(original, copy);
    }

    @Test
    void aWhitelistThatLeavesOutReportClassesRefusesTheSnapshot() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(report(List.of()));
        }

        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            in.setObjectInputFilter(ObjectInputFilter.Config.createFilter("java.util.*;java.time.*;!*"));
            assertThrows(InvalidClassException.class, in::readObject);
        }
    }
}
