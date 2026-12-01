package com.bugtrack.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.dao.hibernate.HibernateUserRepository;
import com.bugtrack.dao.jdbc.JdbcReportDao;
import com.bugtrack.domain.User;
import com.bugtrack.report.export.CsvExportStrategy;
import com.bugtrack.report.export.PdfExportStrategy;
import com.bugtrack.testsupport.DatabaseTestBase;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The whole chain on the seed data: database, ReportDao, ReportService and both exporters. */
class ReportEndToEndTest extends DatabaseTestBase {

    @TempDir
    Path tempDir;

    private ReportService service;
    private User admin;
    private User developer;
    private User tester;

    @BeforeEach
    void createService() {
        service = new ReportService(new JdbcReportDao(connections),
                List.of(new CsvExportStrategy(), new PdfExportStrategy()));
        HibernateUserRepository users = new HibernateUserRepository(sessionFactory);
        admin = users.findById(1).orElseThrow();
        developer = users.findById(2).orElseThrow();
        tester = users.findById(4).orElseThrow();
    }

    @Test
    void theAdminSeesAllTwelveBugsInTheStatusReport() {
        Report report = service.generate(ReportType.BUGS_BY_STATUS, admin);

        Map<String, Long> chart = report.chartValues();
        assertEquals(8, chart.size());
        assertEquals(12, chart.values().stream().mapToLong(Long::longValue).sum());
        assertEquals(2L, chart.get("New"));
        assertEquals(0L, chart.get("Resolved"));
    }

    @Test
    void aDeveloperSeesOnlyTheirOwnFiveBugs() {
        Report report = service.generate(ReportType.BUGS_BY_STATUS, developer);

        assertEquals(5, report.chartValues().values().stream().mapToLong(Long::longValue).sum());
        assertEquals("Ali Raza (Developer)", report.generatedFor());
    }

    @Test
    void aQaTesterSeesOnlyTheBugsTheyReported() {
        Report report = service.generate(ReportType.BUGS_BY_STATUS, tester);

        // Hina reported bugs 1, 2, 4, 6, 7, 10, 12
        assertEquals(7, report.chartValues().values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void aDeveloperWorkloadReportForADeveloperListsOnlyThem() {
        Report report = service.generate(ReportType.DEVELOPER_WORKLOAD, developer);

        assertEquals(1, report.rows().size());
        assertEquals("Ali Raza", report.rows().get(0).label());
    }

    @Test
    void everyReportCanBeExportedToCsvAndPdf() throws Exception {
        for (ReportType type : ReportType.values()) {
            Report report = service.generate(type, admin);
            for (ExportFormat format : ExportFormat.values()) {
                File file = tempDir.resolve(type.name() + format.extension()).toFile();

                service.export(report, format, file);

                assertTrue(file.length() > 0, type + " as " + format + " is empty");
            }
        }
    }

    @Test
    void theCsvOfTheStatusReportMatchesTheDatabase() throws Exception {
        Report report = service.generate(ReportType.BUGS_BY_STATUS, admin);
        File file = tempDir.resolve("status.csv").toFile();

        service.export(report, ExportFormat.CSV, file);

        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        assertEquals("Status,Bugs", lines.get(0));
        assertEquals("New,2", lines.get(1));
        assertEquals("Rejected / Duplicate,1", lines.get(8));
        assertEquals(9, lines.size());
    }

    @Test
    void thePdfOfTheQualitySummaryShowsTheFigures() throws Exception {
        Report report = service.generate(ReportType.QUALITY_SUMMARY, admin);
        File file = tempDir.resolve("quality.pdf").toFile();

        service.export(report, ExportFormat.PDF, file);

        PdfReader reader = new PdfReader(file.getPath());
        try {
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertTrue(text.contains("Quality summary"), text);
            assertTrue(text.contains("Total bugs"), text);
            assertTrue(text.contains("Average resolution time (hours)"), text);
            assertTrue(text.contains("13"), text);
            assertTrue(text.contains("8.3"), text);
        } finally {
            reader.close();
        }
    }
}
