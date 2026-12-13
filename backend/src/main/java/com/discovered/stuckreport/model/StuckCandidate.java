package com.discovered.stuckreport.model;

import java.time.LocalDate;
import java.util.List;

public record StuckCandidate(
        int sourceRowNumber,
        String candidateName,
        String email,
        String jobTitle,
        String hiringManager,
        String status,
        LocalDate statusDate,
        Double assessmentScore,
        long daysInStatus,
        int thresholdDays,
        long daysOverThreshold,
        String stuckReason,
        String suggestedNextAction,
        List<String> otherJobsApplied,
        boolean hadConflict
) {
}
