package com.discovered.stuckreport.model;

import java.util.List;
import java.util.Map;

public record ReportSummary(
        int totalRawRows,
        int exactDuplicatesRemoved,
        int conflictingDuplicatesResolved,
        int uniqueApplications,
        int stuckCandidates,
        int hiringManagerGroups,
        int unassignedStuckCount,
        int totalDataIssues,
        Map<String, Integer> issueCountsByType,
        Map<String, Integer> stuckCountsByStatus,
        long processingTimeMs,
        Map<String, Integer> thresholdsDays,
        List<String> ignoredColumns
) {
}
