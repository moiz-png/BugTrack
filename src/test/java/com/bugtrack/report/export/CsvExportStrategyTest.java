package com.bugtrack.report.export;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bugtrack.report.ExportFormat;
import com.bugtrack.report.Report;
import com.bugtrack.report.ReportType;
import com.opencsv.CSVReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvExportStrategyTest {

    @TempDir
    Path tempDir;

    private final CsvExportStrategy csv = new CsvExportStrategy();

    private static Report report(List<String> columns, List<Report.Row> rows) {
        return new Report(ReportType.DEVELOPER_WORKLOAD, "Developer workload", columns, rows,
                LocalDateTime.of(2026, 12, 1, 10, 30), "Ayesha Khan (Admin / PM)");
    }

    private List<String[]> exportAndRead(Report report) throws Exception {
        File file = tempDir.resolve("report.csv").toFile();
        csv.export(report, file);
        try (CSVReader reader = new CSVReader(Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8))) {
            return reader.readAll();
        }
    }

    @Test
    void writesAHeaderRowAndOneRowPerReportRow() throws Exception {
        List<String[]> lines = exportAndRead(report(List.of("Developer", "Open bugs", "Closed bugs"),
                List.of(Report.Row.of("Ali Raza", 4L, 1L), Report.Row.of("Bilal Ahmed", 3L, 1L))));

        assertEquals(3, lines.size());
        assertArrayEquals(new String[] {"Developer", "Open bugs", "Closed bugs"}, lines.get(0));
        assertArrayEquals(new String[] {"Ali Raza", "4", "1"}, lines.get(1));
        assertArrayEquals(new String[] {"Bilal Ahmed", "3", "1"}, lines.get(2));
    }

    @Test
    void formatsNumbersAndMarksMissingOnesNotAvailable() throws Exception {
        List<String[]> lines = exportAndRead(report(List.of("Measure", "Value"), List.of(
                Report.Row.of("Reopen rate (%)", 8.3),
                Report.Row.of("Whole", 13.0),
                Report.Row.of("Average", (Number) null))));

        assertEquals("8.3", lines.get(1)[1]);
        assertEquals("13", lines.get(2)[1]);
        assertEquals("n/a", lines.get(3)[1]);
    }

    @Test
    void quotesFieldsThatContainCommasQuotesOrLineBreaks() throws Exception {
        String tricky = "Core, \"Login\" module\nv2";
        File file = tempDir.resolve("tricky.csv").toFile();
        csv.export(report(List.of("Module", "Bugs"), List.of(Report.Row.of(tricky, 2L))), file);

        String raw = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        assertEquals("Module,Bugs\r\n\"Core, \"\"Login\"\" module\nv2\",2\r\n", raw);
        try (CSVReader reader = new CSVReader(Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8))) {
            assertEquals(tricky, reader.readAll().get(1)[0], "a CSV reader gets the original text back");
        }
    }

    @Test
    void keepsNonAsciiNamesAsUtf8() throws Exception {
        List<String[]> lines = exportAndRead(report(List.of("Developer", "Open bugs"),
                List.of(Report.Row.of("Zoë Müller", 2L))));

        assertEquals("Zoë Müller", lines.get(1)[0]);
    }

    @Test
    void textThatLooksLikeAFormulaIsNeutralised() throws Exception {
        List<String[]> lines = exportAndRead(report(List.of("Module", "Bugs"), List.of(
                Report.Row.of("=HYPERLINK(\"http://evil\")", 1L),
                Report.Row.of("+1+1", 1L),
                Report.Row.of("-2", 1L),
                Report.Row.of("@SUM(A1)", 1L),
                Report.Row.of("Normal - name", 1L))));

        assertEquals("'=HYPERLINK(\"http://evil\")", lines.get(1)[0]);
        assertEquals("'+1+1", lines.get(2)[0]);
        assertEquals("'-2", lines.get(3)[0]);
        assertEquals("'@SUM(A1)", lines.get(4)[0]);
        assertEquals("Normal - name", lines.get(5)[0]);
    }

    @Test
    void aReportWithNoRowsHasOnlyTheHeader() throws Exception {
        List<String[]> lines = exportAndRead(report(List.of("Developer", "Open bugs"), List.of()));

        assertEquals(1, lines.size());
    }

    @Test
    void replacesAnExistingFile() throws Exception {
        File file = tempDir.resolve("report.csv").toFile();
        Files.writeString(file.toPath(), "old content that is much longer than the new content ".repeat(20));

        csv.export(report(List.of("A", "B"), List.of(Report.Row.of("x", 1L))), file);

        assertEquals("A,B\r\nx,1\r\n", Files.readString(file.toPath()));
    }

    @Test
    void failsWithAnIOExceptionAndLeavesNoFileWhenTheFolderDoesNotExist() {
        File file = tempDir.resolve("missing-folder").resolve("report.csv").toFile();

        assertThrows(IOException.class,
                () -> csv.export(report(List.of("A", "B"), List.of()), file));

        assertFalse(file.exists());
    }

    @Test
    void writesTheCsvFormat() {
        assertEquals(ExportFormat.CSV, csv.format());
    }
}
