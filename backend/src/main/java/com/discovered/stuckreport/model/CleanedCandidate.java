package com.discovered.stuckreport.model;

import java.time.LocalDate;
import java.util.List;

public record CleanedCandidate(
        int sourceRowNumber,
        String candidateName,
        String email,
        String jobTitle,
        String hiringManager,
        boolean missingHiringManager,
        String status,
        LocalDate statusDate,
        Double assessmentScore,
        boolean hadConflict,
        List<String> otherJobsApplied
) {
}
