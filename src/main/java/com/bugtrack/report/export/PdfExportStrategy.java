package com.bugtrack.report.export;

import com.bugtrack.report.ExportFormat;
import com.bugtrack.report.Report;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Exports a report as a printable PDF using OpenPDF (FR-33): the title, who it was generated for and when, then
 * the table. A long table continues on the next page and repeats its header row.
 *
 * <p>The standard PDF fonts are used, so characters outside Latin-1 may not print.</p>
 */
public class PdfExportStrategy implements ReportExporter {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);
    private static final Color HEADER_BACKGROUND = new Color(0x2F, 0x4F, 0x6F);
    private static final Color STRIPE = new Color(0xF2, 0xF5, 0xF8);
    private static final Color BORDER = new Color(0xC8, 0xD0, 0xD8);

    @Override
    public ExportFormat format() {
        return ExportFormat.PDF;
    }

    @Override
    public void export(Report report, File target) throws IOException {
        try (OutputStream out = Files.newOutputStream(target.toPath())) {
            Document document = new Document(PageSize.A4, 48, 48, 54, 54);
            PdfWriter.getInstance(document, out);
            document.addTitle(report.title());
            document.addCreator("BugTrack");
            document.open();
            try {
                writeHeading(document, report);
                document.add(buildTable(report));
            } finally {
                document.close();
            }
        } catch (DocumentException e) {
            Files.deleteIfExists(target.toPath());
            throw new IOException("Could not create the PDF: " + e.getMessage(), e);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(target.toPath());
            throw e;
        }
    }

    private static void writeHeading(Document document, Report report) throws DocumentException {
        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, Color.BLACK);
        Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
        Paragraph title = new Paragraph(report.title(), titleFont);
        title.setSpacingAfter(4);
        document.add(title);
        Paragraph meta = new Paragraph("Generated " + report.generatedAt().format(STAMP)
                + " for " + report.generatedFor(), metaFont);
        meta.setSpacingAfter(16);
        document.add(meta);
    }

    private static PdfPTable buildTable(Report report) throws DocumentException {
        int columns = report.columns().size();
        PdfPTable table = new PdfPTable(columns);
        table.setWidthPercentage(100);
        float[] widths = new float[columns];
        widths[0] = 3f;
        for (int i = 1; i < columns; i++) {
            widths[i] = 1.2f;
        }
        table.setWidths(widths);
        table.setHeaderRows(1);

        Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);
        for (int i = 0; i < columns; i++) {
            PdfPCell cell = new PdfPCell(new Phrase(report.columns().get(i), headerFont));
            cell.setBackgroundColor(HEADER_BACKGROUND);
            cell.setHorizontalAlignment(i == 0 ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            style(cell);
            table.addCell(cell);
        }

        Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.BLACK);
        boolean stripe = false;
        for (Report.Row row : report.rows()) {
            table.addCell(bodyCell(row.label(), Element.ALIGN_LEFT, bodyFont, stripe));
            for (Number value : row.values()) {
                table.addCell(bodyCell(Report.format(value), Element.ALIGN_RIGHT, bodyFont, stripe));
            }
            stripe = !stripe;
        }
        if (report.rows().isEmpty()) {
            PdfPCell empty = new PdfPCell(new Phrase("No data for this report.", bodyFont));
            empty.setColspan(columns);
            style(empty);
            table.addCell(empty);
        }
        return table;
    }

    private static PdfPCell bodyCell(String text, int alignment, Font font, boolean stripe) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(alignment);
        if (stripe) {
            cell.setBackgroundColor(STRIPE);
        }
        style(cell);
        return cell;
    }

    private static void style(PdfPCell cell) {
        cell.setPadding(6);
        cell.setBorderColor(BORDER);
        cell.setBorder(Rectangle.BOX);
    }
}
