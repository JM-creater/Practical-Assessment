# Stuck Candidates Reporter

A small, reliable tool that turns a weekly Discovered applicant export (`.xlsx` or `.csv`) into each hiring manager's **"stuck candidates"** action list — ready to review on screen, copy as a ready-to-send email draft, or download as a 3-sheet Excel workbook.

Built to replace a 2-hour Monday-morning spreadsheet routine with a 2-minute workflow.

---

## What It Does (Plain English)

1. **Upload your weekly export** (`.xlsx` or `.csv`) and pick a **Report Date** (defaults to today; set `2026-12-01` when testing the included sample file).
2. **Automatically cleans messy rows without crashing or silently dropping anyone:**
   - Handles mixed date formats (`yyyy-mm-dd`, `d mmm yyyy`, `m/d/yyyy`, and Excel serial dates) and flags unparseable dates.
   - Collapses exact duplicate rows and resolves conflicting rows for the same person + job by keeping the **furthest funnel stage** (while flagging both rows for review).
   - Keeps the same person applying to **multiple different jobs** as separate applications (and shows a badge noting their other jobs).
   - Tolerates columns in any order and safely ignores unrecognized extra columns (listing them as an informational notice).
   - Handles empty files cleanly and scales to **10,000+ row** exports in a few seconds.
3. **Produces ready-to-send hiring manager lists:**
   - Groups stuck candidates by **Hiring Manager** (blanks appear clearly under **`Unassigned`**).
   - Shows **why** each candidate is stuck, **how many days** they've been stuck, and the **suggested next action**.
   - Includes a one-click **"Copy Email Draft"** button per hiring manager + a **Download `.xlsx`** button (3 sheets: `Stuck`, `Data Issues`, `Summary`).
4. **Never hides messy data:**
   - Missing `Status Date`, missing `Hiring Manager`, missing `Assessment Score` on `Assessment Completed`, unparseable dates, duplicates, and conflicts all appear in the **Data Issues** tab and `Data Issues` Excel sheet.

---

## Quick Start (Under 5 Minutes)

### Prerequisites
- **Java 17+** (check with `java -version`)
- **Node.js 18+** and `npm` (check with `node -v`)
- *(Maven is NOT required — the backend includes the Maven Wrapper `mvnw` / `mvnw.cmd`.)*

### 1. Start the Backend (Spring Boot API on port `8080`)

**Windows (PowerShell):**
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

**macOS / Linux:**
```bash
cd backend
./mvnw spring-boot:run
```

Wait until you see `Started StuckReportApplication` (typically 5–10 seconds after first dependency download).

### 2. Start the Frontend (React + TypeScript on port `5173`)

Open a second terminal:
```bash
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173** in your browser.

### 3. Try It With the Sample File
1. Drag and drop `Forward Deployed AI Engineer - Practical Exercise Sample Export.xlsx` into the upload area.
2. Set **Report Date** to `2026-12-01` (since the sample export's dates end on `2026-11-30`).
3. Click **Generate Report**.
4. Explore:
   - **Stuck Candidates** tab — grouped into `Dana Wu`, `Mike Torres`, and `Unassigned` (Electrician roles), with one-click **Copy Email Draft** and **Preview Email**.
   - **Data Issues** tab — filterable list of the 1 exact duplicate removed, 2 conflicting pairs resolved, 5 missing status dates, 10 missing hiring managers, and 2 missing assessment scores on `Assessment Completed`.
   - **Download `.xlsx` Report** — downloads a 3-sheet Excel workbook (`Stuck`, `Data Issues`, `Summary`).

You can also try the messy and edge-case files in `sample-data/`:
- `sample-data/messy-edge-cases.csv` (reordered columns, extra unknown columns, mixed & invalid dates, duplicates, conflicts, multi-job applicant, future date, unknown status)
- `sample-data/empty-headers-only.csv` and `sample-data/empty-zero-bytes.csv`
- `python sample-data/generate_large_csv.py` → generates a 15,000-row stress test file (`sample-data/large-15000-rows.csv`)

---

## "Stuck" Rules & Configuration

Thresholds are configured in `backend/src/main/resources/application.yml` (no code changes needed to tune them).

`Age = reportDate − Status Date` (stuck when `Age > threshold`):

| Status | Stuck After | Suggested Next Action |
|---|---|---|
| `New candidate` | > 3 days | Review application and decide whether to send assessment |
| `Send Assessment` | > 3 days | Follow up with candidate to complete their assessment |
| `Assessment Completed` | > 3 days | Review assessment score and call candidate for phone screen |
| `Interview Requested` | > 5 days | Follow up with candidate to book an interview slot |
| `Interview Scheduled` | > 7 days | Confirm interview happened and update candidate status |
| `Offer Sent` | > 7 days | Follow up with candidate on pending offer |
| `Rejected` *(Hired, Withdrawn, Declined, Disqualified)* | Never (terminal) | — |

---

## Running Tests

### Backend Unit & Integration Tests (JUnit 5 + Spring Boot MockMvc)
Covers date parsing, deduplication, conflict resolution, every stuck threshold boundary, sample export verification, reordered/extra columns, empty files, missing required columns, and a 15,000-row stress + Excel export test.

**Windows:**
```powershell
cd backend
.\mvnw.cmd test
```

**macOS / Linux:**
```bash
cd backend
./mvnw test
```

### Frontend Typecheck & Production Build
```bash
cd frontend
npm run build
```

---

## API Reference

- `GET /api/health` — Returns `{"status": "UP"}`.
- `POST /api/reports/stuck` — Multipart form (`file` + optional `reportDate` as `YYYY-MM-DD`). Returns JSON `{ reportDate, fileName, summary, stuck, issues }`.
- `POST /api/reports/stuck/export` — Same multipart form. Returns downloadable `.xlsx` workbook with 3 sheets (`Stuck`, `Data Issues`, `Summary`).

---

## Project Documentation

- [Submission Write-Up (Definition of "Done", Rules, Questions, Next Steps & Reuse)](WRITEUP.md)
- [Definition of "Done", Stuck Rules & Customer Questions](docs/DEFINITION_OF_DONE.md)
- [What to Build Next & Reuse Across 200 Customers](docs/NEXT_STEPS_AND_REUSE.md)
- [Verification Evidence & Test Results](docs/VERIFICATION.md)

---

## Architecture Overview

```text
backend/  (Java 17, Spring Boot 3.4, Apache POI, OpenCSV)
├── config/StuckRulesProperties.java       # Externalized thresholds & funnel order (application.yml)
├── service/FileParsingService.java        # .xlsx & .csv parsing, header mapping, extra/missing cols, empty files
├── service/DateParsingService.java        # Multi-format & Excel serial date parser (strict calendar validation)
├── service/CandidateCleaningService.java  # Normalization, exact dedupe, conflict resolution, multi-job tracking
├── service/StuckEvaluationService.java    # Threshold evaluation, HM grouping, ready-to-send email drafts
├── service/ExcelExportService.java        # Streaming SXSSFWorkbook 3-sheet .xlsx generator (10k+ rows)
└── controller/StuckReportController.java  # REST API endpoints

frontend/ (React 19, TypeScript, Vite)
├── src/api/reportApi.ts                   # Multipart upload & .xlsx download client
├── src/components/UploadPanel.tsx         # Drag-and-drop upload, report date picker, export button
├── src/components/SummaryBar.tsx          # KPI summary cards & active threshold pills
├── src/components/StuckByManagerView.tsx  # Grouped manager cards, Copy Email Draft, search/filter, pagination
└── src/components/DataIssuesView.tsx      # Filterable, paginated Data Issues audit table
```
