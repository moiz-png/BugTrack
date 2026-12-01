package com.bugtrack.report.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.report.ExportFormat;
import com.bugtrack.report.Report;
import com.bugtrack.report.ReportType;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfExportStrategyTest {

    @TempDir
    Path tempDir;

    private final PdfExportStrategy pdf = new PdfExportStrategy();

    private static Report report(List<String> columns, List<Report.Row> rows) {
        return new Report(ReportType.DEVELOPER_WORKLOAD, "Developer workload", columns, rows,
                LocalDateTime.of(2026, 12, 1, 10, 30), "Ayesha Khan (Admin / PM)");
    }

    private File export(Report report) throws IOException {
        File file = tempDir.resolve("report.pdf").toFile();
        pdf.export(report, file);
        return file;
    }

    private static String textOf(File file, int page) throws IOException {
        PdfReader reader = new PdfReader(file.getPath());
        try {
            return new PdfTextExtractor(reader).getTextFromPage(page);
        } finally {
            reader.close();
        }
    }

    private static int pageCount(File file) throws IOException {
        PdfReader reader = new PdfReader(file.getPath());
        try {
            return reader.getNumberOfPages();
        } finally {
            reader.close();
        }
    }

    @Test
    void writesARealPdfFile() throws IOException {
        File file = export(report(List.of("Developer", "Open bugs"), List.of(Report.Row.of("Ali Raza", 4L))));

        byte[] start = new byte[5];
        try (var in = Files.newInputStream(file.toPath())) {
            assertEquals(5, in.read(start));
        }
        assertEquals("%PDF-", new String(start, StandardCharsets.US_ASCII));
        assertEquals(1, pageCount(file));
    }

    @Test
    void printsTheTitleWhoItIsForTheDateAndTheTable() throws IOException {
        File file = export(report(List.of("Developer", "Open bugs", "Closed bugs"), List.of(
                Report.Row.of("Ali Raza", 4L, 1L), Report.Row.of("Bilal Ahmed", 3L, 2.5))));

        String text = textOf(file, 1);

        assertTrue(text.contains("Developer workload"), text);
        assertTrue(text.contains("Generated 1 Dec 2026, 10:30 for Ayesha Khan (Admin / PM)"), text);
        assertTrue(text.contains("Developer"), text);
        assertTrue(text.contains("Open bugs"), text);
        assertTrue(text.contains("Ali Raza"), text);
        assertTrue(text.contains("Bilal Ahmed"), text);
        assertTrue(text.contains("2.5"), text);
    }

    @Test
    void printsNotAvailableForMissingNumbers() throws IOException {
        File file = export(report(List.of("Measure", "Value"),
                List.of(Report.Row.of("Average resolution time (hours)", (Number) null))));

        assertTrue(textOf(file, 1).contains("n/a"));
    }

    @Test
    void aReportWithNoRowsSaysSo() throws IOException {
        File file = export(report(List.of("Developer", "Open bugs"), List.of()));

        assertTrue(textOf(file, 1).contains("No data for this report."));
    }

    @Test
    void aLongTableContinuesOnTheNextPageAndRepeatsTheHeader() throws IOException {
        List<Report.Row> rows = new ArrayList<>();
        for (int i = 1; i <= 120; i++) {
            rows.add(Report.Row.of("Module " + i, (long) i, (long) i / 2));
        }
        File file = export(report(List.of("Project / Module", "Total bugs", "Open bugs"), rows));

        assertTrue(pageCount(file) >= 2, "120 rows do not fit on one page");
        assertTrue(textOf(file, 2).contains("Project / Module"), "the header is repeated on page 2");
        assertTrue(textOf(file, pageCount(file)).contains("Module 120"));
    }

    @Test
    void replacesAnExistingFile() throws IOException {
        File file = tempDir.resolve("report.pdf").toFile();
        Files.writeString(file.toPath(), "not a pdf");

        pdf.export(report(List.of("A", "B"), List.of(Report.Row.of("x", 1L))), file);

        assertTrue(textOf(file, 1).contains("Developer workload"));
    }

    @Test
    void failsWithAnIOExceptionAndLeavesNoFileWhenTheFolderDoesNotExist() {
        File file = tempDir.resolve("missing-folder").resolve("report.pdf").toFile();

        assertThrows(IOException.class, () -> pdf.export(report(List.of("A", "B"), List.of()), file));

        assertFalse(file.exists());
    }

    @Test
    void writesThePdfFormat() {
        assertEquals(ExportFormat.PDF, pdf.format());
    }
}
