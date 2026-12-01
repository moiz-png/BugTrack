package com.bugtrack.report.export;

import com.bugtrack.report.ExportFormat;
import com.bugtrack.report.Report;
import com.opencsv.CSVWriter;
import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Exports a report as a CSV file using OpenCSV (FR-33).
 *
 * <p>The file holds only the table: a header row and one row per report row, so it can be opened in a
 * spreadsheet or loaded by another program. It is UTF-8, uses commas, and quotes a field only when it has to.
 * A label that starts with {@code =}, {@code +}, {@code -} or {@code @} is prefixed with an apostrophe so a
 * spreadsheet cannot run it as a formula.</p>
 */
public class CsvExportStrategy implements ReportExporter {

    @Override
    public ExportFormat format() {
        return ExportFormat.CSV;
    }

    @Override
    public void export(Report report, File target) throws IOException {
        try (Writer out = new OutputStreamWriter(Files.newOutputStream(target.toPath()), StandardCharsets.UTF_8);
             CSVWriter csv = new CSVWriter(out, CSVWriter.DEFAULT_SEPARATOR, CSVWriter.DEFAULT_QUOTE_CHARACTER,
                     CSVWriter.DEFAULT_ESCAPE_CHARACTER, "\r\n")) {
            csv.writeNext(report.columns().stream().map(CsvExportStrategy::safe).toArray(String[]::new), false);
            for (Report.Row row : report.rows()) {
                List<String> cells = new ArrayList<>();
                cells.add(safe(row.label()));
                row.values().forEach(value -> cells.add(Report.format(value)));
                csv.writeNext(cells.toArray(String[]::new), false);
            }
            if (csv.checkError()) {
                throw new IOException("Could not write " + target);
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(target.toPath());
            throw e;
        }
    }

    /** Stops a spreadsheet from treating text as a formula (CSV injection). */
    private static String safe(String text) {
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            return "'" + text;
        }
        return text;
    }
}
