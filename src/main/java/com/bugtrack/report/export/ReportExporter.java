package com.bugtrack.report.export;

import com.bugtrack.report.ExportFormat;
import com.bugtrack.report.Report;
import java.io.File;
import java.io.IOException;

/**
 * Writes a {@link Report} to a file in one format (Strategy pattern). A new format is one more implementation of
 * this interface; {@link com.bugtrack.report.ReportService} does not change.
 */
public interface ReportExporter {

    /**
     * Returns the format this exporter writes.
     *
     * @return the format
     */
    ExportFormat format();

    /**
     * Writes the report to a file, replacing it if it exists. If writing fails, no partial file is left behind.
     *
     * @param report the report to write
     * @param target the file to create; its folder must exist
     * @throws IOException if the file cannot be written
     */
    void export(Report report, File target) throws IOException;
}
