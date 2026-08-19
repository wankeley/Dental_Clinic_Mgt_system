package com.dentaflow.service;

import com.dentaflow.csv.CsvImportService;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

@Service
@RequiredArgsConstructor
@Slf4j
public class PatientCsvImportService {

    private final CsvImportService csvImportService;
    private final PatientRepository patientRepository;

    @Transactional
    public CsvImportService.CsvImportResult importPatients(MultipartFile file) {
        CsvImportService.CsvParseResult parseResult = csvImportService.parse(file);
        CsvImportService.CsvImportResult importResult = new CsvImportService.CsvImportResult();
        importResult.setTotalRows(parseResult.getTotalRows());

        String[] headers = parseResult.getHeaders();

        // Map column indices for all supported headers
        int fnIdx  = findIndex(headers, "FIRST_NAME");
        int lnIdx  = findIndex(headers, "LAST_NAME");
        int phIdx  = findIndex(headers, "PHONE");
        int emIdx  = findIndex(headers, "EMAIL");
        int gnIdx  = findIndex(headers, "GENDER");
        int dobIdx = findIndex(headers, "DATE_OF_BIRTH");
        int adIdx  = findIndex(headers, "ADDRESS");
        int cpIdx  = findIndex(headers, "CONTACT_PREFERENCE");
        int dcIdx  = findIndex(headers, "DATA_CONSENT");
        int rcIdx  = findIndex(headers, "RECALL_CONSENT");

        if (fnIdx == -1 || lnIdx == -1 || phIdx == -1) {
            importResult.addError(0, "CSV missing required headers. Must include: FIRST_NAME, LAST_NAME, PHONE");
            return importResult;
        }

        int rowNum = 1;
        for (String[] row : parseResult.getRows()) {
            rowNum++;
            try {
                String firstName = getCell(row, fnIdx);
                String lastName  = getCell(row, lnIdx);
                String phone     = getCell(row, phIdx);

                // Validate required fields
                if (firstName == null || firstName.isEmpty()) {
                    importResult.addError(rowNum, "FIRST_NAME is required");
                    continue;
                }
                if (lastName == null || lastName.isEmpty()) {
                    importResult.addError(rowNum, "LAST_NAME is required");
                    continue;
                }
                if (phone == null || phone.isEmpty()) {
                    importResult.addError(rowNum, "PHONE is required");
                    continue;
                }

                String email = getCell(row, emIdx);



                // Parse optional fields
                String gender  = getCell(row, gnIdx);
                String address = getCell(row, adIdx);

                LocalDate dob = null;
                String dobStr = getCell(row, dobIdx);
                if (dobStr != null && !dobStr.isEmpty()) {
                    try {
                        dob = LocalDate.parse(dobStr, DateTimeFormatter.ISO_LOCAL_DATE);
                    } catch (DateTimeParseException e) {
                        importResult.addError(rowNum, "Invalid DATE_OF_BIRTH format (expected YYYY-MM-DD): " + dobStr);
                        continue;
                    }
                }

                Patient.ContactPreference contactPref = Patient.ContactPreference.PHONE;
                String cpStr = getCell(row, cpIdx);
                if (cpStr != null && !cpStr.isEmpty()) {
                    try {
                        contactPref = Patient.ContactPreference.valueOf(cpStr.toUpperCase());
                    } catch (IllegalArgumentException e) {
                        importResult.addError(rowNum, "Invalid CONTACT_PREFERENCE (use PHONE, EMAIL, or SMS): " + cpStr);
                        continue;
                    }
                }

                Patient patient = Patient.builder()
                        .firstName(firstName)
                        .lastName(lastName)
                        .phone(phone)
                        .email(email != null && !email.isEmpty() ? email : null)
                        .gender(gender)
                        .dateOfBirth(dob)
                        .address(address)
                        .contactPreference(contactPref)
                        .build();

                patientRepository.save(patient);
                importResult.incrementSuccess();

            } catch (Exception e) {
                importResult.addError(rowNum, "Failed to process row: " + e.getMessage());
            }
        }

        log.info("Finished Patient CSV Import. Success: {}, Errors: {}", 
                importResult.getSuccessCount(), importResult.getErrorCount());
        return importResult;
    }

    private int findIndex(String[] headers, String expected) {
        for (int i = 0; i < headers.length; i++) {
            if (headers[i].trim().equalsIgnoreCase(expected)) return i;
        }
        return -1;
    }

    private String getCell(String[] row, int idx) {
        if (idx == -1 || idx >= row.length) return null;
        String val = row[idx].trim();
        return val.isEmpty() ? null : val;
    }

    private boolean parseBool(String val) {
        if (val == null) return false;
        return "true".equalsIgnoreCase(val) || "yes".equalsIgnoreCase(val) || "1".equals(val);
    }
}
