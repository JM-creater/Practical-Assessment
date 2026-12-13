package com.discovered.stuckreport.service;

import com.discovered.stuckreport.config.StuckRulesProperties;
import com.discovered.stuckreport.model.CleanedCandidate;
import com.discovered.stuckreport.model.DataIssue;
import com.discovered.stuckreport.model.IssueSeverity;
import com.discovered.stuckreport.model.IssueType;
import com.discovered.stuckreport.model.RawCandidateRow;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class CandidateCleaningService {

    private static final String ASSESSMENT_COMPLETED = "assessment completed";

    private final DateParsingService dateParsingService;
    private final StuckRulesProperties rulesProperties;

    public CandidateCleaningService(
            DateParsingService dateParsingService,
            StuckRulesProperties rulesProperties
    ) {
        this.dateParsingService = dateParsingService;
        this.rulesProperties = rulesProperties;
    }

    public CleaningResult clean(List<RawCandidateRow> rawRows) {
        List<DataIssue> issues = new ArrayList<>();
        List<ParsedRow> parsedRows = new ArrayList<>(rawRows.size());

        // Step 1: Normalize and parse dates & scores
        for (RawCandidateRow raw : rawRows) {
            String name = cleanText(raw.candidateName());
            String email = cleanText(raw.email()).toLowerCase(Locale.ROOT);
            String jobTitle = cleanText(raw.jobTitle());
            String rawHm = cleanText(raw.hiringManager());
            boolean missingHm = rawHm.isEmpty();
            String hiringManager = missingHm ? rulesProperties.getUnassignedLabel() : rawHm;
            String status = cleanText(raw.status());

            DateParsingService.DateParseResult dateResult =
                    dateParsingService.parse(raw.rawStatusDate(), raw.excelDateSerial());

            Double parsedScore = null;
            String invalidScoreRaw = null;
            String rawScore = cleanText(raw.rawAssessmentScore());
            if (!rawScore.isEmpty()) {
                try {
                    parsedScore = Double.parseDouble(rawScore);
                } catch (NumberFormatException e) {
                    invalidScoreRaw = rawScore;
                }
            }

            parsedRows.add(new ParsedRow(
                    raw.rowNumber(),
                    name,
                    email,
                    jobTitle,
                    hiringManager,
                    missingHm,
                    status,
                    dateResult,
                    parsedScore,
                    invalidScoreRaw
            ));
        }

        // Step 2: Collapse exact duplicates
        Map<ExactKey, ParsedRow> exactSeen = new LinkedHashMap<>();
        List<ParsedRow> afterExactDedupe = new ArrayList<>(parsedRows.size());
        int exactDuplicatesRemoved = 0;

        for (ParsedRow row : parsedRows) {
            ExactKey key = new ExactKey(
                    normalizeKey(row.candidateName),
                    normalizeKey(row.email),
                    normalizeKey(row.jobTitle),
                    normalizeKey(row.hiringManager),
                    normalizeKey(row.status),
                    row.dateResult.status(),
                    row.dateResult.date(),
                    row.dateResult.rawValue(),
                    row.assessmentScore,
                    row.invalidScoreRaw
            );

            ParsedRow first = exactSeen.get(key);
            if (first != null) {
                exactDuplicatesRemoved++;
                issues.add(new DataIssue(
                        row.rowNumber,
                        IssueType.EXACT_DUPLICATE,
                        IssueSeverity.INFO,
                        emptyToNull(row.candidateName),
                        emptyToNull(row.email),
                        emptyToNull(row.jobTitle),
                        row.hiringManager,
                        emptyToNull(row.status),
                        "Duplicate of row " + first.rowNumber,
                        "Exact duplicate of row " + first.rowNumber + " was collapsed."
                ));
            } else {
                exactSeen.put(key, row);
                afterExactDedupe.add(row);
            }
        }

        // Step 3: Group by application identity (same person + same job) to resolve conflicting duplicates
        Map<String, List<ParsedRow>> byApplication = new LinkedHashMap<>();
        for (ParsedRow row : afterExactDedupe) {
            String personKey = !row.email.isEmpty()
                    ? "email:" + normalizeKey(row.email)
                    : (!row.candidateName.isEmpty()
                    ? "name:" + normalizeKey(row.candidateName)
                    : "row:" + row.rowNumber);
            String appKey = personKey + "||job:" + normalizeKey(row.jobTitle);
            byApplication.computeIfAbsent(appKey, k -> new ArrayList<>()).add(row);
        }

        List<ResolvedRow> resolvedRows = new ArrayList<>(byApplication.size());
        int conflictingDuplicatesResolved = 0;

        for (List<ParsedRow> group : byApplication.values()) {
            if (group.size() == 1) {
                resolvedRows.add(new ResolvedRow(group.get(0), false));
            } else {
                List<ParsedRow> sorted = new ArrayList<>(group);
                sorted.sort(conflictWinnerComparator());
                ParsedRow winner = sorted.get(0);
                conflictingDuplicatesResolved += (sorted.size() - 1);

                StringBuilder conflictDetail = new StringBuilder();
                conflictDetail.append("Kept row ").append(winner.rowNumber)
                        .append(" (").append(describeStage(winner)).append(" — furthest funnel stage); ignored ");

                List<String> droppedSummaries = new ArrayList<>();
                for (int i = 1; i < sorted.size(); i++) {
                    ParsedRow dropped = sorted.get(i);
                    droppedSummaries.add("row " + dropped.rowNumber + " (" + describeStage(dropped) + ")");
                }
                conflictDetail.append(String.join(", ", droppedSummaries)).append(". Please verify in Discovered.");

                issues.add(new DataIssue(
                        winner.rowNumber,
                        IssueType.CONFLICTING_DUPLICATE,
                        IssueSeverity.WARNING,
                        emptyToNull(winner.candidateName),
                        emptyToNull(winner.email),
                        emptyToNull(winner.jobTitle),
                        winner.hiringManager,
                        emptyToNull(winner.status),
                        String.join("; ", droppedSummaries),
                        conflictDetail.toString()
                ));

                resolvedRows.add(new ResolvedRow(winner, true));
            }
        }

        // Step 4: Identify multi-job applicants (same email across multiple distinct jobs)
        Map<String, Set<String>> jobsByEmail = new HashMap<>();
        for (ResolvedRow rr : resolvedRows) {
            ParsedRow r = rr.row;
            if (!r.email.isEmpty() && !r.jobTitle.isEmpty()) {
                jobsByEmail.computeIfAbsent(r.email, k -> new LinkedHashSet<>()).add(r.jobTitle);
            }
        }

        // Step 5: Build CleanedCandidate list and record field-level data issues
        List<CleanedCandidate> cleaned = new ArrayList<>(resolvedRows.size());
        for (ResolvedRow rr : resolvedRows) {
            ParsedRow r = rr.row;

            if (r.candidateName.isEmpty() || r.email.isEmpty() || r.jobTitle.isEmpty() || r.status.isEmpty()) {
                List<String> missingFields = new ArrayList<>();
                if (r.candidateName.isEmpty()) missingFields.add("Candidate Name");
                if (r.email.isEmpty()) missingFields.add("Email");
                if (r.jobTitle.isEmpty()) missingFields.add("Job Title");
                if (r.status.isEmpty()) missingFields.add("Status");
                issues.add(new DataIssue(
                        r.rowNumber,
                        IssueType.MISSING_REQUIRED_FIELD,
                        IssueSeverity.WARNING,
                        emptyToNull(r.candidateName),
                        emptyToNull(r.email),
                        emptyToNull(r.jobTitle),
                        r.hiringManager,
                        emptyToNull(r.status),
                        String.join(", ", missingFields),
                        "Missing required field(s): " + String.join(", ", missingFields) + "."
                ));
            }

            if (r.missingHiringManager) {
                issues.add(new DataIssue(
                        r.rowNumber,
                        IssueType.MISSING_HIRING_MANAGER,
                        IssueSeverity.WARNING,
                        emptyToNull(r.candidateName),
                        emptyToNull(r.email),
                        emptyToNull(r.jobTitle),
                        r.hiringManager,
                        emptyToNull(r.status),
                        "",
                        "No Hiring Manager assigned; grouped under '" + rulesProperties.getUnassignedLabel() + "'."
                ));
            }

            if (r.dateResult.status() == DateParsingService.Status.BLANK) {
                issues.add(new DataIssue(
                        r.rowNumber,
                        IssueType.MISSING_STATUS_DATE,
                        IssueSeverity.WARNING,
                        emptyToNull(r.candidateName),
                        emptyToNull(r.email),
                        emptyToNull(r.jobTitle),
                        r.hiringManager,
                        emptyToNull(r.status),
                        "",
                        "Status Date is blank; candidate was not flagged as stuck and needs date review."
                ));
            } else if (r.dateResult.status() == DateParsingService.Status.UNPARSEABLE) {
                issues.add(new DataIssue(
                        r.rowNumber,
                        IssueType.UNPARSEABLE_DATE,
                        IssueSeverity.ERROR,
                        emptyToNull(r.candidateName),
                        emptyToNull(r.email),
                        emptyToNull(r.jobTitle),
                        r.hiringManager,
                        emptyToNull(r.status),
                        r.dateResult.rawValue(),
                        "Could not parse Status Date '" + r.dateResult.rawValue()
                                + "'. Supported formats: yyyy-mm-dd, d mmm yyyy, m/d/yyyy, or Excel serial date."
                ));
            }

            if (r.invalidScoreRaw != null) {
                issues.add(new DataIssue(
                        r.rowNumber,
                        IssueType.INVALID_ASSESSMENT_SCORE,
                        IssueSeverity.WARNING,
                        emptyToNull(r.candidateName),
                        emptyToNull(r.email),
                        emptyToNull(r.jobTitle),
                        r.hiringManager,
                        emptyToNull(r.status),
                        r.invalidScoreRaw,
                        "Assessment Score '" + r.invalidScoreRaw + "' is not a valid number."
                ));
            } else if (normalizeKey(r.status).equals(ASSESSMENT_COMPLETED) && r.assessmentScore == null) {
                issues.add(new DataIssue(
                        r.rowNumber,
                        IssueType.MISSING_ASSESSMENT_SCORE,
                        IssueSeverity.WARNING,
                        emptyToNull(r.candidateName),
                        emptyToNull(r.email),
                        emptyToNull(r.jobTitle),
                        r.hiringManager,
                        emptyToNull(r.status),
                        "",
                        "Candidate status is 'Assessment Completed' but Assessment Score is blank."
                ));
            }

            List<String> otherJobs = List.of();
            if (!r.email.isEmpty()) {
                Set<String> allJobs = jobsByEmail.get(r.email);
                if (allJobs != null && allJobs.size() > 1) {
                    otherJobs = allJobs.stream()
                            .filter(j -> !normalizeKey(j).equals(normalizeKey(r.jobTitle)))
                            .toList();
                }
            }

            cleaned.add(new CleanedCandidate(
                    r.rowNumber,
                    r.candidateName.isEmpty() ? "(Unnamed candidate)" : r.candidateName,
                    r.email,
                    r.jobTitle.isEmpty() ? "(No job title)" : r.jobTitle,
                    r.hiringManager,
                    r.missingHiringManager,
                    r.status,
                    r.dateResult.date(),
                    r.assessmentScore,
                    rr.hadConflict,
                    otherJobs
            ));
        }

        return new CleaningResult(
                cleaned,
                issues,
                exactDuplicatesRemoved,
                conflictingDuplicatesResolved
        );
    }

    private Comparator<ParsedRow> conflictWinnerComparator() {
        return Comparator
                // 1. Furthest funnel stage wins
                .comparingInt((ParsedRow r) -> rulesProperties.getFunnelRank(r.status)).reversed()
                // 2. Latest valid status date
                .thenComparing(
                        r -> r.dateResult.date(),
                        Comparator.nullsLast(Comparator.reverseOrder())
                )
                // 3. Has assessment score
                .thenComparing(r -> r.assessmentScore == null)
                // 4. Has hiring manager
                .thenComparing(r -> r.missingHiringManager)
                // 5. Earliest row number (deterministic)
                .thenComparingInt(r -> r.rowNumber);
    }

    private static String describeStage(ParsedRow row) {
        String st = row.status.isEmpty() ? "no status" : row.status;
        String dt = row.dateResult.date() != null
                ? row.dateResult.date().toString()
                : (row.dateResult.status() == DateParsingService.Status.UNPARSEABLE
                ? "unparseable date: " + row.dateResult.rawValue()
                : "no date");
        return st + ", " + dt;
    }

    private static String cleanText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String normalizeKey(String value) {
        return cleanText(value).toLowerCase(Locale.ROOT);
    }

    private static String emptyToNull(String value) {
        return (value == null || value.isEmpty()) ? null : value;
    }

    private record ParsedRow(
            int rowNumber,
            String candidateName,
            String email,
            String jobTitle,
            String hiringManager,
            boolean missingHiringManager,
            String status,
            DateParsingService.DateParseResult dateResult,
            Double assessmentScore,
            String invalidScoreRaw
    ) {
    }

    private record ResolvedRow(ParsedRow row, boolean hadConflict) {
    }

    private record ExactKey(
            String name,
            String email,
            String jobTitle,
            String hiringManager,
            String status,
            DateParsingService.Status dateStatus,
            LocalDate date,
            String rawBadDate,
            Double score,
            String rawBadScore
    ) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ExactKey other)) return false;
            return Objects.equals(name, other.name)
                    && Objects.equals(email, other.email)
                    && Objects.equals(jobTitle, other.jobTitle)
                    && Objects.equals(hiringManager, other.hiringManager)
                    && Objects.equals(status, other.status)
                    && dateStatus == other.dateStatus
                    && Objects.equals(date, other.date)
                    && Objects.equals(rawBadDate, other.rawBadDate)
                    && Objects.equals(score, other.score)
                    && Objects.equals(rawBadScore, other.rawBadScore);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, email, jobTitle, hiringManager, status, dateStatus, date, rawBadDate, score, rawBadScore);
        }
    }

    public record CleaningResult(
            List<CleanedCandidate> candidates,
            List<DataIssue> issues,
            int exactDuplicatesRemoved,
            int conflictingDuplicatesResolved
    ) {
    }
}
