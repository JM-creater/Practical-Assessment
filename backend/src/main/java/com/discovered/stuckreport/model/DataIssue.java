package com.discovered.stuckreport.model;

public record DataIssue(
        Integer rowNumber,
        IssueType issueType,
        IssueSeverity severity,
        String candidateName,
        String email,
        String jobTitle,
        String hiringManager,
        String status,
        String rawValue,
        String message
) {
}
