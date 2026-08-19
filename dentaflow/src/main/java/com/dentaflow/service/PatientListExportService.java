package com.dentaflow.service;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.repository.InvoiceRepository;
import com.dentaflow.repository.PatientRepository;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * Service for exporting patient lists to Excel and PDF for HEFRA compliance.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PatientListExportService {

    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final InvoiceRepository invoiceRepository;

    /**
     * Export patient list to Excel (.xlsx)
     * Columns: MRN, Full Name, Phone, Gender, Date of Birth, Last Visit Date, Total Visits, Outstanding Balance
     */
    public byte[] exportToExcel(List<UUID> patientIds) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Patient List");

            // Header row styling
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 11);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            // Data row styling
            CellStyle dataStyle = workbook.createCellStyle();
            Font dataFont = workbook.createFont();
            dataFont.setFontHeightInPoints((short) 10);
            dataStyle.setFont(dataFont);
            dataStyle.setBorderTop(BorderStyle.THIN);
            dataStyle.setBorderBottom(BorderStyle.THIN);
            dataStyle.setBorderLeft(BorderStyle.THIN);
            dataStyle.setBorderRight(BorderStyle.THIN);
            dataStyle.setWrapText(true);

            // Create header row
            Row headerRow = sheet.createRow(0);
            String[] headers = {"MRN", "Full Name", "Phone", "Gender", "Date of Birth", "Last Visit Date", "Total Visits", "Outstanding Balance"};
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.setColumnWidth(i, 4000);
            }

            // Data rows
            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
            int rowNum = 1;

            for (UUID patientId : patientIds) {
                Patient patient = patientRepository.findById(patientId).orElse(null);
                if (patient == null || patient.isDeleted()) continue;

                Row row = sheet.createRow(rowNum++);

                // MRN
                Cell mrnCell = row.createCell(0);
                mrnCell.setCellValue(patient.getMrn() != null ? patient.getMrn() : "N/A");
                mrnCell.setCellStyle(dataStyle);

                // Full Name
                Cell nameCell = row.createCell(1);
                nameCell.setCellValue(patient.getFullName());
                nameCell.setCellStyle(dataStyle);

                // Phone
                Cell phoneCell = row.createCell(2);
                phoneCell.setCellValue(patient.getPhone());
                phoneCell.setCellStyle(dataStyle);

                // Gender
                Cell genderCell = row.createCell(3);
                genderCell.setCellValue(patient.getGender() != null ? patient.getGender() : "N/A");
                genderCell.setCellStyle(dataStyle);

                // Date of Birth
                Cell dobCell = row.createCell(4);
                dobCell.setCellValue(patient.getDateOfBirth() != null ? patient.getDateOfBirth().format(dateFormatter) : "N/A");
                dobCell.setCellStyle(dataStyle);

                // Last Visit Date
                List<Appointment> appointments = appointmentRepository.findByPatientIdOrderByStartTimeDesc(patientId);
                LocalDate lastVisit = appointments.stream()
                        .filter(a -> a.getStatus() == Appointment.Status.COMPLETED)
                        .map(Appointment::getStartTime)
                        .map(LocalDateTime::toLocalDate)
                        .max(LocalDate::compareTo)
                        .orElse(null);
                Cell lastVisitCell = row.createCell(5);
                lastVisitCell.setCellValue(lastVisit != null ? lastVisit.format(dateFormatter) : "No visits");
                lastVisitCell.setCellStyle(dataStyle);

                // Total Visits
                long totalVisits = appointments.stream()
                        .filter(a -> a.getStatus() == Appointment.Status.COMPLETED)
                        .count();
                Cell visitsCell = row.createCell(6);
                visitsCell.setCellValue(totalVisits);
                visitsCell.setCellStyle(dataStyle);

                // Outstanding Balance
                List<Invoice> invoices = invoiceRepository.findByPatientIdOrderByCreatedAtDesc(patientId);
                BigDecimal outstandingBalance = invoices.stream()
                        .filter(inv -> inv.getStatus() != Invoice.Status.CANCELLED && inv.getStatus() != Invoice.Status.DRAFT)
                        .map(Invoice::getBalanceDue)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                Cell balanceCell = row.createCell(7);
                balanceCell.setCellValue("₵" + outstandingBalance.toString());
                balanceCell.setCellStyle(dataStyle);
            }

            workbook.write(baos);
            return baos.toByteArray();
        }
    }

    /**
     * Export patient list to PDF
     * Columns: MRN, Full Name, Phone, Gender, Date of Birth, Last Visit Date, Total Visits, Outstanding Balance
     */
    public byte[] exportToPdf(List<UUID> patientIds) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 30, 30, 40, 40);
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            document.open();

            // ── Color palette ──
            java.awt.Color BRAND = new java.awt.Color(37, 99, 235);
            java.awt.Color DARK = new java.awt.Color(30, 41, 59);
            java.awt.Color MUTED = new java.awt.Color(100, 116, 139);
            java.awt.Color BORDER = new java.awt.Color(226, 232, 240);
            java.awt.Color HEADER_BG = new java.awt.Color(241, 245, 249);

            // ── Fonts ──
            com.lowagie.text.Font titleFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 18, BRAND);
            com.lowagie.text.Font headerFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 10, DARK);
            com.lowagie.text.Font bodyFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA, 9, DARK);
            com.lowagie.text.Font footerFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA, 8, MUTED);

            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");

            // ── Header ──
            Paragraph title = new Paragraph("Patient List Report", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);

            Paragraph subtitle = new Paragraph("Generated on " + LocalDate.now().format(dateFormatter), footerFont);
            subtitle.setAlignment(Element.ALIGN_CENTER);
            document.add(subtitle);

            document.add(new Paragraph(" "));

            LineSeparator divider = new LineSeparator();
            divider.setLineColor(BRAND);
            divider.setLineWidth(1f);
            document.add(new Chunk(divider));

            document.add(new Paragraph(" "));

            // ── Table ──
            PdfPTable table = new PdfPTable(8);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1.2f, 2f, 1.5f, 0.8f, 1.2f, 1.2f, 0.8f, 1.2f});

            // Header row
            String[] headers = {"MRN", "Full Name", "Phone", "Gender", "Date of Birth", "Last Visit", "Visits", "Balance"};
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(header, headerFont));
                cell.setBackgroundColor(HEADER_BG);
                cell.setBorderColor(BORDER);
                cell.setPadding(5f);
                table.addCell(cell);
            }

            // Data rows
            for (UUID patientId : patientIds) {
                Patient patient = patientRepository.findById(patientId).orElse(null);
                if (patient == null || patient.isDeleted()) continue;

                table.addCell(createDataCell(patient.getMrn() != null ? patient.getMrn() : "N/A", bodyFont));
                table.addCell(createDataCell(patient.getFullName(), bodyFont));
                table.addCell(createDataCell(patient.getPhone(), bodyFont));
                table.addCell(createDataCell(patient.getGender() != null ? patient.getGender() : "N/A", bodyFont));
                table.addCell(createDataCell(patient.getDateOfBirth() != null ? patient.getDateOfBirth().format(dateFormatter) : "N/A", bodyFont));

                List<Appointment> appointments = appointmentRepository.findByPatientIdOrderByStartTimeDesc(patientId);
                LocalDate lastVisit = appointments.stream()
                        .filter(a -> a.getStatus() == Appointment.Status.COMPLETED)
                        .map(Appointment::getStartTime)
                        .map(LocalDateTime::toLocalDate)
                        .max(LocalDate::compareTo)
                        .orElse(null);
                table.addCell(createDataCell(lastVisit != null ? lastVisit.format(dateFormatter) : "No visits", bodyFont));

                long totalVisits = appointments.stream()
                        .filter(a -> a.getStatus() == Appointment.Status.COMPLETED)
                        .count();
                table.addCell(createDataCell(String.valueOf(totalVisits), bodyFont));

                List<Invoice> invoices = invoiceRepository.findByPatientIdOrderByCreatedAtDesc(patientId);
                BigDecimal outstandingBalance = invoices.stream()
                        .filter(inv -> inv.getStatus() != Invoice.Status.CANCELLED && inv.getStatus() != Invoice.Status.DRAFT)
                        .map(Invoice::getBalanceDue)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                table.addCell(createDataCell("₵" + outstandingBalance.toString(), bodyFont));
            }

            document.add(table);

            // ── Footer ──
            document.add(new Paragraph(" "));
            LineSeparator footerDivider = new LineSeparator();
            footerDivider.setLineColor(BORDER);
            footerDivider.setLineWidth(1f);
            document.add(new Chunk(footerDivider));

            Paragraph footer = new Paragraph("Total Patients: " + patientIds.size() + " | Confidential Document", footerFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            document.add(footer);

            Paragraph devCredit = new Paragraph("Developed by Ebentechnologiesgh@gmail.com", com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA, 7, MUTED));
            devCredit.setAlignment(Element.ALIGN_CENTER);
            document.add(devCredit);

            document.close();
            return baos.toByteArray();
        } catch (DocumentException e) {
            log.error("Error generating patient list PDF", e);
            throw new IOException("Failed to generate PDF", e);
        }
    }

    private PdfPCell createDataCell(String text, com.lowagie.text.Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "N/A", font));
        cell.setBorderColor(new java.awt.Color(226, 232, 240));
        cell.setPadding(4f);
        return cell;
    }
}
