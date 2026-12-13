package com.discovered.stuckreport.service;

import com.discovered.stuckreport.model.DataIssue;
import com.discovered.stuckreport.model.IssueSeverity;
import com.discovered.stuckreport.model.IssueType;
import com.discovered.stuckreport.model.RawCandidateRow;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class FileParsingService {

    private static final String COL_CANDIDATE_NAME = "candidate name";
    private static final String COL_EMAIL = "email";
    private static final String COL_JOB_TITLE = "job title";
    private static final String COL_HIRING_MANAGER = "hiring manager";
    private static final String COL_STATUS = "status";
    private static final String COL_STATUS_DATE = "status date";
    private static final String COL_ASSESSMENT_SCORE = "assessment score";

    private static final Map<String, String> REQUIRED_COLUMNS = new LinkedHashMap<>();

    static {
        REQUIRED_COLUMNS.put(COL_CANDIDATE_NAME, "Candidate Name");
        REQUIRED_COLUMNS.put(COL_EMAIL, "Email");
        REQUIRED_COLUMNS.put(COL_JOB_TITLE, "Job Title");
        REQUIRED_COLUMNS.put(COL_HIRING_MANAGER, "Hiring Manager");
        REQUIRED_COLUMNS.put(COL_STATUS, "Status");
        REQUIRED_COLUMNS.put(COL_STATUS_DATE, "Status Date");
        REQUIRED_COLUMNS.put(COL_ASSESSMENT_SCORE, "Assessment Score");
    }

    public ParsedFileResult parse(MultipartFile file) {
        if (file == null) {
            throw new InvalidFileException("Please upload a .xlsx or .csv file.");
        }
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        try {
            byte[] bytes = file.getBytes();
            return parse(fileName, bytes);
        } catch (IOException e) {
            throw new InvalidFileException("Failed to read uploaded file: " + e.getMessage());
        }
    }

    public ParsedFileResult parse(String fileName, byte[] bytes) {
        String safeName = (fileName == null || fileName.isBlank()) ? "upload" : fileName.trim();
        String lower = safeName.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".csv") && !lower.endsWith(".xlsx")) {
            throw new InvalidFileException(
                    "Unsupported file type for '" + safeName + "'. Please upload a .xlsx or .csv file."
            );
        }

        if (bytes == null || bytes.length == 0) {
            List<DataIssue> issues = List.of(new DataIssue(
                    null,
                    IssueType.EMPTY_FILE,
                    IssueSeverity.WARNING,
                    null, null, null, null, null, null,
                    "Uploaded file is empty (0 bytes). No candidate rows to evaluate."
            ));
            return new ParsedFileResult(safeName, List.of(), issues, List.of());
        }

        if (lower.endsWith(".csv")) {
            return parseCsv(safeName, new ByteArrayInputStream(bytes));
        } else {
            return parseXlsx(safeName, new ByteArrayInputStream(bytes));
        }
    }

    private ParsedFileResult parseCsv(String fileName, InputStream inputStream) {
        List<RawCandidateRow> rows = new ArrayList<>();
        List<DataIssue> issues = new ArrayList<>();
        List<String> ignoredColumns = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
             CSVReader csvReader = new CSVReader(reader)) {

            String[] headerRow = null;
            int currentRowNum = 0;
            while ((headerRow = csvReader.readNext()) != null) {
                currentRowNum++;
                if (!isBlankArray(headerRow)) {
                    break;
                }
            }

            if (headerRow == null) {
                issues.add(emptyFileIssue("CSV file contains no header or data rows."));
                return new ParsedFileResult(fileName, rows, issues, ignoredColumns);
            }

            Map<String, Integer> colIndex = mapHeaders(headerRow, ignoredColumns, issues);

            String[] line;
            while ((line = csvReader.readNext()) != null) {
                currentRowNum++;
                if (isBlankArray(line)) {
                    continue;
                }
                rows.add(new RawCandidateRow(
                        currentRowNum,
                        getCsvCell(line, colIndex.get(COL_CANDIDATE_NAME)),
                        getCsvCell(line, colIndex.get(COL_EMAIL)),
                        getCsvCell(line, colIndex.get(COL_JOB_TITLE)),
                        getCsvCell(line, colIndex.get(COL_HIRING_MANAGER)),
                        getCsvCell(line, colIndex.get(COL_STATUS)),
                        getCsvCell(line, colIndex.get(COL_STATUS_DATE)),
                        null,
                        getCsvCell(line, colIndex.get(COL_ASSESSMENT_SCORE))
                ));
            }

            if (rows.isEmpty()) {
                issues.add(emptyFileIssue("CSV file has headers but 0 candidate rows."));
            }

            return new ParsedFileResult(fileName, rows, issues, ignoredColumns);
        } catch (InvalidFileException e) {
            throw e;
        } catch (IOException | CsvValidationException e) {
            throw new InvalidFileException("Could not parse CSV file '" + fileName + "': " + e.getMessage());
        }
    }

    private ParsedFileResult parseXlsx(String fileName, InputStream inputStream) {
        List<RawCandidateRow> rows = new ArrayList<>();
        List<DataIssue> issues = new ArrayList<>();
        List<String> ignoredColumns = new ArrayList<>();

        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                issues.add(emptyFileIssue("Excel workbook contains no sheets."));
                return new ParsedFileResult(fileName, rows, issues, ignoredColumns);
            }

            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ENGLISH);

            Row headerRow = null;
            int firstRowNum = sheet.getFirstRowNum();
            int lastRowNum = sheet.getLastRowNum();
            int headerRowIdx = -1;

            for (int r = firstRowNum; r <= lastRowNum; r++) {
                Row candidateRow = sheet.getRow(r);
                if (candidateRow != null && !isBlankExcelRow(candidateRow, formatter)) {
                    headerRow = candidateRow;
                    headerRowIdx = r;
                    break;
                }
            }

            if (headerRow == null) {
                issues.add(emptyFileIssue("Excel sheet contains no header or data rows."));
                return new ParsedFileResult(fileName, rows, issues, ignoredColumns);
            }

            short lastCellNum = headerRow.getLastCellNum();
            String[] headers = new String[Math.max(lastCellNum, 0)];
            for (int c = 0; c < headers.length; c++) {
                Cell cell = headerRow.getCell(c);
                headers[c] = cell == null ? "" : formatter.formatCellValue(cell);
            }

            Map<String, Integer> colIndex = mapHeaders(headers, ignoredColumns, issues);

            int nameIdx = colIndex.get(COL_CANDIDATE_NAME);
            int emailIdx = colIndex.get(COL_EMAIL);
            int jobIdx = colIndex.get(COL_JOB_TITLE);
            int hmIdx = colIndex.get(COL_HIRING_MANAGER);
            int statusIdx = colIndex.get(COL_STATUS);
            int dateIdx = colIndex.get(COL_STATUS_DATE);
            int scoreIdx = colIndex.get(COL_ASSESSMENT_SCORE);

            for (int r = headerRowIdx + 1; r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null || isBlankExcelRow(row, formatter)) {
                    continue;
                }

                int excelRowNumber = r + 1; // 1-based row number as shown in Excel
                Cell dateCell = row.getCell(dateIdx);
                Double excelSerial = null;
                String rawDateText = "";

                if (dateCell != null) {
                    CellType effectiveType = effectiveCellType(dateCell);
                    if (effectiveType == CellType.NUMERIC) {
                        double numVal = dateCell.getNumericCellValue();
                        if (DateUtil.isCellDateFormatted(dateCell) || (numVal >= 20000.0 && numVal <= 80000.0)) {
                            excelSerial = numVal;
                        }
                        rawDateText = formatter.formatCellValue(dateCell);
                    } else if (effectiveType != CellType.BLANK) {
                        rawDateText = formatter.formatCellValue(dateCell);
                    }
                }

                String rawScore = getExcelScoreValue(row.getCell(scoreIdx), formatter);

                rows.add(new RawCandidateRow(
                        excelRowNumber,
                        getExcelText(row.getCell(nameIdx), formatter),
                        getExcelText(row.getCell(emailIdx), formatter),
                        getExcelText(row.getCell(jobIdx), formatter),
                        getExcelText(row.getCell(hmIdx), formatter),
                        getExcelText(row.getCell(statusIdx), formatter),
                        rawDateText,
                        excelSerial,
                        rawScore
                ));
            }

            if (rows.isEmpty()) {
                issues.add(emptyFileIssue("Excel file has headers but 0 candidate rows."));
            }

            return new ParsedFileResult(fileName, rows, issues, ignoredColumns);
        } catch (InvalidFileException e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidFileException("Could not parse Excel file '" + fileName + "': " + e.getMessage());
        }
    }

    private Map<String, Integer> mapHeaders(
            String[] rawHeaders,
            List<String> ignoredColumns,
            List<DataIssue> issues
    ) {
        Map<String, Integer> colIndex = new HashMap<>();
        for (int i = 0; i < rawHeaders.length; i++) {
            String original = stripBom(rawHeaders[i] == null ? "" : rawHeaders[i]).trim();
            if (original.isEmpty()) {
                continue;
            }
            String normalized = normalizeHeader(original);
            if (REQUIRED_COLUMNS.containsKey(normalized)) {
                colIndex.putIfAbsent(normalized, i);
            } else {
                ignoredColumns.add(original);
            }
        }

        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> req : REQUIRED_COLUMNS.entrySet()) {
            if (!colIndex.containsKey(req.getKey())) {
                missing.add(req.getValue());
            }
        }

        if (!missing.isEmpty()) {
            throw new InvalidFileException(
                    "Missing required column(s): " + String.join(", ", missing),
                    missing
            );
        }

        if (!ignoredColumns.isEmpty()) {
            issues.add(new DataIssue(
                    1,
                    IssueType.UNKNOWN_COLUMN,
                    IssueSeverity.INFO,
                    null, null, null, null, null,
                    String.join(", ", ignoredColumns),
                    "Ignored " + ignoredColumns.size() + " unrecognized column(s): " + String.join(", ", ignoredColumns)
            ));
        }

        return colIndex;
    }

    private static DataIssue emptyFileIssue(String message) {
        return new DataIssue(
                null,
                IssueType.EMPTY_FILE,
                IssueSeverity.WARNING,
                null, null, null, null, null, null,
                message
        );
    }

    private static String stripBom(String value) {
        if (value != null && !value.isEmpty() && value.charAt(0) == '\uFEFF') {
            return value.substring(1);
        }
        return value;
    }

    private static String normalizeHeader(String header) {
        return header.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean isBlankArray(String[] arr) {
        if (arr == null || arr.length == 0) {
            return true;
        }
        for (String s : arr) {
            if (s != null && !stripBom(s).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String getCsvCell(String[] row, Integer idx) {
        if (idx == null || idx < 0 || idx >= row.length || row[idx] == null) {
            return "";
        }
        return row[idx].trim();
    }

    private static boolean isBlankExcelRow(Row row, DataFormatter formatter) {
        short first = row.getFirstCellNum();
        short last = row.getLastCellNum();
        if (first < 0 || last <= 0) {
            return true;
        }
        for (int c = first; c < last; c++) {
            Cell cell = row.getCell(c);
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String text = formatter.formatCellValue(cell);
                if (text != null && !text.trim().isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static CellType effectiveCellType(Cell cell) {
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            return cell.getCachedFormulaResultType();
        }
        return type;
    }

    private static String getExcelText(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        return formatter.formatCellValue(cell).trim();
    }

    private static String getExcelScoreValue(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        CellType type = effectiveCellType(cell);
        if (type == CellType.BLANK) {
            return "";
        }
        if (type == CellType.NUMERIC) {
            double val = cell.getNumericCellValue();
            if (val == Math.rint(val)) {
                return String.valueOf((long) val);
            }
            return String.valueOf(val);
        }
        return formatter.formatCellValue(cell).trim();
    }

    public record ParsedFileResult(
            String fileName,
            List<RawCandidateRow> rows,
            List<DataIssue> parseIssues,
            List<String> ignoredColumns
    ) {
    }
}
