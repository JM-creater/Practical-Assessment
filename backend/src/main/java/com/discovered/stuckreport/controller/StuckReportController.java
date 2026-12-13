package com.discovered.stuckreport.controller;

import com.discovered.stuckreport.model.StuckReportResponse;
import com.discovered.stuckreport.service.ExcelExportService;
import com.discovered.stuckreport.service.InvalidFileException;
import com.discovered.stuckreport.service.ReportOrchestrationService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class StuckReportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final ReportOrchestrationService orchestrationService;
    private final ExcelExportService excelExportService;

    public StuckReportController(
            ReportOrchestrationService orchestrationService,
            ExcelExportService excelExportService
    ) {
        this.orchestrationService = orchestrationService;
        this.excelExportService = excelExportService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @PostMapping(value = "/reports/stuck", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<StuckReportResponse> generateStuckReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "reportDate", required = false) String reportDate
    ) {
        LocalDate parsedDate = parseReportDate(reportDate);
        StuckReportResponse response = orchestrationService.generateReport(file, parsedDate);
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/reports/stuck/export", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> exportStuckReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "reportDate", required = false) String reportDate
    ) {
        LocalDate parsedDate = parseReportDate(reportDate);
        StuckReportResponse report = orchestrationService.generateReport(file, parsedDate);
        byte[] xlsxBytes = excelExportService.exportToXlsx(report);

        String downloadName = "stuck-candidates-report-" + report.reportDate() + ".xlsx";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentDisposition(ContentDisposition.attachment().filename(downloadName).build());
        headers.setContentLength(xlsxBytes.length);

        return ResponseEntity.ok()
                .headers(headers)
                .body(xlsxBytes);
    }

    private static LocalDate parseReportDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(rawDate.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidFileException(
                    "Invalid reportDate '" + rawDate + "'. Expected ISO format YYYY-MM-DD (e.g. 2026-12-01)."
            );
        }
    }
}
