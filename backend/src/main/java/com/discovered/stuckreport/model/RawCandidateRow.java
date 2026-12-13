package com.discovered.stuckreport.model;

public record RawCandidateRow(
        int rowNumber,
        String candidateName,
        String email,
        String jobTitle,
        String hiringManager,
        String status,
        String rawStatusDate,
        Double excelDateSerial,
        String rawAssessmentScore
) {
}
