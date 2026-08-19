package com.dentaflow.service;

import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.Payment;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Element;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentReceiptPdfService {

    private final PaymentRepository paymentRepository;

    public byte[] generateReceipt(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", paymentId));

        Invoice invoice = payment.getInvoice();

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document();
            PdfWriter.getInstance(doc, baos);
            doc.open();

            // Color palette
            java.awt.Color BRAND = new java.awt.Color(37, 99, 235);
            java.awt.Color DARK = new java.awt.Color(30, 41, 59);
            java.awt.Color MUTED = new java.awt.Color(100, 116, 139);

            // Fonts
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, BRAND);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, MUTED);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, DARK);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, DARK);
            Font footerFont = FontFactory.getFont(FontFactory.HELVETICA, 8, MUTED);

            DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            DateTimeFormatter dfDate = DateTimeFormatter.ofPattern("yyyy-MM-dd");

            // Header Table
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{1f, 1f});

            // Left side - Clinic Name
            PdfPCell clinicCell = new PdfPCell();
            clinicCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
            clinicCell.addElement(new Paragraph("Michigan Dental Clinic", titleFont));
            clinicCell.addElement(new Paragraph("Pantang-Abokobi Borla Road", headerFont));
            clinicCell.addElement(new Paragraph("Paraku Junction", headerFont));
            clinicCell.addElement(new Paragraph("Ghana Post: GE-032-0888", headerFont));
            clinicCell.addElement(new Paragraph("Phone: 0242789512", headerFont));
            headerTable.addCell(clinicCell);

            // Add Michigan logo
            try {
                InputStream logoStream = getClass().getClassLoader().getResourceAsStream("static/components/michigan logo.png");
                if (logoStream != null) {
                    byte[] logoBytes = logoStream.readAllBytes();
                    com.lowagie.text.Image logo = com.lowagie.text.Image.getInstance(logoBytes);
                    logo.scaleToFit(80f, 80f);
                    PdfPCell logoCell = new PdfPCell(logo);
                    logoCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
                    logoCell.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                    headerTable.addCell(logoCell);
                } else {
                    // Right side - Receipt Type
                    PdfPCell docTypeCell = new PdfPCell();
                    docTypeCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
                    docTypeCell.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                    Paragraph typePara = new Paragraph("PAYMENT RECEIPT", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, MUTED));
                    typePara.setAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                    docTypeCell.addElement(typePara);
                    headerTable.addCell(docTypeCell);
                }
            } catch (Exception e) {
                // Logo not found, use text fallback
                PdfPCell docTypeCell = new PdfPCell();
                docTypeCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
                docTypeCell.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                Paragraph typePara = new Paragraph("PAYMENT RECEIPT", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, MUTED));
                typePara.setAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                docTypeCell.addElement(typePara);
                headerTable.addCell(docTypeCell);
            }

            doc.add(headerTable);
            doc.add(new Paragraph(" "));

            // Receipt Details
            PdfPTable detailsTable = new PdfPTable(2);
            detailsTable.setWidthPercentage(100);
            detailsTable.setWidths(new float[]{1f, 2f});

            addTableRow(detailsTable, "Receipt ID:", payment.getId().toString().substring(0, 8).toUpperCase(), headerFont, valueFont);
            addTableRow(detailsTable, "Invoice No:", invoice.getInvoiceNumber(), headerFont, valueFont);
            addTableRow(detailsTable, "Payment Date:", payment.getPaymentDate().format(dfDate), headerFont, valueFont);
            addTableRow(detailsTable, "Payment Method:", payment.getPaymentMethod().toString(), headerFont, valueFont);
            if (payment.getReferenceNumber() != null) {
                addTableRow(detailsTable, "Reference:", payment.getReferenceNumber(), headerFont, valueFont);
            }

            doc.add(detailsTable);
            doc.add(new Paragraph(" "));

            // Patient Info
            PdfPTable patientTable = new PdfPTable(2);
            patientTable.setWidthPercentage(100);
            patientTable.setWidths(new float[]{1f, 2f});

            String patientName = invoice.getPatient() != null ? invoice.getPatient().getFullName() : "N/A";
            addTableRow(patientTable, "Patient:", patientName, headerFont, valueFont);

            if (invoice.getAppointment() != null) {
                String apptDate = invoice.getAppointment().getStartTime() != null ? 
                    invoice.getAppointment().getStartTime().format(df) : "N/A";
                addTableRow(patientTable, "Appointment:", apptDate, headerFont, valueFont);
            }

            doc.add(patientTable);
            doc.add(new Paragraph(" "));

            // Payment Amount
            PdfPTable amountTable = new PdfPTable(2);
            amountTable.setWidthPercentage(100);
            amountTable.setWidths(new float[]{1f, 1f});

            PdfPCell amountLabel = new PdfPCell(new Phrase("Amount Paid:", headerFont));
            amountLabel.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
            amountLabel.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
            amountTable.addCell(amountLabel);

            PdfPCell amountValue = new PdfPCell(new Phrase("₵" + payment.getAmountPaid().setScale(2, BigDecimal.ROUND_HALF_UP), 
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, BRAND)));
            amountValue.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
            amountValue.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
            amountTable.addCell(amountValue);

            doc.add(amountTable);
            doc.add(new Paragraph(" "));

            // Invoice Balance
            PdfPTable balanceTable = new PdfPTable(2);
            balanceTable.setWidthPercentage(100);
            balanceTable.setWidths(new float[]{1f, 1f});

            PdfPCell balanceLabel = new PdfPCell(new Phrase("Remaining Balance:", headerFont));
            balanceLabel.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
            balanceLabel.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
            balanceTable.addCell(balanceLabel);

            PdfPCell balanceValue = new PdfPCell(new Phrase("₵" + invoice.getBalanceDue().setScale(2, BigDecimal.ROUND_HALF_UP), valueFont));
            balanceValue.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
            balanceValue.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
            balanceTable.addCell(balanceValue);

            doc.add(balanceTable);
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph(" "));

            // Footer
            Paragraph footer = new Paragraph("Thank you for your payment!", footerFont);
            footer.setAlignment(com.lowagie.text.Element.ALIGN_CENTER);
            doc.add(footer);

            Paragraph generated = new Paragraph("Generated: " + java.time.LocalDateTime.now().format(df), footerFont);
            generated.setAlignment(com.lowagie.text.Element.ALIGN_CENTER);
            doc.add(generated);

            doc.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate receipt PDF: " + e.getMessage(), e);
        }
    }

    private void addTableRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell labelCell = new PdfPCell(new Phrase(label, labelFont));
        labelCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
        labelCell.setPaddingTop(4f);
        labelCell.setPaddingBottom(4f);
        table.addCell(labelCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(value, valueFont));
        valueCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
        valueCell.setPaddingTop(4f);
        valueCell.setPaddingBottom(4f);
        table.addCell(valueCell);
    }
}
