# Verification Evidence

This document records the automated and live end-to-end checks run against the tool on normal, messy, empty, invalid, and 15,000-row inputs.

---

## 1. Automated Test Suites

### Backend (JUnit 5 + Spring Boot MockMvc — 38/38 Passed)
Command:
```powershell
cd backend
.\mvnw.cmd test
```
Result:
```text
[INFO] Running com.discovered.stuckreport.ReportIntegrationTest
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0 -- in ReportIntegrationTest
[INFO] Running com.discovered.stuckreport.service.CandidateCleaningServiceTest
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in CandidateCleaningServiceTest
[INFO] Running com.discovered.stuckreport.service.DateParsingServiceTest
[INFO] Tests run: 20, Failures: 0, Errors: 0, Skipped: 0 -- in DateParsingServiceTest
[INFO] Running com.discovered.stuckreport.service.StuckEvaluationServiceTest
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0 -- in StuckEvaluationServiceTest
[INFO]
[INFO] Results:
[INFO] Tests run: 38, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

What the tests cover:
- **Date parsing (`DateParsingServiceTest`, 20 cases):** `yyyy-mm-dd`, `d mmm yyyy` (case-insensitive & single-digit day), `d MMMM yyyy`, `d-MMM-yyyy`, `m/d/yyyy`, ISO timestamps, Excel serial dates (numeric & stringified), blank/null dates, and strict rejection of unparseable / impossible dates (`TBD`, `not-a-date`, `2026-02-30`, `2026-13-01`, `13/40/2026`).
- **Cleaning & deduplication (`CandidateCleaningServiceTest`, 4 cases):** exact duplicate collapsing, conflicting same-person+same-job resolution by furthest funnel stage, multi-job applicant preservation with `otherJobsApplied`, and missing/invalid field issue reporting.
- **Stuck rules (`StuckEvaluationServiceTest`, 9 cases):** exact boundary checks (`age == threshold` NOT stuck, `age == threshold + 1` STUCK) for all 6 active statuses (`3, 3, 3, 5, 7, 7` days), terminal statuses never flagged (`Rejected`, `Hired`, `Withdrawn`), missing & future dates excluded from stuck, and hiring manager grouping (`Unassigned` last) + email draft generation.
- **End-to-end API & Excel (`ReportIntegrationTest`, 5 cases):** real provided `.xlsx` sample verification & determinism, reordered/extra columns CSV with UTF-8 BOM, 0-byte & header-only empty CSVs, 400 validation on missing columns, and 15,000-row parse + 3-sheet `.xlsx` export.

### Frontend (Vitest + TypeScript + Vite Build — 7/7 Passed)
Commands:
```powershell
cd frontend
npm test
npm run build
```
Result:
```text
 ✓ src/utils/formatters.test.ts (7 tests) 29ms
 Test Files  1 passed (1)
      Tests  7 passed (7)

> tsc -b && vite build
✓ 36 modules transformed.
dist/index.html                   0.79 kB │ gzip:  0.49 kB
dist/assets/index-CRR1H2-v.css   19.61 kB │ gzip:  4.38 kB
dist/assets/index-7Lnxk1jY.js   257.27 kB │ gzip: 78.66 kB
✓ built in 2.63s
```

---

## 2. Live HTTP End-to-End Verification (5 Scenarios)

Ran against the packaged Spring Boot server (`stuck-candidates-backend-0.1.0.jar` on `http://localhost:8080`).

### Scenario 1: Provided Sample Export (`.xlsx`, `reportDate = 2026-12-01`)
- **HTTP Status:** `200 OK`
- **Counts Verified Against Definition of "Done":**
  - `totalRawRows`: **47**
  - `exactDuplicatesRemoved`: **1** (Row 47, `Hana Lee` — `HVAC Technician`, duplicate of Row 5)
  - `conflictingDuplicatesResolved`: **2**
    - `Tara Reyes` (`HVAC Technician`): kept Row 25 (`Offer Sent`, `2026-11-24` — furthest stage) over Row 24 (`New candidate`, `2026-11-30`) and flagged for review. *(7 days in `Offer Sent` is right at the `>7d` threshold, so not yet stuck on Dec 1.)*
    - `Rosa Lopez` (`Plumber`): kept Row 6 (`Interview Scheduled`, `2026-11-17` — furthest stage) over Row 48 (`New candidate`, `2026-11-28`) and flagged for review. *(14 days in `Interview Scheduled` → flagged stuck!)*
  - `uniqueApplications`: **44**
  - `stuckCandidates`: **24** (`Rejected` candidates: **0** flagged)
  - **Multi-job applicants preserved (all 5):** `lena.lee`, `rosa.lopez`, `eli.kim`, `pia.lee`, `ivan.santos` kept as separate applications and cross-annotated (`otherJobsApplied`).
  - **Grouped by Hiring Manager:**
    - `Dana Wu`: **12** stuck
    - `Mike Torres`: **6** stuck
    - `Unassigned`: **6** stuck (all `Electrician` roles)
  - **Data Issues (20 total, none silently dropped):**
    - `MISSING_HIRING_MANAGER`: 10
    - `MISSING_STATUS_DATE`: 5
    - `CONFLICTING_DUPLICATE`: 2
    - `MISSING_ASSESSMENT_SCORE`: 2 (`Assessment Completed` with blank score: Rows 7 and 35)
    - `EXACT_DUPLICATE`: 1
- **Excel Export (`POST /api/reports/stuck/export`):**
  - `9,924 bytes`, `Content-Disposition: attachment; filename="stuck-candidates-report-2026-12-01.xlsx"`
  - Verified 3 sheets: `Stuck` (25 rows incl. header), `Data Issues` (21 rows incl. header), `Summary` (36 rows).

Sample generated email draft (`Dana Wu`):
```text
Subject: Weekly Stuck Candidates — Dana Wu (12 to review, 2026-12-01)

Hi Dana Wu,

Here are 12 candidates stuck in your hiring pipeline as of 2026-12-01:

1. Ana Kim (ana.kim@example.com) — Customer Service Rep
   Status: Send Assessment since 2026-11-11 (20 days stuck, Assessment Score: 72)
   Why stuck: Assessment sent 20 days ago with no completion (threshold: >3 days)
   Next action: Follow up with candidate to complete their assessment
...
```

### Scenario 2: Messy Edge-Cases CSV (`sample-data/messy-edge-cases.csv`, `reportDate = 2026-12-01`)
- **Input:** 13 rows with columns in reversed/arbitrary order + 2 unknown extra columns (`Referral Source`, `Phone Number`), 3 date formats, unparseable date (`not-a-date`), blank date, future date (`2026-12-10`), missing hiring manager, missing score on `Assessment Completed`, invalid score (`N/A`), exact duplicate, conflicting duplicate, multi-job applicant, terminal `Rejected`, and unknown status (`Background Check`).
- **Result (`HTTP 200`, `152 ms`):**
  - `1` exact duplicate collapsed, `1` conflict resolved, `11` unique applications, `7` stuck across 3 groups (including `Unassigned`), `10` data issues surfaced cleanly across all 10 issue types, `ignoredColumns: ["Referral Source", "Phone Number"]`.

### Scenario 3: Empty Files (`empty-zero-bytes.csv` & `empty-headers-only.csv`)
- **0-byte file:** `HTTP 200`, `0` stuck, `EMPTY_FILE` warning (`"Uploaded file is empty (0 bytes). No candidate rows to evaluate."`).
- **Header-only file:** `HTTP 200`, `0` stuck, `EMPTY_FILE` warning (`"CSV file has headers but 0 candidate rows."`).

### Scenario 4: Missing Required Columns
- **Input:** CSV with only `Candidate Name,Email,Status`.
- **Result:** `HTTP 400 Bad Request`
  ```json
  {
    "error": "INVALID_INPUT",
    "message": "Missing required column(s): Job Title, Hiring Manager, Status Date, Assessment Score",
    "details": ["Job Title", "Hiring Manager", "Status Date", "Assessment Score"]
  }
  ```

### Scenario 5: Large File Stress Test (`sample-data/large-15000-rows.csv`, 15,000 rows)
- **JSON Report (`POST /api/reports/stuck`):** `HTTP 200` in **3.98 s** (`15,000` raw rows → `7,714` stuck across 4 groups, `9,238` data issues).
- **Excel Export (`POST /api/reports/stuck/export`):** `HTTP 200` in **8.60 s**, `925,004 bytes` streaming `.xlsx` (`Stuck`: 7,715 rows, `Data Issues`: 9,239 rows, `Summary`: 35 rows).
