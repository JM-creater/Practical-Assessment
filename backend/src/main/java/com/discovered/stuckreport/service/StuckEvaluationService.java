package com.discovered.stuckreport.service;

import com.discovered.stuckreport.config.StuckRulesProperties;
import com.discovered.stuckreport.model.CleanedCandidate;
import com.discovered.stuckreport.model.DataIssue;
import com.discovered.stuckreport.model.HiringManagerGroup;
import com.discovered.stuckreport.model.IssueSeverity;
import com.discovered.stuckreport.model.IssueType;
import com.discovered.stuckreport.model.StuckCandidate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class StuckEvaluationService {

    private final StuckRulesProperties rulesProperties;

    public StuckEvaluationService(StuckRulesProperties rulesProperties) {
        this.rulesProperties = rulesProperties;
    }

    public EvaluationResult evaluate(List<CleanedCandidate> candidates, LocalDate reportDate) {
        List<DataIssue> evaluationIssues = new ArrayList<>();
        Map<String, List<StuckCandidate>> byManager = new LinkedHashMap<>();
        Map<String, Integer> stuckCountsByStatus = new LinkedHashMap<>();

        for (CleanedCandidate candidate : candidates) {
            if (candidate.status() == null || candidate.status().isBlank()) {
                continue;
            }
            if (rulesProperties.isTerminalStatus(candidate.status())) {
                continue;
            }
            if (candidate.statusDate() == null) {
                // Missing or unparseable status date already recorded as a data issue
                continue;
            }

            long daysInStatus = ChronoUnit.DAYS.between(candidate.statusDate(), reportDate);
            if (daysInStatus < 0) {
                evaluationIssues.add(new DataIssue(
                        candidate.sourceRowNumber(),
                        IssueType.FUTURE_STATUS_DATE,
                        IssueSeverity.WARNING,
                        candidate.candidateName(),
                        candidate.email(),
                        candidate.jobTitle(),
                        candidate.hiringManager(),
                        candidate.status(),
                        candidate.statusDate().toString(),
                        "Status Date (" + candidate.statusDate() + ") is after report date (" + reportDate
                                + "); excluded from stuck candidates."
                ));
                continue;
            }

            Optional<StuckRulesProperties.StatusRule> ruleOpt = rulesProperties.findRule(candidate.status());
            int thresholdDays;
            String reason;
            String nextAction;
            String canonicalStatus;

            if (ruleOpt.isPresent()) {
                StuckRulesProperties.StatusRule rule = ruleOpt.get();
                thresholdDays = rule.getDays();
                canonicalStatus = rule.getStatus();
                reason = String.format(rule.getReasonTemplate(), daysInStatus, thresholdDays);
                nextAction = rule.getNextAction();
            } else {
                thresholdDays = rulesProperties.getDefaultThresholdDays();
                canonicalStatus = candidate.status();
                reason = String.format(
                        "Sitting in '%s' for %d days (default threshold: >%d days)",
                        candidate.status(), daysInStatus, thresholdDays
                );
                nextAction = "Review candidate status and follow up with hiring team";
                evaluationIssues.add(new DataIssue(
                        candidate.sourceRowNumber(),
                        IssueType.UNKNOWN_STATUS,
                        IssueSeverity.INFO,
                        candidate.candidateName(),
                        candidate.email(),
                        candidate.jobTitle(),
                        candidate.hiringManager(),
                        candidate.status(),
                        candidate.status(),
                        "Unrecognized status '" + candidate.status() + "'; evaluated using default threshold of >"
                                + thresholdDays + " days."
                ));
            }

            if (daysInStatus > thresholdDays) {
                long daysOver = daysInStatus - thresholdDays;
                StuckCandidate stuck = new StuckCandidate(
                        candidate.sourceRowNumber(),
                        candidate.candidateName(),
                        candidate.email(),
                        candidate.jobTitle(),
                        candidate.hiringManager(),
                        canonicalStatus,
                        candidate.statusDate(),
                        candidate.assessmentScore(),
                        daysInStatus,
                        thresholdDays,
                        daysOver,
                        reason,
                        nextAction,
                        candidate.otherJobsApplied(),
                        candidate.hadConflict()
                );

                byManager.computeIfAbsent(candidate.hiringManager(), k -> new ArrayList<>()).add(stuck);
                stuckCountsByStatus.merge(canonicalStatus, 1, Integer::sum);
            }
        }

        String unassignedLabel = rulesProperties.getUnassignedLabel();
        List<String> managerOrder = new ArrayList<>(byManager.keySet());
        managerOrder.sort((a, b) -> {
            boolean aUnassigned = a.equalsIgnoreCase(unassignedLabel);
            boolean bUnassigned = b.equalsIgnoreCase(unassignedLabel);
            if (aUnassigned != bUnassigned) {
                return aUnassigned ? 1 : -1; // Named hiring managers A-Z first, Unassigned last
            }
            return a.compareToIgnoreCase(b);
        });

        List<HiringManagerGroup> groups = new ArrayList<>(managerOrder.size());
        int totalStuck = 0;
        int unassignedStuckCount = 0;

        for (String manager : managerOrder) {
            List<StuckCandidate> list = byManager.get(manager);
            list.sort(Comparator
                    .comparingLong(StuckCandidate::daysOverThreshold).reversed()
                    .thenComparing(Comparator.comparingLong(StuckCandidate::daysInStatus).reversed())
                    .thenComparing(StuckCandidate::candidateName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(StuckCandidate::jobTitle, String.CASE_INSENSITIVE_ORDER));

            boolean isUnassigned = manager.equalsIgnoreCase(unassignedLabel);
            if (isUnassigned) {
                unassignedStuckCount += list.size();
            }
            totalStuck += list.size();

            String subject = buildEmailSubject(manager, isUnassigned, reportDate, list.size());
            String draft = buildEmailDraft(manager, isUnassigned, reportDate, list);

            groups.add(new HiringManagerGroup(
                    manager,
                    isUnassigned,
                    list.size(),
                    list,
                    subject,
                    draft
            ));
        }

        return new EvaluationResult(
                groups,
                evaluationIssues,
                totalStuck,
                unassignedStuckCount,
                stuckCountsByStatus
        );
    }

    private static String buildEmailSubject(String manager, boolean isUnassigned, LocalDate reportDate, int count) {
        if (isUnassigned) {
            return String.format("Action Needed: %d Unassigned Stuck Candidate%s (%s)",
                    count, count == 1 ? "" : "s", reportDate);
        }
        return String.format("Weekly Stuck Candidates — %s (%d to review, %s)",
                manager, count, reportDate);
    }

    private static String buildEmailDraft(
            String manager,
            boolean isUnassigned,
            LocalDate reportDate,
            List<StuckCandidate> candidates
    ) {
        StringBuilder sb = new StringBuilder();
        if (isUnassigned) {
            sb.append("Hi Team,\n\n");
            sb.append("The following ").append(candidates.size())
                    .append(candidates.size() == 1 ? " candidate is" : " candidates are")
                    .append(" stuck as of ").append(reportDate)
                    .append(" and currently have no Hiring Manager assigned. Please assign an owner and follow up:\n\n");
        } else {
            sb.append("Hi ").append(manager).append(",\n\n");
            sb.append("Here ")
                    .append(candidates.size() == 1 ? "is 1 candidate" : "are " + candidates.size() + " candidates")
                    .append(" stuck in your hiring pipeline as of ").append(reportDate).append(":\n\n");
        }

        int maxInDraft = Math.min(candidates.size(), 100);
        for (int i = 0; i < maxInDraft; i++) {
            StuckCandidate c = candidates.get(i);
            sb.append(i + 1).append(". ").append(c.candidateName());
            if (c.email() != null && !c.email().isBlank()) {
                sb.append(" (").append(c.email()).append(")");
            }
            sb.append(" — ").append(c.jobTitle()).append("\n");
            sb.append("   Status: ").append(c.status())
                    .append(" since ").append(c.statusDate())
                    .append(" (").append(c.daysInStatus()).append(" days stuck");
            if (c.assessmentScore() != null) {
                String scoreStr = c.assessmentScore() == Math.rint(c.assessmentScore())
                        ? String.valueOf(c.assessmentScore().longValue())
                        : String.valueOf(c.assessmentScore());
                sb.append(", Assessment Score: ").append(scoreStr);
            }
            sb.append(")\n");
            sb.append("   Why stuck: ").append(c.stuckReason()).append("\n");
            sb.append("   Next action: ").append(c.suggestedNextAction()).append("\n");
            if (c.otherJobsApplied() != null && !c.otherJobsApplied().isEmpty()) {
                sb.append("   Note: Also applied to ").append(String.join(", ", c.otherJobsApplied())).append("\n");
            }
            if (c.hadConflict()) {
                sb.append("   Note: Duplicate conflicting rows existed in export; verify latest stage in Discovered.\n");
            }
            sb.append("\n");
        }

        if (candidates.size() > maxInDraft) {
            sb.append("...and ").append(candidates.size() - maxInDraft)
                    .append(" more candidates. Please see the attached Excel report for the complete list.\n\n");
        }

        sb.append("Thanks,\nOffice Manager");
        return sb.toString();
    }

    public record EvaluationResult(
            List<HiringManagerGroup> groups,
            List<DataIssue> evaluationIssues,
            int totalStuck,
            int unassignedStuckCount,
            Map<String, Integer> stuckCountsByStatus
    ) {
    }
}
