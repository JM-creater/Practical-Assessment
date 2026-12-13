package com.discovered.stuckreport;

import com.discovered.stuckreport.model.IssueType;
import com.discovered.stuckreport.model.StuckCandidate;
import com.discovered.stuckreport.model.StuckReportResponse;
import com.discovered.stuckreport.service.ExcelExportService;
import com.discovered.stuckreport.service.ReportOrchestrationService;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReportOrchestrationService orchestrationService;

    @Autowired
    private ExcelExportService excelExportService;

    @Test
    void verifiesSampleExportRequirementsAndDeterminism() throws Exception {
        Path samplePath = Path.of("..", "Forward Deployed AI Engineer - Practical Exercise Sample Export.xlsx");
        assertThat(samplePath).exists();
        byte[] bytes = Files.readAllBytes(samplePath);
        LocalDate reportDate = LocalDate.of(2026, 12, 1);

        StuckReportResponse run1 = orchestrationService.generateReport(samplePath.getFileName().toString(), bytes, reportDate);
        StuckReportResponse run2 = orchestrationService.generateReport(samplePath.getFileName().toString(), bytes, reportDate);

        // Determinism
        assertThat(run1.stuck()).isEqualTo(run2.stuck());
        assertThat(run1.issues()).isEqualTo(run2.issues());

        // Exact DoD #8 assertions
        assertThat(run1.summary().totalRawRows()).isEqualTo(47);
        assertThat(run1.summary().exactDuplicatesRemoved()).isEqualTo(1);
        assertThat(run1.summary().conflictingDuplicatesResolved()).isEqualTo(2);
        assertThat(run1.summary().uniqueApplications()).isEqualTo(44);

        // Rejected never flagged
        List<StuckCandidate> allStuck = run1.stuck().stream()
                .flatMap(g -> g.candidates().stream())
                .toList();
        assertThat(allStuck).noneMatch(c -> "Rejected".equalsIgnoreCase(c.status()));

        // Grouped by hiring manager including Unassigned
        assertThat(run1.stuck()).extracting(g -> g.hiringManager())
                .containsExactly("Dana Wu", "Mike Torres", "Unassigned");

        // The 2 conflicting pairs are flagged
        assertThat(run1.issues().stream()
                .filter(i -> i.issueType() == IssueType.CONFLICTING_DUPLICATE)
                .count()).isEqualTo(2);

        // 5 missing status dates, 10 missing hiring managers, 2 missing assessment scores on Assessment Completed
        assertThat(run1.summary().issueCountsByType().get("MISSING_STATUS_DATE")).isEqualTo(5);
        assertThat(run1.summary().issueCountsByType().get("MISSING_HIRING_MANAGER")).isEqualTo(10);
        assertThat(run1.summary().issueCountsByType().get("MISSING_ASSESSMENT_SCORE")).isEqualTo(2);

        // Multi-job applicant Rosa Lopez appears separately for Plumber (resolved conflict -> Interview Scheduled) and HVAC Technician
        List<StuckCandidate> rosaEntries = allStuck.stream()
                .filter(c -> "rosa.lopez@example.com".equalsIgnoreCase(c.email()))
                .toList();
        assertThat(rosaEntries).hasSize(2);
        assertThat(rosaEntries).extracting(StuckCandidate::jobTitle)
                .containsExactlyInAnyOrder("Plumber", "HVAC Technician");

        // Verify 3-sheet Excel export
        byte[] exportedXlsx = excelExportService.exportToXlsx(run1);
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(exportedXlsx))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(3);
            assertThat(wb.getSheetName(0)).isEqualTo("Stuck");
            assertThat(wb.getSheetName(1)).isEqualTo("Data Issues");
            assertThat(wb.getSheetName(2)).isEqualTo("Summary");
            assertThat(wb.getSheetAt(0).getLastRowNum()).isEqualTo(run1.summary().stuckCandidates());
            assertThat(wb.getSheetAt(1).getLastRowNum()).isEqualTo(run1.issues().size());
        }
    }

    @Test
    void handlesReorderedAndExtraUnknownColumnsInCsvViaApi() throws Exception {
        String csv = "\uFEFFExtra Notes,Status Date,Status,Hiring Manager,Job Title,Email,Candidate Name,Assessment Score,Source\n"
                + "note1,11/10/2026,Assessment Completed,Dana Wu,Office Assistant,a@example.com,Alice A,88,Indeed\n"
                + "note2,12 Nov 2026,Interview Requested,,Electrician,b@example.com,Bob B,75,Referral\n"
                + "note3,not-a-date,Offer Sent,Mike Torres,Plumber,c@example.com,Carl C,90,Web\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "messy.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/reports/stuck")
                        .file(file)
                        .param("reportDate", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalRawRows").value(3))
                .andExpect(jsonPath("$.summary.stuckCandidates").value(2))
                .andExpect(jsonPath("$.summary.ignoredColumns.length()").value(2))
                .andExpect(jsonPath("$.summary.issueCountsByType.UNKNOWN_COLUMN").value(1))
                .andExpect(jsonPath("$.summary.issueCountsByType.UNPARSEABLE_DATE").value(1))
                .andExpect(jsonPath("$.summary.issueCountsByType.MISSING_HIRING_MANAGER").value(1));
    }

    @Test
    void handlesEmptyFilesGracefullyWithoutCrashing() throws Exception {
        MockMultipartFile zeroBytes = new MockMultipartFile("file", "empty.csv", "text/csv", new byte[0]);
        mockMvc.perform(multipart("/api/reports/stuck").file(zeroBytes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalRawRows").value(0))
                .andExpect(jsonPath("$.summary.stuckCandidates").value(0))
                .andExpect(jsonPath("$.summary.issueCountsByType.EMPTY_FILE").value(1));

        String headersOnly = "Candidate Name,Email,Job Title,Hiring Manager,Status,Status Date,Assessment Score\n";
        MockMultipartFile headersOnlyFile = new MockMultipartFile(
                "file", "headers-only.csv", "text/csv", headersOnly.getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/reports/stuck").file(headersOnlyFile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalRawRows").value(0))
                .andExpect(jsonPath("$.summary.issueCountsByType.EMPTY_FILE").value(1));
    }

    @Test
    void returnsClear400WhenRequiredColumnsAreMissing() throws Exception {
        String badCsv = "Candidate Name,Email,Status\nAlice,a@example.com,New candidate\n";
        MockMultipartFile file = new MockMultipartFile(
                "file", "missing-cols.csv", "text/csv", badCsv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/reports/stuck").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Job Title")));
    }

    @Test
    void processesAndExports15000RowsQuickly() throws Exception {
        int totalRows = 15_000;
        StringBuilder sb = new StringBuilder(totalRows * 90);
        sb.append("Candidate Name,Email,Job Title,Hiring Manager,Status,Status Date,Assessment Score\n");
        String[] managers = {"Dana Wu", "Mike Torres", "Sam Patel", ""};
        String[] jobs = {"HVAC Technician", "Plumber", "Electrician", "Office Assistant"};
        String[] statuses = {"Assessment Completed", "Interview Requested", "Interview Scheduled", "Rejected"};
        String[] dates = {"2026-11-10", "15 Nov 2026", "11/20/2026", "2026-11-30"};

        for (int i = 1; i <= totalRows; i++) {
            sb.append("Candidate ").append(i).append(',')
                    .append("cand").append(i).append("@example.com,")
                    .append(jobs[i % jobs.length]).append(',')
                    .append(managers[i % managers.length]).append(',')
                    .append(statuses[i % statuses.length]).append(',')
                    .append(dates[i % dates.length]).append(',')
                    .append(i % 10 == 0 ? "" : "82")
                    .append('\n');
        }

        byte[] csvBytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        MockMultipartFile largeFile = new MockMultipartFile("file", "large-15000.csv", "text/csv", csvBytes);

        long start = System.currentTimeMillis();
        mockMvc.perform(multipart("/api/reports/stuck")
                        .file(largeFile)
                        .param("reportDate", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalRawRows").value(totalRows))
                .andExpect(jsonPath("$.summary.stuckCandidates").value(org.hamcrest.Matchers.greaterThan(5000)));

        MvcResult exportRes = mockMvc.perform(multipart("/api/reports/stuck/export")
                        .file(largeFile)
                        .param("reportDate", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".xlsx")))
                .andReturn();
        long elapsedMs = System.currentTimeMillis() - start;

        assertThat(exportRes.getResponse().getContentAsByteArray().length).isGreaterThan(50_000);
        assertThat(elapsedMs).isLessThan(15_000L);
    }
}
