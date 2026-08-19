package com.dentaflow.service;

import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.InvoiceItem;
import com.dentaflow.domain.billing.Payment;
import com.dentaflow.domain.clinical.ClinicalFile;
import com.dentaflow.domain.clinical.ClinicalNote;
import com.dentaflow.domain.clinical.ClinicalNoteEditHistory;
import com.dentaflow.domain.patient.MedicalHistory;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.visit.VisitSummary;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.*;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * Service for exporting complete patient records as PDF for HEFRA compliance.
 * Includes demographics, medical history, clinical notes with edit history,
 * visit summaries, invoices, payments, and document list.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PatientExportService {

    private final PatientRepository patientRepository;
    private final MedicalHistoryRepository medicalHistoryRepository;
    private final ClinicalNoteRepository clinicalNoteRepository;
    private final ClinicalNoteEditHistoryRepository editHistoryRepository;
    private final VisitSummaryRepository visitSummaryRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClinicalFileRepository clinicalFileRepository;

    /**
     * Generates a complete patient record PDF.
     */
    public byte[] generatePatientRecordPdf(UUID patientId) throws IOException {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));

        MedicalHistory medicalHistory = medicalHistoryRepository.findByPatientId(patientId).orElse(null);
        List<ClinicalNote> clinicalNotes = clinicalNoteRepository.findByPatientId(patientId);
        List<VisitSummary> visitSummaries = visitSummaryRepository.findByPatient_IdOrderByCreatedAtDesc(patientId);
        List<Invoice> invoices = invoiceRepository.findByPatientIdOrderByCreatedAtDesc(patientId);
        List<ClinicalFile> documents = clinicalFileRepository.findByPatientIdOrderByCreatedAtDesc(patientId);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 40, 40, 55, 50);
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            document.open();

            // â”€â”€ Color palette â”€â”€
            java.awt.Color BRAND = new java.awt.Color(37, 99, 235);
            java.awt.Color DARK = new java.awt.Color(30, 41, 59);
            java.awt.Color MUTED = new java.awt.Color(100, 116, 139);
            java.awt.Color BORDER = new java.awt.Color(226, 232, 240);
            java.awt.Color SUCCESS = new java.awt.Color(22, 163, 74);
            java.awt.Color DANGER = new java.awt.Color(239, 68, 68);

            // â”€â”€ Fonts â”€â”€
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 24, BRAND);
            Font subTitleFont = FontFactory.getFont(FontFactory.HELVETICA, 11, MUTED);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, DARK);
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, BRAND);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, DARK);
            Font smallFont = FontFactory.getFont(FontFactory.HELVETICA, 9, MUTED);
            Font footerFont = FontFactory.getFont(FontFactory.HELVETICA, 8, MUTED);

            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
            DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm");

            // â”€â”€ 1. Header with Clinic Info â”€â”€
            addHeader(document, titleFont, subTitleFont, patient, dateFormatter, MUTED);

            // â”€â”€ 2. Patient Demographics â”€â”€
            addSectionDivider(document, BRAND);
            document.add(new Paragraph("PATIENT DEMOGRAPHICS", sectionFont));
            document.add(new Paragraph(" "));
            addPatientDemographics(document, patient, medicalHistory, headerFont, bodyFont, dateFormatter);

            // â”€â”€ 3. Medical History â”€â”€
            if (medicalHistory != null) {
                addSectionDivider(document, BRAND);
                document.add(new Paragraph("MEDICAL HISTORY", sectionFont));
                document.add(new Paragraph(" "));
                addMedicalHistory(document, medicalHistory, bodyFont);
            }

            // â”€â”€ 4. Clinical Notes (with edit history) â”€â”€
            if (!clinicalNotes.isEmpty()) {
                addSectionDivider(document, BRAND);
                document.add(new Paragraph("CLINICAL NOTES", sectionFont));
                document.add(new Paragraph(" "));
                for (ClinicalNote note : clinicalNotes) {
                    addClinicalNote(document, note, bodyFont, headerFont, smallFont, dateTimeFormatter, editHistoryRepository);
                    document.add(new Paragraph(" "));
                }
            }

            // â”€â”€ 5. Visit Summaries â”€â”€
            if (!visitSummaries.isEmpty()) {
                addSectionDivider(document, BRAND);
                document.add(new Paragraph("VISIT SUMMARIES", sectionFont));
                document.add(new Paragraph(" "));
                for (VisitSummary summary : visitSummaries) {
                    addVisitSummary(document, summary, bodyFont, headerFont, dateTimeFormatter);
                    document.add(new Paragraph(" "));
                }
            }

            // â”€â”€ 6. Invoices and Payments â”€â”€
            if (!invoices.isEmpty()) {
                addSectionDivider(document, BRAND);
                document.add(new Paragraph("INVOICES AND PAYMENTS", sectionFont));
                document.add(new Paragraph(" "));
                for (Invoice invoice : invoices) {
                    addInvoice(document, invoice, bodyFont, headerFont, smallFont, dateFormatter, SUCCESS, DANGER);
                    document.add(new Paragraph(" "));
                }
            }

            // â”€â”€ 7. Documents List â”€â”€
            if (!documents.isEmpty()) {
                addSectionDivider(document, BRAND);
                document.add(new Paragraph("ATTACHED DOCUMENTS", sectionFont));
                document.add(new Paragraph(" "));
                addDocumentsList(document, documents, bodyFont, headerFont, dateTimeFormatter);
            }

            // â”€â”€ Footer â”€â”€
            addFooter(document, footerFont, dateFormatter);

            document.close();
            return baos.toByteArray();
        } catch (DocumentException e) {
            log.error("Error generating patient record PDF", e);
            throw new IOException("Failed to generate PDF", e);
        }
    }

    private void addHeader(Document document, Font titleFont, Font subTitleFont, Patient patient, DateTimeFormatter dateFormatter, java.awt.Color MUTED) throws DocumentException {
        PdfPTable headerTable = new PdfPTable(2);
        headerTable.setWidthPercentage(100);
        headerTable.setWidths(new float[]{1f, 1f});

        PdfPCell clinicCell = new PdfPCell();
        clinicCell.setBorder(Rectangle.NO_BORDER);

        // Add clinic logo if available
        try {
            java.io.InputStream logoStream = getClass().getClassLoader().getResourceAsStream("static/components/michigan logo.png");
            if (logoStream != null) {
                byte[] logoBytes = logoStream.readAllBytes();
                Image logo = Image.getInstance(logoBytes);
                logo.scaleToFit(80f, 80f);
                PdfPCell logoCell = new PdfPCell(logo);
                logoCell.setBorder(Rectangle.NO_BORDER);
                logoCell.setPaddingBottom(5f);
                clinicCell.addElement(logoCell);
            }
        } catch (Exception e) {
            // Logo not found, continue without it
        }

        clinicCell.addElement(new Paragraph("Michigan Dental Clinic", titleFont));
        clinicCell.addElement(new Paragraph("Pantang-Abokobi Borla Road", subTitleFont));
        clinicCell.addElement(new Paragraph("Paraku Junction", subTitleFont));
        clinicCell.addElement(new Paragraph("Ghana Post: GE-032-0888", subTitleFont));
        clinicCell.addElement(new Paragraph("Email: michigandentalclinic@gmail.com", subTitleFont));
        clinicCell.addElement(new Paragraph("Phone: 0242789512", subTitleFont));
        headerTable.addCell(clinicCell);

        PdfPCell docTypeCell = new PdfPCell();
        docTypeCell.setBorder(Rectangle.NO_BORDER);
        docTypeCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        docTypeCell.addElement(new Paragraph("COMPLETE PATIENT RECORD", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, MUTED)));
        docTypeCell.addElement(new Paragraph("MRN: " + patient.getMrn(), subTitleFont));
        docTypeCell.addElement(new Paragraph("Generated: " + LocalDateTime.now().format(dateFormatter), subTitleFont));
        headerTable.addCell(docTypeCell);

        document.add(headerTable);
        document.add(new Paragraph(" "));

        LineSeparator topDivider = new LineSeparator();
        topDivider.setLineColor(new java.awt.Color(37, 99, 235));
        topDivider.setLineWidth(2f);
        document.add(new Chunk(topDivider));
        document.add(new Paragraph(" "));
    }

    private void addPatientDemographics(Document document, Patient patient, MedicalHistory medicalHistory, Font headerFont, Font bodyFont, DateTimeFormatter dateFormatter) throws DocumentException {
        PdfPTable infoTable = new PdfPTable(2);
        infoTable.setWidthPercentage(100);

        infoTable.addCell(createLabelCell("Full Name:", headerFont));
        infoTable.addCell(createValueCell(patient.getFullName(), bodyFont));

        infoTable.addCell(createLabelCell("Date of Birth:", headerFont));
        infoTable.addCell(createValueCell(patient.getDateOfBirth() != null ? patient.getDateOfBirth().format(dateFormatter) : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Gender:", headerFont));
        infoTable.addCell(createValueCell(patient.getGender() != null ? patient.getGender() : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Phone:", headerFont));
        infoTable.addCell(createValueCell(patient.getPhone(), bodyFont));

        infoTable.addCell(createLabelCell("Email:", headerFont));
        infoTable.addCell(createValueCell(patient.getEmail() != null ? patient.getEmail() : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Address:", headerFont));
        infoTable.addCell(createValueCell(patient.getAddress() != null ? patient.getAddress() : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Nationality:", headerFont));
        infoTable.addCell(createValueCell(patient.getNationality() != null ? patient.getNationality() : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Occupation:", headerFont));
        infoTable.addCell(createValueCell(patient.getOccupation() != null ? patient.getOccupation() : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Emergency Contact:", headerFont));
        infoTable.addCell(createValueCell(patient.getEmergencyContact() != null ? patient.getEmergencyContact() : "N/A", bodyFont));

        infoTable.addCell(createLabelCell("Contact Preference:", headerFont));
        infoTable.addCell(createValueCell(patient.getContactPreference() != null ? patient.getContactPreference().name() : "PHONE", bodyFont));

        infoTable.addCell(createLabelCell("Registered:", headerFont));
        infoTable.addCell(createValueCell(patient.getCreatedAt() != null ? patient.getCreatedAt().format(dateFormatter) : "N/A", bodyFont));

        document.add(infoTable);
    }

    private void addMedicalHistory(Document document, MedicalHistory medicalHistory, Font bodyFont) throws DocumentException {
        PdfPTable medTable = new PdfPTable(2);
        medTable.setWidthPercentage(100);

        medTable.addCell(createLabelCell("Allergies:", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new java.awt.Color(30, 41, 59))));
        medTable.addCell(createValueCell(medicalHistory.getAllergies() != null ? medicalHistory.getAllergies() : "None reported", bodyFont));

        medTable.addCell(createLabelCell("Underlying Conditions:", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new java.awt.Color(30, 41, 59))));
        medTable.addCell(createValueCell(medicalHistory.getUnderlyingConditions() != null ? medicalHistory.getUnderlyingConditions() : "None reported", bodyFont));

        medTable.addCell(createLabelCell("Current Medications:", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new java.awt.Color(30, 41, 59))));
        medTable.addCell(createValueCell(medicalHistory.getCurrentMedications() != null ? medicalHistory.getCurrentMedications() : "None reported", bodyFont));

        document.add(medTable);
    }

    private void addClinicalNote(Document document, ClinicalNote note, Font bodyFont, Font headerFont, Font smallFont, DateTimeFormatter dateTimeFormatter, ClinicalNoteEditHistoryRepository editHistoryRepository) throws DocumentException {
        document.add(new Paragraph("Appointment: " + note.getAppointment().getStartTime().format(dateTimeFormatter), headerFont));
        document.add(new Paragraph("Dentist: " + note.getAppointment().getDentist().getFullName(), smallFont));
        document.add(new Paragraph("Created: " + note.getCreatedAt().format(dateTimeFormatter), smallFont));

        if (note.getUpdatedAt() != null) {
            document.add(new Paragraph("Last Modified: " + note.getUpdatedAt().format(dateTimeFormatter) + " by " + note.getUpdatedBy(), smallFont));
        }

        document.add(new Paragraph(" "));

        // Add note content
        String content = note.getNotesContent() != null ? note.getNotesContent() : "No content";
        String[] lines = content.split("\n");
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                document.add(new Paragraph(line, bodyFont));
            }
        }

        // Add edit history if any
        List<ClinicalNoteEditHistory> editHistory = editHistoryRepository.findByClinicalNoteIdOrderByEditedAtDesc(note.getId());
        if (!editHistory.isEmpty()) {
            document.add(new Paragraph(" "));
            document.add(new Paragraph("Edit History (" + editHistory.size() + " edits):", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new java.awt.Color(239, 68, 68))));
            for (ClinicalNoteEditHistory edit : editHistory) {
                document.add(new Paragraph("- " + edit.getEditedAt().format(dateTimeFormatter) + " by " + edit.getEditedBy() + ": " + edit.getEditReason(), smallFont));
            }
        }
    }

    private void addVisitSummary(Document document, VisitSummary summary, Font bodyFont, Font headerFont, DateTimeFormatter dateTimeFormatter) throws DocumentException {
        document.add(new Paragraph("Visit Summary - " + summary.getCreatedAt().format(dateTimeFormatter), headerFont));
        document.add(new Paragraph(" "));

        PdfPTable summaryTable = new PdfPTable(2);
        summaryTable.setWidthPercentage(100);

        if (summary.getPresentingComplaint() != null) {
            summaryTable.addCell(createLabelCell("Presenting Complaint:", headerFont));
            summaryTable.addCell(createValueCell(summary.getPresentingComplaint(), bodyFont));
        }

        if (summary.getDiagnosisSummary() != null) {
            summaryTable.addCell(createLabelCell("Diagnosis:", headerFont));
            summaryTable.addCell(createValueCell(summary.getDiagnosisSummary(), bodyFont));
        }

        if (summary.getProceduresPerformed() != null) {
            summaryTable.addCell(createLabelCell("Procedures Performed:", headerFont));
            summaryTable.addCell(createValueCell(summary.getProceduresPerformed(), bodyFont));
        }

        if (summary.getFollowUpInstructions() != null) {
            summaryTable.addCell(createLabelCell("Follow-up Instructions:", headerFont));
            summaryTable.addCell(createValueCell(summary.getFollowUpInstructions(), bodyFont));
        }

        if (summary.getMedicationInstructions() != null) {
            summaryTable.addCell(createLabelCell("Medications:", headerFont));
            summaryTable.addCell(createValueCell(summary.getMedicationInstructions(), bodyFont));
        }

        if (summary.getHomeCareTips() != null) {
            summaryTable.addCell(createLabelCell("Home Care Tips:", headerFont));
            summaryTable.addCell(createValueCell(summary.getHomeCareTips(), bodyFont));
        }

        if (summary.getAdditionalNotes() != null) {
            summaryTable.addCell(createLabelCell("Additional Notes:", headerFont));
            summaryTable.addCell(createValueCell(summary.getAdditionalNotes(), bodyFont));
        }

        document.add(summaryTable);
    }

    private void addInvoice(Document document, Invoice invoice, Font bodyFont, Font headerFont, Font smallFont, DateTimeFormatter dateFormatter, java.awt.Color SUCCESS, java.awt.Color DANGER) throws DocumentException {
        document.add(new Paragraph("Invoice: " + invoice.getInvoiceNumber() + " | Date: " + invoice.getCreatedAt().format(dateFormatter), headerFont));
        document.add(new Paragraph("Due Date: " + (invoice.getDueDate() != null ? invoice.getDueDate().format(dateFormatter) : "N/A"), smallFont));
        
        Font statusFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, invoice.getStatus() == Invoice.Status.PAID ? SUCCESS : DANGER);
        document.add(new Paragraph("Status: " + invoice.getStatus().name(), statusFont));
        document.add(new Paragraph(" "));

        PdfPTable itemTable = new PdfPTable(3);
        itemTable.setWidthPercentage(100);
        itemTable.setWidths(new float[]{3f, 1f, 1f});

        itemTable.addCell(createLabelCell("Description", headerFont));
        itemTable.addCell(createLabelCell("Qty", headerFont));
        itemTable.addCell(createLabelCell("Total Price", headerFont));

        for (InvoiceItem item : invoice.getItems()) {
            itemTable.addCell(createValueCell(item.getDescription(), bodyFont));
            itemTable.addCell(createValueCell(String.valueOf(item.getQuantity()), bodyFont));
            itemTable.addCell(createValueCell("GH¢ " + item.getTotalPrice(), bodyFont));
        }

        document.add(itemTable);

        Paragraph totals = new Paragraph("Subtotal: GH¢ " + invoice.getSubTotal() + 
                " | Discount: GH¢ " + invoice.getDiscountAmount() + 
                " | Grand Total: GH¢ " + invoice.getGrandTotal() + 
                " | Balance Due: GH¢ " + invoice.getBalanceDue(), bodyFont);
        totals.setAlignment(Element.ALIGN_RIGHT);
        document.add(totals);
    }

    private void addDocumentsList(Document document, List<ClinicalFile> documents, Font bodyFont, Font headerFont, DateTimeFormatter dateTimeFormatter) throws DocumentException {
        PdfPTable docTable = new PdfPTable(3);
        docTable.setWidthPercentage(100);
        docTable.setWidths(new float[]{2f, 1f, 1f});

        docTable.addCell(createLabelCell("File Name", headerFont));
        docTable.addCell(createLabelCell("Category", headerFont));
        docTable.addCell(createLabelCell("Uploaded At", headerFont));

        for (ClinicalFile file : documents) {
            docTable.addCell(createValueCell(file.getOriginalFilename(), bodyFont));
            docTable.addCell(createValueCell(file.getCategory().name(), bodyFont));
            docTable.addCell(createValueCell(file.getCreatedAt().format(dateTimeFormatter), bodyFont));
        }

        document.add(docTable);
    }

    private void addFooter(Document document, Font footerFont, DateTimeFormatter dateFormatter) throws DocumentException {
        document.add(new Paragraph(" "));
        LineSeparator footerDivider = new LineSeparator();
        footerDivider.setLineColor(new java.awt.Color(226, 232, 240));
        footerDivider.setLineWidth(1f);
        document.add(new Chunk(footerDivider));

        Paragraph footer = new Paragraph("Michigan Dental Clinic - Complete Patient Record | Generated on: " + LocalDateTime.now().format(dateFormatter), footerFont);
        footer.setAlignment(Element.ALIGN_CENTER);
        document.add(footer);

        Paragraph devCredit = new Paragraph("Developed by Ebentechnologiesgh@gmail.com", FontFactory.getFont(FontFactory.HELVETICA, 7, new java.awt.Color(100, 116, 139)));
        devCredit.setAlignment(Element.ALIGN_CENTER);
        document.add(devCredit);
    }

    private void addSectionDivider(Document document, java.awt.Color BRAND) throws DocumentException {
        document.add(new Paragraph(" "));
        LineSeparator sep = new LineSeparator();
        sep.setLineColor(BRAND);
        sep.setLineWidth(1.5f);
        document.add(new Chunk(sep));
        document.add(new Paragraph(" "));
    }

    private PdfPCell createLabelCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorderColor(new java.awt.Color(226, 232, 240));
        cell.setPadding(6f);
        cell.setBackgroundColor(new java.awt.Color(248, 250, 252));
        return cell;
    }

    private PdfPCell createValueCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "N/A", font));
        cell.setBorderColor(new java.awt.Color(226, 232, 240));
        cell.setPadding(6f);
        return cell;
    }
}
