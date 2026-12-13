package com.discovered.stuckreport.service;

import com.discovered.stuckreport.config.StuckRulesProperties;
import com.discovered.stuckreport.model.CleanedCandidate;
import com.discovered.stuckreport.model.IssueType;
import com.discovered.stuckreport.model.RawCandidateRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CandidateCleaningServiceTest {

    private CandidateCleaningService cleaningService;

    @BeforeEach
    void setUp() {
        StuckRulesProperties props = TestRulesFactory.defaultRules();
        cleaningService = new CandidateCleaningService(new DateParsingService(), props);
    }

    @Test
    void collapsesExactDuplicatesAndLogsIssue() {
        RawCandidateRow r1 = new RawCandidateRow(2, "Hana Lee", "hana.lee@example.com", "HVAC Technician",
                "Mike Torres", "Send Assessment", "12 Nov 2026", null, "");
        RawCandidateRow r2 = new RawCandidateRow(47, "Hana Lee", "HANA.LEE@example.com", "HVAC Technician",
                "Mike Torres", "Send Assessment", "2026-11-12", null, "");

        CandidateCleaningService.CleaningResult result = cleaningService.clean(List.of(r1, r2));

        assertThat(result.exactDuplicatesRemoved()).isEqualTo(1);
        assertThat(result.conflictingDuplicatesResolved()).isEqualTo(0);
        assertThat(result.candidates()).hasSize(1);
        assertThat(result.issues()).anyMatch(i -> i.issueType() == IssueType.EXACT_DUPLICATE && i.rowNumber() == 47);
    }

    @Test
    void resolvesConflictingRowsByFurthestFunnelStageAndFlagsConflict() {
        // Row 24 is newer date (Nov 30) but earlier stage (New candidate)
        // Row 25 is older date (Nov 24) but furthest stage (Offer Sent) -> must win
        RawCandidateRow r24 = new RawCandidateRow(24, "Tara Reyes", "tara.reyes@example.com", "HVAC Technician",
                "Mike Torres", "New candidate", "30 Nov 2026", null, "85");
        RawCandidateRow r25 = new RawCandidateRow(25, "Tara Reyes", "tara.reyes@example.com", "HVAC Technician",
                "Mike Torres", "Offer Sent", "24 Nov 2026", null, "85");

        CandidateCleaningService.CleaningResult result = cleaningService.clean(List.of(r24, r25));

        assertThat(result.exactDuplicatesRemoved()).isEqualTo(0);
        assertThat(result.conflictingDuplicatesResolved()).isEqualTo(1);
        assertThat(result.candidates()).hasSize(1);

        CleanedCandidate winner = result.candidates().get(0);
        assertThat(winner.sourceRowNumber()).isEqualTo(25);
        assertThat(winner.status()).isEqualTo("Offer Sent");
        assertThat(winner.statusDate()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(winner.hadConflict()).isTrue();

        assertThat(result.issues()).anyMatch(i -> i.issueType() == IssueType.CONFLICTING_DUPLICATE);
    }

    @Test
    void preservesSamePersonApplyingToDifferentJobs() {
        RawCandidateRow plumber = new RawCandidateRow(6, "Rosa Lopez", "rosa.lopez@example.com", "Plumber",
                "Mike Torres", "Interview Scheduled", "2026-11-17", null, "85");
        RawCandidateRow hvac = new RawCandidateRow(7, "Rosa Lopez", "rosa.lopez@example.com", "HVAC Technician",
                "Mike Torres", "Assessment Completed", "12 Nov 2026", null, "");

        CandidateCleaningService.CleaningResult result = cleaningService.clean(List.of(plumber, hvac));

        assertThat(result.exactDuplicatesRemoved()).isEqualTo(0);
        assertThat(result.conflictingDuplicatesResolved()).isEqualTo(0);
        assertThat(result.candidates()).hasSize(2);
        assertThat(result.candidates().get(0).otherJobsApplied()).containsExactly("HVAC Technician");
        assertThat(result.candidates().get(1).otherJobsApplied()).containsExactly("Plumber");
    }

    @Test
    void flagsMissingHiringManagerMissingDateMissingScoreAndBadDate() {
        RawCandidateRow row1 = new RawCandidateRow(2, "Eli Kim", "eli.kim@example.com", "Electrician",
                "", "Offer Sent", "", null, "91");
        RawCandidateRow row2 = new RawCandidateRow(3, "Pia Lee", "pia.lee@example.com", "Electrician",
                "", "Assessment Completed", "bad-date", null, "");

        CandidateCleaningService.CleaningResult result = cleaningService.clean(List.of(row1, row2));

        assertThat(result.candidates()).hasSize(2);
        assertThat(result.candidates().get(0).hiringManager()).isEqualTo("Unassigned");
        assertThat(result.candidates().get(0).missingHiringManager()).isTrue();

        assertThat(result.issues()).extracting(i -> i.issueType()).contains(
                IssueType.MISSING_HIRING_MANAGER,
                IssueType.MISSING_STATUS_DATE,
                IssueType.UNPARSEABLE_DATE,
                IssueType.MISSING_ASSESSMENT_SCORE
        );
    }
}
