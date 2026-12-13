package com.discovered.stuckreport.service;

import com.discovered.stuckreport.config.StuckRulesProperties;
import com.discovered.stuckreport.model.DataIssue;
import com.discovered.stuckreport.model.ReportSummary;
import com.discovered.stuckreport.model.StuckReportResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ReportOrchestrationService {

    private final FileParsingService fileParsingService;
    private final CandidateCleaningService candidateCleaningService;
    private final StuckEvaluationService stuckEvaluationService;
    private final StuckRulesProperties rulesProperties;

    public ReportOrchestrationService(
            FileParsingService fileParsingService,
            CandidateCleaningService candidateCleaningService,
            StuckEvaluationService stuckEvaluationService,
            StuckRulesProperties rulesProperties
    ) {
        this.fileParsingService = fileParsingService;
        this.candidateCleaningService = candidateCleaningService;
        this.stuckEvaluationService = stuckEvaluationService;
        this.rulesProperties = rulesProperties;
    }

    public StuckReportResponse generateReport(MultipartFile file, LocalDate reportDate) {
        long startNs = System.nanoTime();
        FileParsingService.ParsedFileResult parsed = fileParsingService.parse(file);
        return buildReport(parsed, reportDate, startNs);
    }

    public StuckReportResponse generateReport(String fileName, byte[] bytes, LocalDate reportDate) {
        long startNs = System.nanoTime();
        FileParsingService.ParsedFileResult parsed = fileParsingService.parse(fileName, bytes);
        return buildReport(parsed, reportDate, startNs);
    }

    private StuckReportResponse buildReport(
            FileParsingService.ParsedFileResult parsed,
            LocalDate reportDate,
            long startNs
    ) {
        LocalDate effectiveDate = reportDate != null ? reportDate : LocalDate.now();

        CandidateCleaningService.CleaningResult cleaned = candidateCleaningService.clean(parsed.rows());
        StuckEvaluationService.EvaluationResult evaluated =
                stuckEvaluationService.evaluate(cleaned.candidates(), effectiveDate);

        List<DataIssue> allIssues = new ArrayList<>(
                parsed.parseIssues().size() + cleaned.issues().size() + evaluated.evaluationIssues().size()
        );
        allIssues.addAll(parsed.parseIssues());
        allIssues.addAll(cleaned.issues());
        allIssues.addAll(evaluated.evaluationIssues());

        allIssues.sort(Comparator
                .comparing(DataIssue::rowNumber, Comparator.nullsFirst(Integer::compareTo))
                .thenComparing(i -> i.issueType().name()));

        Map<String, Integer> issueCounts = new LinkedHashMap<>();
        for (DataIssue issue : allIssues) {
            issueCounts.merge(issue.issueType().name(), 1, Integer::sum);
        }

        long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);

        ReportSummary summary = new ReportSummary(
                parsed.rows().size(),
                cleaned.exactDuplicatesRemoved(),
                cleaned.conflictingDuplicatesResolved(),
                cleaned.candidates().size(),
                evaluated.totalStuck(),
                evaluated.groups().size(),
                evaluated.unassignedStuckCount(),
                allIssues.size(),
                issueCounts,
                evaluated.stuckCountsByStatus(),
                elapsedMs,
                rulesProperties.getThresholdsMap(),
                parsed.ignoredColumns()
        );

        return new StuckReportResponse(
                effectiveDate,
                parsed.fileName(),
                summary,
                evaluated.groups(),
                allIssues
        );
    }
}
