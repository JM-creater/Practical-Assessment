package com.discovered.stuckreport.model;

import java.time.LocalDate;
import java.util.List;

public record StuckReportResponse(
        LocalDate reportDate,
        String fileName,
        ReportSummary summary,
        List<HiringManagerGroup> stuck,
        List<DataIssue> issues
) {
}
