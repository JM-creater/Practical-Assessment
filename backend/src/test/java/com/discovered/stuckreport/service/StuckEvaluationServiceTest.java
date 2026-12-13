package com.discovered.stuckreport.service;

import com.discovered.stuckreport.config.StuckRulesProperties;
import com.discovered.stuckreport.model.CleanedCandidate;
import com.discovered.stuckreport.model.IssueType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StuckEvaluationServiceTest {

    private StuckEvaluationService service;
    private static final LocalDate REPORT_DATE = LocalDate.of(2026, 12, 1);

    @BeforeEach
    void setUp() {
        service = new StuckEvaluationService(TestRulesFactory.defaultRules());
    }

    @ParameterizedTest
    @CsvSource({
            "New candidate, 3",
            "Send Assessment, 3",
            "Assessment Completed, 3",
            "Interview Requested, 5",
            "Interview Scheduled, 7",
            "Offer Sent, 7"
    })
    void enforcesExactStuckThresholdBoundaryForEachStatus(String status, int thresholdDays) {
        // Exactly at threshold -> NOT stuck
        CleanedCandidate atBoundary = candidate(2, "At Boundary", "at@example.com", "Dana Wu",
                status, REPORT_DATE.minusDays(thresholdDays));
        // 1 day past threshold -> STUCK
        CleanedCandidate pastBoundary = candidate(3, "Past Boundary", "past@example.com", "Dana Wu",
                status, REPORT_DATE.minusDays(thresholdDays + 1));

        StuckEvaluationService.EvaluationResult result = service.evaluate(List.of(atBoundary, pastBoundary), REPORT_DATE);

        assertThat(result.totalStuck()).isEqualTo(1);
        assertThat(result.groups()).hasSize(1);
        assertThat(result.groups().get(0).candidates()).hasSize(1);
        assertThat(result.groups().get(0).candidates().get(0).candidateName()).isEqualTo("Past Boundary");
        assertThat(result.groups().get(0).candidates().get(0).daysInStatus()).isEqualTo(thresholdDays + 1);
        assertThat(result.groups().get(0).candidates().get(0).daysOverThreshold()).isEqualTo(1);
        assertThat(result.groups().get(0).candidates().get(0).stuckReason()).isNotBlank();
        assertThat(result.groups().get(0).candidates().get(0).suggestedNextAction()).isNotBlank();
    }

    @Test
    void terminalStatusesAreNeverFlaggedAsStuck() {
        List<CleanedCandidate> terminal = List.of(
                candidate(2, "A", "a@example.com", "Mike Torres", "Rejected", REPORT_DATE.minusDays(40)),
                candidate(3, "B", "b@example.com", "Mike Torres", "Hired", REPORT_DATE.minusDays(30)),
                candidate(4, "C", "c@example.com", "Dana Wu", "Withdrawn", REPORT_DATE.minusDays(20))
        );

        StuckEvaluationService.EvaluationResult result = service.evaluate(terminal, REPORT_DATE);

        assertThat(result.totalStuck()).isEqualTo(0);
        assertThat(result.groups()).isEmpty();
    }

    @Test
    void missingDateAndFutureDateAreNotFlaggedAsStuck() {
        CleanedCandidate missingDate = candidate(2, "No Date", "nodate@example.com", "Dana Wu",
                "Assessment Completed", null);
        CleanedCandidate futureDate = candidate(3, "Future Date", "future@example.com", "Dana Wu",
                "Assessment Completed", REPORT_DATE.plusDays(2));

        StuckEvaluationService.EvaluationResult result = service.evaluate(List.of(missingDate, futureDate), REPORT_DATE);

        assertThat(result.totalStuck()).isEqualTo(0);
        assertThat(result.evaluationIssues()).anyMatch(i -> i.issueType() == IssueType.FUTURE_STATUS_DATE);
    }

    @Test
    void groupsByHiringManagerWithUnassignedLastAndGeneratesEmailDrafts() {
        CleanedCandidate c1 = candidate(2, "Zoe", "zoe@example.com", "Unassigned", "Offer Sent", REPORT_DATE.minusDays(15));
        CleanedCandidate c2 = candidate(3, "Alex", "alex@example.com", "Mike Torres", "Assessment Completed", REPORT_DATE.minusDays(10));
        CleanedCandidate c3 = candidate(4, "Bea", "bea@example.com", "Dana Wu", "Interview Requested", REPORT_DATE.minusDays(10));

        StuckEvaluationService.EvaluationResult result = service.evaluate(List.of(c1, c2, c3), REPORT_DATE);

        assertThat(result.groups()).extracting(g -> g.hiringManager())
                .containsExactly("Dana Wu", "Mike Torres", "Unassigned");
        assertThat(result.groups().get(2).unassigned()).isTrue();
        assertThat(result.unassignedStuckCount()).isEqualTo(1);
        assertThat(result.groups().get(0).emailDraft()).contains("Hi Dana Wu,").contains("Bea");
        assertThat(result.groups().get(2).emailDraft()).contains("no Hiring Manager assigned").contains("Zoe");
    }

    private static CleanedCandidate candidate(
            int row, String name, String email, String hm, String status, LocalDate date
    ) {
        return new CleanedCandidate(
                row, name, email, "HVAC Technician", hm, "Unassigned".equals(hm),
                status, date, 85.0, false, List.of()
        );
    }
}
