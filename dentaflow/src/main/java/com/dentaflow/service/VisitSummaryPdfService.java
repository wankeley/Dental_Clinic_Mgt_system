package com.dentaflow.service;

import com.dentaflow.domain.visit.VisitSummary;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.VisitSummaryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Element;
import com.lowagie.text.Rectangle;
import com.lowagie.text.Chunk;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VisitSummaryPdfService {

    private final VisitSummaryRepository visitSummaryRepository;

    public byte[] generatePdf(String id) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResourceNotFoundException("VisitSummary", "id", id);
        }

        VisitSummary vs = visitSummaryRepository.findById(uuid)
                .orElseThrow(() -> new ResourceNotFoundException("VisitSummary", "id", id));

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document();
            PdfWriter.getInstance(doc, baos);
            doc.open();

            // Colors
            java.awt.Color BRAND = new java.awt.Color(37, 99, 235); // Blue
            java.awt.Color DARK = new java.awt.Color(30, 41, 59);
            java.awt.Color MUTED = new java.awt.Color(100, 116, 139);
            java.awt.Color LIGHT_BG = new java.awt.Color(248, 250, 252);
            java.awt.Color BORDER_COLOR = new java.awt.Color(226, 232, 240);

            // Fonts
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, BRAND);
            Font docTypeFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, MUTED);
            Font sectionTitleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, BRAND);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, MUTED);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, DARK);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, DARK);
            Font footerFont = FontFactory.getFont(FontFactory.HELVETICA, 8, MUTED);

            DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

            // --- HEADER SECTION ---
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{3f, 1f});

            PdfPCell clinicCell = new PdfPCell();
            clinicCell.setBorder(Rectangle.NO_BORDER);
            clinicCell.addElement(new Paragraph("Michigan Dental Clinic", titleFont));
            clinicCell.addElement(new Paragraph("Pantang-Abokobi Borla Road | Paraku Junction", labelFont));
            clinicCell.addElement(new Paragraph("GE-032-0888 | Phone: 0242789512", labelFont));
            headerTable.addCell(clinicCell);

            // Add logo if exists
            try (InputStream logoStream = getClass().getClassLoader().getResourceAsStream("static/components/michigan logo.png")) {
                if (logoStream != null) {
                    byte[] logoBytes = logoStream.readAllBytes();
                    com.lowagie.text.Image logo = com.lowagie.text.Image.getInstance(logoBytes);
                    logo.scaleToFit(70f, 70f);
                    PdfPCell logoCell = new PdfPCell(logo);
                    logoCell.setBorder(Rectangle.NO_BORDER);
                    logoCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    headerTable.addCell(logoCell);
                } else {
                    PdfPCell rightCell = new PdfPCell();
                    rightCell.setBorder(Rectangle.NO_BORDER);
                    rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    Paragraph pLabel = new Paragraph("VISIT SUMMARY", docTypeFont);
                    pLabel.setAlignment(Element.ALIGN_RIGHT);
                    rightCell.addElement(pLabel);
                    headerTable.addCell(rightCell);
                }
            } catch (Exception e) {
                PdfPCell rightCell = new PdfPCell();
                rightCell.setBorder(Rectangle.NO_BORDER);
                rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                Paragraph pLabel = new Paragraph("VISIT SUMMARY", docTypeFont);
                pLabel.setAlignment(Element.ALIGN_RIGHT);
                rightCell.addElement(pLabel);
                headerTable.addCell(rightCell);
            }
            doc.add(headerTable);

            // Divider Line
            LineSeparator separator = new LineSeparator(1.5f, 100, BRAND, Element.ALIGN_CENTER, -5);
            doc.add(separator);
            doc.add(new Paragraph(" "));

            // --- VISIT DETAILS GRID ---
            PdfPTable detailsTable = new PdfPTable(2);
            detailsTable.setWidthPercentage(100);
            detailsTable.setWidths(new float[]{1f, 1f});
            detailsTable.setSpacingAfter(15);

            String patientName = vs.getPatient() != null ? vs.getPatient().getFullName() : "-";
            String apptDate = vs.getAppointment() != null && vs.getAppointment().getStartTime() != null ? vs.getAppointment().getStartTime().format(df) : "-";
            String dentist = vs.getAppointment() != null && vs.getAppointment().getDentist() != null ? vs.getAppointment().getDentist().getFullName() : "-";
            String generatedDate = vs.getCreatedAt() != null ? vs.getCreatedAt().format(df) : "-";

            addStyledCell(detailsTable, "Patient Name:", patientName, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);
            addStyledCell(detailsTable, "Attending Dentist:", "Dr. " + dentist, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);
            addStyledCell(detailsTable, "Appointment Date:", apptDate, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);
            addStyledCell(detailsTable, "Summary Issued:", generatedDate, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);

            doc.add(detailsTable);
            doc.add(new Paragraph(" "));

            // --- PRESENTING COMPLAINT ---
            if (vs.getPresentingComplaint() != null && !vs.getPresentingComplaint().trim().isEmpty()) {
                Paragraph secCompTitle = new Paragraph("Presenting Complaint", sectionTitleFont);
                secCompTitle.setSpacingAfter(6);
                doc.add(secCompTitle);

                PdfPTable cTable = new PdfPTable(1);
                cTable.setWidthPercentage(100);
                PdfPCell cCell = new PdfPCell();
                cCell.setBackgroundColor(LIGHT_BG);
                cCell.setBorderColor(BORDER_COLOR);
                cCell.setPadding(10f);
                Paragraph pComp = new Paragraph(vs.getPresentingComplaint(), bodyFont);
                pComp.setLeading(14f);
                cCell.addElement(pComp);
                cTable.addCell(cCell);
                
                doc.add(cTable);
                doc.add(new Paragraph(" "));
            }

            // --- CLINICAL EXAMINATION ---
            if (vs.getExamination() != null && !vs.getExamination().trim().isEmpty()) {
                Paragraph secExamTitle = new Paragraph("Clinical Examination", sectionTitleFont);
                secExamTitle.setSpacingAfter(6);
                doc.add(secExamTitle);

                PdfPTable eTable = new PdfPTable(1);
                eTable.setWidthPercentage(100);
                PdfPCell eCell = new PdfPCell();
                eCell.setBackgroundColor(LIGHT_BG);
                eCell.setBorderColor(BORDER_COLOR);
                eCell.setPadding(10f);
                Paragraph pExam = new Paragraph(vs.getExamination(), bodyFont);
                pExam.setLeading(14f);
                eCell.addElement(pExam);
                eTable.addCell(eCell);
                
                doc.add(eTable);
                doc.add(new Paragraph(" "));
            }

            // --- DIAGNOSIS SUMMARY ---
            if (vs.getDiagnosisSummary() != null && !vs.getDiagnosisSummary().trim().isEmpty()) {
                Paragraph secDiagTitle = new Paragraph("Diagnosis / Assessment", sectionTitleFont);
                secDiagTitle.setSpacingAfter(6);
                doc.add(secDiagTitle);

                PdfPTable dTable = new PdfPTable(1);
                dTable.setWidthPercentage(100);
                PdfPCell dCell = new PdfPCell();
                dCell.setBackgroundColor(LIGHT_BG);
                dCell.setBorderColor(BORDER_COLOR);
                dCell.setPadding(10f);
                Paragraph pDiag = new Paragraph(vs.getDiagnosisSummary(), bodyFont);
                pDiag.setLeading(14f);
                dCell.addElement(pDiag);
                dTable.addCell(dCell);
                
                doc.add(dTable);
                doc.add(new Paragraph(" "));
            }

            // --- PROCEDURES PERFORMED ---
            if (vs.getProceduresPerformed() != null && !vs.getProceduresPerformed().trim().isEmpty()) {
                Paragraph secProcTitle = new Paragraph("Procedures & Treatments Performed", sectionTitleFont);
                secProcTitle.setSpacingAfter(6);
                doc.add(secProcTitle);

                PdfPTable pTable = new PdfPTable(1);
                pTable.setWidthPercentage(100);
                PdfPCell pCell = new PdfPCell();
                pCell.setBackgroundColor(LIGHT_BG);
                pCell.setBorderColor(BORDER_COLOR);
                pCell.setPadding(10f);
                Paragraph pProc = new Paragraph(vs.getProceduresPerformed(), bodyFont);
                pProc.setLeading(14f);
                pCell.addElement(pProc);
                pTable.addCell(pCell);
                
                doc.add(pTable);
                doc.add(new Paragraph(" "));
            }

            // --- FOLLOW-UP INSTRUCTIONS ---
            if (vs.getFollowUpInstructions() != null && !vs.getFollowUpInstructions().trim().isEmpty()) {
                Paragraph secFollowTitle = new Paragraph("Follow-Up Instructions", sectionTitleFont);
                secFollowTitle.setSpacingAfter(6);
                doc.add(secFollowTitle);

                PdfPTable fTable = new PdfPTable(1);
                fTable.setWidthPercentage(100);
                PdfPCell fCell = new PdfPCell();
                fCell.setBackgroundColor(LIGHT_BG);
                fCell.setBorderColor(BORDER_COLOR);
                fCell.setPadding(10f);
                Paragraph pFollow = new Paragraph(vs.getFollowUpInstructions(), bodyFont);
                pFollow.setLeading(14f);
                fCell.addElement(pFollow);
                fTable.addCell(fCell);
                
                doc.add(fTable);
                doc.add(new Paragraph(" "));
            }

            // --- MEDICATION INSTRUCTIONS ---
            if (vs.getMedicationInstructions() != null && !vs.getMedicationInstructions().trim().isEmpty()) {
                Paragraph secMedTitle = new Paragraph("Medication Prescribed", sectionTitleFont);
                secMedTitle.setSpacingAfter(6);
                doc.add(secMedTitle);

                PdfPTable mTable = new PdfPTable(1);
                mTable.setWidthPercentage(100);
                PdfPCell mCell = new PdfPCell();
                mCell.setBackgroundColor(LIGHT_BG);
                mCell.setBorderColor(BORDER_COLOR);
                mCell.setPadding(10f);
                Paragraph pMed = new Paragraph(vs.getMedicationInstructions(), bodyFont);
                pMed.setLeading(14f);
                mCell.addElement(pMed);
                mTable.addCell(mCell);
                
                doc.add(mTable);
                doc.add(new Paragraph(" "));
            }

            // --- HOME CARE RECOMMENDATIONS ---
            if (vs.getHomeCareTips() != null && !vs.getHomeCareTips().trim().isEmpty()) {
                Paragraph secHomeTitle = new Paragraph("Home Care & Recommendations", sectionTitleFont);
                secHomeTitle.setSpacingAfter(6);
                doc.add(secHomeTitle);

                PdfPTable hTable = new PdfPTable(1);
                hTable.setWidthPercentage(100);
                PdfPCell hCell = new PdfPCell();
                hCell.setBackgroundColor(LIGHT_BG);
                hCell.setBorderColor(BORDER_COLOR);
                hCell.setPadding(10f);
                Paragraph pHome = new Paragraph(vs.getHomeCareTips(), bodyFont);
                pHome.setLeading(14f);
                hCell.addElement(pHome);
                hTable.addCell(hCell);
                
                doc.add(hTable);
                doc.add(new Paragraph(" "));
            }

            // --- ADDITIONAL CLINICAL NOTES ---
            if (vs.getAdditionalNotes() != null && !vs.getAdditionalNotes().trim().isEmpty()) {
                Paragraph secNotesTitle = new Paragraph("Additional Clinical Notes", sectionTitleFont);
                secNotesTitle.setSpacingAfter(6);
                doc.add(secNotesTitle);

                PdfPTable nTable = new PdfPTable(1);
                nTable.setWidthPercentage(100);
                PdfPCell nCell = new PdfPCell();
                nCell.setBackgroundColor(LIGHT_BG);
                nCell.setBorderColor(BORDER_COLOR);
                nCell.setPadding(10f);
                Paragraph pNotes = new Paragraph(vs.getAdditionalNotes(), bodyFont);
                pNotes.setLeading(14f);
                nCell.addElement(pNotes);
                nTable.addCell(nCell);
                
                doc.add(nTable);
                doc.add(new Paragraph(" "));
            }

            // --- SIGNATURE SECTION ---
            doc.add(new Paragraph(" "));
            PdfPTable signatureTable = new PdfPTable(1);
            signatureTable.setWidthPercentage(40);
            signatureTable.setHorizontalAlignment(Element.ALIGN_RIGHT);

            PdfPCell sigCell = new PdfPCell();
            sigCell.setBorderColor(BORDER_COLOR);
            sigCell.setBackgroundColor(LIGHT_BG);
            sigCell.setPadding(12f);
            
            sigCell.addElement(new Paragraph("Dentist Signature Status", labelFont));
            sigCell.addElement(new Paragraph(" "));
            
            String status = vs.isSignedByDentist() ? "✔️ Digitally Signed" : "⚠️ Pending Signature";
            Paragraph sigText = new Paragraph(status, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, vs.isSignedByDentist() ? new java.awt.Color(22, 163, 74) : new java.awt.Color(220, 38, 38)));
            sigCell.addElement(sigText);
            
            signatureTable.addCell(sigCell);
            doc.add(signatureTable);

            // Footer Note
            doc.add(new Paragraph(" "));
            Paragraph footer = new Paragraph("Thank you for choosing Michigan Dental Clinic.", footerFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer);

            doc.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate PDF: " + e.getMessage(), e);
        }
    }

    private void addStyledCell(PdfPTable table, String label, String value, Font labelFont, Font valueFont, java.awt.Color bg, java.awt.Color border) {
        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(bg);
        cell.setBorderColor(border);
        cell.setPadding(8f);
        
        Phrase phrase = new Phrase();
        phrase.add(new Chunk(label + "\n", labelFont));
        phrase.add(new Chunk(value, valueFont));
        
        cell.addElement(phrase);
        table.addCell(cell);
    }
}
