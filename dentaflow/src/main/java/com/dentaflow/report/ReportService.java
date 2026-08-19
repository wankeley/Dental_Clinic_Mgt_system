package com.dentaflow.report;

import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * PDF report generation service using OpenPDF.
 * Provides reusable methods for creating professional PDF reports.
 */
@Service
@Slf4j
public class ReportService {

    private static final Font TITLE_FONT = new Font(Font.HELVETICA, 18, Font.BOLD, new Color(44, 62, 80));
    private static final Font SUBTITLE_FONT = new Font(Font.HELVETICA, 12, Font.NORMAL, new Color(127, 140, 141));
    private static final Font HEADER_FONT = new Font(Font.HELVETICA, 10, Font.BOLD, Color.WHITE);
    private static final Font CELL_FONT = new Font(Font.HELVETICA, 9, Font.NORMAL, new Color(44, 62, 80));
    private static final Color HEADER_BG = new Color(52, 73, 94);
    private static final Color ALT_ROW_BG = new Color(236, 240, 241);

    /**
     * Generate a PDF report with a title, subtitle, and table data.
     *
     * @param title     Report title
     * @param subtitle  Report subtitle (e.g., date range)
     * @param headers   Column headers
     * @param rows      Table data — each inner list is one row
     * @return PDF bytes
     */
    public byte[] generateTableReport(String title, String subtitle, String[] headers, List<String[]> rows) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 36, 36, 54, 36);
            PdfWriter.getInstance(document, baos);
            document.open();

            // Title
            Paragraph titlePara = new Paragraph(title, TITLE_FONT);
            titlePara.setAlignment(Element.ALIGN_CENTER);
            titlePara.setSpacingAfter(4);
            document.add(titlePara);

            // Subtitle
            if (subtitle != null && !subtitle.isEmpty()) {
                Paragraph subtitlePara = new Paragraph(subtitle, SUBTITLE_FONT);
                subtitlePara.setAlignment(Element.ALIGN_CENTER);
                subtitlePara.setSpacingAfter(20);
                document.add(subtitlePara);
            }

            // Table
            PdfPTable table = new PdfPTable(headers.length);
            table.setWidthPercentage(100);

            // Header row
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, HEADER_FONT));
                cell.setBackgroundColor(HEADER_BG);
                cell.setPadding(8);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cell);
            }

            // Data rows
            for (int i = 0; i < rows.size(); i++) {
                String[] row = rows.get(i);
                for (String value : row) {
                    PdfPCell cell = new PdfPCell(new Phrase(value != null ? value : "", CELL_FONT));
                    if (i % 2 == 1) {
                        cell.setBackgroundColor(ALT_ROW_BG);
                    }
                    cell.setPadding(6);
                    table.addCell(cell);
                }
            }

            document.add(table);
            document.close();

            log.info("Generated PDF report: '{}' with {} rows", title, rows.size());
            return baos.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("Failed to generate PDF report: " + e.getMessage(), e);
        }
    }
}
