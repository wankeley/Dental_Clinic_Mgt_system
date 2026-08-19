package com.dentaflow.csv;

import com.dentaflow.exception.BadRequestException;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvException;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Generic CSV import service. Parses CSV files, validates rows, and returns
 * structured results with per-row error reporting.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CsvImportService {

    /**
     * Parse a CSV file and return raw string rows (excluding header).
     * The first row is treated as the header.
     */
    public CsvParseResult parse(MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("CSV file is empty");
        }

        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".csv")) {
            throw new BadRequestException("File must be a .csv file");
        }

        try (CSVReader reader = new CSVReader(new InputStreamReader(file.getInputStream()))) {
            List<String[]> allRows = reader.readAll();

            if (allRows.isEmpty()) {
                throw new BadRequestException("CSV file has no data");
            }

            String[] headers = allRows.get(0);
            List<String[]> dataRows = allRows.subList(1, allRows.size());

            CsvParseResult result = new CsvParseResult();
            result.setHeaders(headers);
            result.setRows(dataRows);
            result.setTotalRows(dataRows.size());

            log.info("Parsed CSV: {} headers, {} data rows", headers.length, dataRows.size());
            return result;

        } catch (IOException | CsvException e) {
            throw new BadRequestException("Failed to parse CSV file: " + e.getMessage());
        }
    }

    @Data
    public static class CsvParseResult {
        private String[] headers;
        private List<String[]> rows;
        private int totalRows;
    }

    @Data
    public static class CsvImportResult {
        private int totalRows;
        private int successCount;
        private int errorCount;
        private List<RowError> errors = new ArrayList<>();

        public void addError(int rowNumber, String message) {
            errors.add(new RowError(rowNumber, message));
            errorCount++;
        }

        public void incrementSuccess() {
            successCount++;
        }
    }

    @Data
    public static class RowError {
        private final int rowNumber;
        private final String message;
    }
}
