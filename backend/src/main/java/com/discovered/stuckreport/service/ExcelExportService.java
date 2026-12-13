package com.discovered.stuckreport.service;

import com.discovered.stuckreport.model.DataIssue;
import com.discovered.stuckreport.model.HiringManagerGroup;
import com.discovered.stuckreport.model.ReportSummary;
import com.discovered.stuckreport.model.StuckCandidate;
import com.discovered.stuckreport.model.StuckReportResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

@Service
public class ExcelExportService {

    public byte[] exportToXlsx(StuckReportResponse report) {
        // Use SXSSFWorkbook (streaming) so 10,000+ row exports stay fast and low-memory
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(200);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle sectionStyle = createSectionStyle(workbook);

            writeStuckSheet(workbook, report, headerStyle);
            writeDataIssuesSheet(workbook, report, headerStyle);
            writeSummarySheet(workbook, report, headerStyle, sectionStyle);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate Excel report: " + e.getMessage(), e);
        }
    }

    private void writeStuckSheet(SXSSFWorkbook workbook, StuckReportResponse report, CellStyle headerStyle) {
        Sheet sheet = workbook.createSheet("Stuck");
        String[] headers = {
                "Hiring Manager",
                "Candidate Name",
                "Email",
                "Job Title",
                "Status",
                "Status Date",
                "Days in Status",
                "Threshold (Days)",
                "Days Over Threshold",
                "Assessment Score",
                "Why Stuck",
                "Suggested Next Action",
                "Other Active Jobs",
                "Conflict Flag",
                "Source Row #"
        };

        int[] widths = {20, 22, 28, 22, 22, 14, 15, 16, 18, 16, 48, 44, 28, 14, 13};
        writeHeaderRow(sheet, headers, widths, headerStyle);
        sheet.createFreezePane(0, 1);

        int rowIdx = 1;
        for (HiringManagerGroup group : report.stuck()) {
            for (StuckCandidate c : group.candidates()) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(safe(group.hiringManager()));
                row.createCell(1).setCellValue(safe(c.candidateName()));
                row.createCell(2).setCellValue(safe(c.email()));
                row.createCell(3).setCellValue(safe(c.jobTitle()));
                row.createCell(4).setCellValue(safe(c.status()));
                row.createCell(5).setCellValue(c.statusDate() != null ? c.statusDate().toString() : "");
                row.createCell(6).setCellValue(c.daysInStatus());
                row.createCell(7).setCellValue(c.thresholdDays());
                row.createCell(8).setCellValue(c.daysOverThreshold());
                if (c.assessmentScore() != null) {
                    row.createCell(9).setCellValue(c.assessmentScore());
                } else {
                    row.createCell(9).setCellValue("");
                }
                row.createCell(10).setCellValue(safe(c.stuckReason()));
                row.createCell(11).setCellValue(safe(c.suggestedNextAction()));
                row.createCell(12).setCellValue(
                        c.otherJobsApplied() != null ? String.join(", ", c.otherJobsApplied()) : ""
                );
                row.createCell(13).setCellValue(c.hadConflict() ? "Yes — review" : "");
                row.createCell(14).setCellValue(c.sourceRowNumber());
            }
        }
    }

    private void writeDataIssuesSheet(SXSSFWorkbook workbook, StuckReportResponse report, CellStyle headerStyle) {
        Sheet sheet = workbook.createSheet("Data Issues");
        String[] headers = {
                "Row #",
                "Issue Type",
                "Severity",
                "Candidate Name",
                "Email",
                "Job Title",
                "Hiring Manager",
                "Status",
                "Raw Value",
                "Details"
        };

        int[] widths = {10, 26, 12, 22, 28, 22, 20, 22, 28, 60};
        writeHeaderRow(sheet, headers, widths, headerStyle);
        sheet.createFreezePane(0, 1);

        int rowIdx = 1;
        for (DataIssue issue : report.issues()) {
            Row row = sheet.createRow(rowIdx++);
            if (issue.rowNumber() != null) {
                row.createCell(0).setCellValue(issue.rowNumber());
            } else {
                row.createCell(0).setCellValue("");
            }
            row.createCell(1).setCellValue(issue.issueType().name());
            row.createCell(2).setCellValue(issue.severity().name());
            row.createCell(3).setCellValue(safe(issue.candidateName()));
            row.createCell(4).setCellValue(safe(issue.email()));
            row.createCell(5).setCellValue(safe(issue.jobTitle()));
            row.createCell(6).setCellValue(safe(issue.hiringManager()));
            row.createCell(7).setCellValue(safe(issue.status()));
            row.createCell(8).setCellValue(safe(issue.rawValue()));
            row.createCell(9).setCellValue(safe(issue.message()));
        }
    }

    private void writeSummarySheet(
            SXSSFWorkbook workbook,
            StuckReportResponse report,
            CellStyle headerStyle,
            CellStyle sectionStyle
    ) {
        Sheet sheet = workbook.createSheet("Summary");
        sheet.setColumnWidth(0, 36 * 256);
        sheet.setColumnWidth(1, 32 * 256);

        ReportSummary s = report.summary();
        int r = 0;

        Row title = sheet.createRow(r++);
        Cell c0 = title.createCell(0);
        c0.setCellValue("Metric");
        c0.setCellStyle(headerStyle);
        Cell c1 = title.createCell(1);
        c1.setCellValue("Value");
        c1.setCellStyle(headerStyle);

        addMetric(sheet, r++, "Source File", safe(report.fileName()));
        addMetric(sheet, r++, "Report Date", report.reportDate().toString());
        addMetric(sheet, r++, "Total Raw Rows Read", s.totalRawRows());
        addMetric(sheet, r++, "Exact Duplicates Removed", s.exactDuplicatesRemoved());
        addMetric(sheet, r++, "Conflicting Duplicates Resolved", s.conflictingDuplicatesResolved());
        addMetric(sheet, r++, "Unique Applications Evaluated", s.uniqueApplications());
        addMetric(sheet, r++, "Stuck Candidates", s.stuckCandidates());
        addMetric(sheet, r++, "Hiring Manager Groups with Stuck Candidates", s.hiringManagerGroups());
        addMetric(sheet, r++, "Unassigned Stuck Candidates", s.unassignedStuckCount());
        addMetric(sheet, r++, "Total Data Issues Flagged", s.totalDataIssues());
        addMetric(sheet, r++, "Processing Time (ms)", s.processingTimeMs());
        if (s.ignoredColumns() != null && !s.ignoredColumns().isEmpty()) {
            addMetric(sheet, r++, "Ignored Unknown Columns", String.join(", ", s.ignoredColumns()));
        }

        r++;
        addSectionHeader(sheet, r++, "Stuck Candidates by Hiring Manager", sectionStyle);
        if (report.stuck().isEmpty()) {
            addMetric(sheet, r++, "(None)", 0);
        } else {
            for (HiringManagerGroup group : report.stuck()) {
                addMetric(sheet, r++, group.hiringManager(), group.stuckCount());
            }
        }

        r++;
        addSectionHeader(sheet, r++, "Stuck Candidates by Status", sectionStyle);
        if (s.stuckCountsByStatus().isEmpty()) {
            addMetric(sheet, r++, "(None)", 0);
        } else {
            for (Map.Entry<String, Integer> entry : s.stuckCountsByStatus().entrySet()) {
                addMetric(sheet, r++, entry.getKey(), entry.getValue());
            }
        }

        r++;
        addSectionHeader(sheet, r++, "Data Issues by Type", sectionStyle);
        if (s.issueCountsByType().isEmpty()) {
            addMetric(sheet, r++, "(None)", 0);
        } else {
            for (Map.Entry<String, Integer> entry : s.issueCountsByType().entrySet()) {
                addMetric(sheet, r++, entry.getKey(), entry.getValue());
            }
        }

        r++;
        addSectionHeader(sheet, r++, "Configured Stuck Thresholds (Days > Threshold)", sectionStyle);
        for (Map.Entry<String, Integer> entry : s.thresholdsDays().entrySet()) {
            addMetric(sheet, r++, entry.getKey(), entry.getValue());
        }
    }

    private static void writeHeaderRow(Sheet sheet, String[] headers, int[] widths, CellStyle style) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(style);
            sheet.setColumnWidth(i, widths[i] * 256);
        }
    }

    private static void addSectionHeader(Sheet sheet, int rowIdx, String title, CellStyle style) {
        Row row = sheet.createRow(rowIdx);
        Cell cell0 = row.createCell(0);
        cell0.setCellValue(title);
        cell0.setCellStyle(style);
        Cell cell1 = row.createCell(1);
        cell1.setCellValue("");
        cell1.setCellStyle(style);
    }

    private static void addMetric(Sheet sheet, int rowIdx, String label, String value) {
        Row row = sheet.createRow(rowIdx);
        row.createCell(0).setCellValue(label);
        row.createCell(1).setCellValue(value);
    }

    private static void addMetric(Sheet sheet, int rowIdx, String label, long value) {
        Row row = sheet.createRow(rowIdx);
        row.createCell(0).setCellValue(label);
        row.createCell(1).setCellValue(value);
    }

    private static CellStyle createHeaderStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private static CellStyle createSectionStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
