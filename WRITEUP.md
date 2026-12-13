# Stuck Candidates Reporter — Write-Up

## 1. The Problem & Output Choice

Every Monday, the customer's office manager spends two hours manually filtering last week's applicant spreadsheet to figure out who is stuck and emailing each hiring manager their list. The real risk isn't just wasted time — messy rows (blank hiring managers, mixed date formats, duplicate entries, missing status dates) make it easy to silently drop qualified applicants or send hiring managers stale names.

**Why I chose a Web UI + Copyable Email Drafts + 3-Sheet `.xlsx` Export:**
- **Browser UI (React + TypeScript):** The office manager drags in the weekly export (`.xlsx` or `.csv`), sets the report date if needed, and immediately sees stuck candidates grouped by Hiring Manager — with a separate **Data Issues** tab so problem rows are never hidden.
- **Ready-to-send Email Draft per Hiring Manager:** Each manager section includes a one-click **"Copy Email Draft"** button (and preview) listing each stuck candidate, why they are stuck, how many days they have been waiting, and the suggested next action. That directly removes the Monday copy-paste bottleneck.
- **3-Sheet `.xlsx` Download (`Stuck`, `Data Issues`, `Summary`):** Fits naturally into how a 60-person home services team already shares operational tracking sheets, and scales to 10,000+ rows via streaming Excel generation.

---

## 2. Definition of "Done" *(written before building)*

The tool is done when all of these are true:

1. **Input:** Accepts `.xlsx` or `.csv` with the 7 expected columns (`Candidate Name`, `Email`, `Job Title`, `Hiring Manager`, `Status`, `Status Date`, `Assessment Score`), regardless of column order and without breaking on extra unknown columns.
2. **Cleaning:** Parses all 3 date formats (`yyyy-mm-dd`, `d mmm yyyy`, `m/d/yyyy`) and Excel serial dates into one standard date (`yyyy-MM-dd`). Unparseable dates are reported as data issues instead of crashing.
3. **Duplicates:** Exact duplicates are collapsed. Conflicting rows for the same person and job are resolved by the rule below and flagged for review.
4. **Stuck detection:** Every non-terminal candidate is evaluated against the configured thresholds, producing deterministic results for the same file and report date.
5. **Grouping:** Stuck candidates are grouped by hiring manager, with blank hiring managers clearly grouped under `"Unassigned"`.
6. **Data issues:** Missing `Status Date`, missing `Assessment Score` on `Assessment Completed`, missing `Hiring Manager`, unparseable/future dates, unknown extra columns, empty files, exact duplicates, and conflicts are listed separately and never silently dropped.
7. **Output:** Viewable on screen (with ready-to-send email drafts) and downloadable as a 3-sheet `.xlsx` (`Stuck`, `Data Issues`, `Summary`).
8. **Verified against the sample export:** 47 rows in, 1 exact duplicate removed, `Rejected` never flagged, all 5 multi-job applicants kept as separate applications, and the 2 conflicting pairs flagged and resolved.
9. **Automated tests:** Unit and integration tests cover date parsing, deduplication, conflict resolution, every stuck threshold boundary, messy CSVs, empty files, and 15,000-row exports.

---

## 3. "Stuck" Rules

`Age = reportDate − Status Date` (in calendar days). `reportDate` defaults to today and can be overridden. A candidate is flagged as stuck when **`Age > threshold`**. All thresholds live in `backend/src/main/resources/application.yml` so they can be changed without touching code.

| Status | Stuck After | Why They Are Stuck | Suggested Next Action |
|---|---|---|---|
| `New candidate` | > 3 days | Unreviewed applicant | Review application and decide whether to send assessment |
| `Send Assessment` | > 3 days | Assessment sent, not completed | Follow up with candidate to complete their assessment |
| `Assessment Completed` | > 3 days | Finished assessment, nobody called | Review assessment score and call candidate for phone screen |
| `Interview Requested` | > 5 days | Invited to interview, never booked | Follow up with candidate to book an interview slot |
| `Interview Scheduled` | > 7 days | No status update for over a week | Confirm interview happened and update candidate status |
| `Offer Sent` | > 7 days | Pending offer for over a week | Follow up with candidate on pending offer |
| `Rejected` *(Hired, Withdrawn, Declined, Disqualified)* | Never (terminal) | — | — |

**Edge-case rules:**
- **Missing or unparseable `Status Date`:** Not flagged as stuck; reported in **Data Issues** so the office manager can fix it.
- **Conflicting rows (same email + same job):** Keep the **furthest funnel stage** and flag both rows in **Data Issues** for manual verification.
- **Same person, different jobs:** Kept as separate applications (deduplication key is `(email, jobTitle)`) and annotated with their other active jobs.
- **`Assessment Completed` with no score:** Still evaluated for being stuck, and flagged in **Data Issues**.

---

## 4. Questions I Would Ask the Customer

1. Are these thresholds right (`3 / 3 / 3 / 5 / 7 / 7` days), and should they vary by job role (e.g., urgent trades like HVAC Technicians vs. Office Assistant)?
2. Who owns the `Electrician` applicants, who currently have no hiring manager assigned?
3. When the same candidate appears twice for the same job with conflicting statuses (e.g., `Offer Sent` on Nov 24 and `New candidate` on Nov 30), should the **furthest funnel stage** or the **newest status date** win?
4. Besides `Rejected`, which statuses in Discovered are terminal (`Hired`, `Withdrawn`, `Declined`)?
5. When running on a past export, should the default report date be today's run date or the latest date in the file?
6. Should candidates with missing `Status Date` stay only in the office manager's Data Issues list, or also appear in a "Needs Check" section for their hiring manager?
7. Does the office manager want one combined workbook (current behavior) or separate files / automated weekly emails sent directly to each hiring manager?

---

## 5. Evidence of Self-Verification

Full test output and live HTTP logs are recorded in [`docs/VERIFICATION.md`](docs/VERIFICATION.md). Highlights:

- **Automated tests:** **38/38** Spring Boot / JUnit 5 tests pass (date parsing, dedupe, conflicts, every threshold boundary, sample export, messy CSV, empty files, 400 validation, and 15,000-row export) + **7/7** frontend Vitest tests + clean `tsc -b && vite build`.
- **Provided sample `.xlsx` (`reportDate = 2026-12-01`):**
  - `47` raw rows → `1` exact duplicate collapsed (`Hana Lee`, Row 47) → `2` conflicting pairs resolved & flagged (`Tara Reyes` / HVAC kept `Offer Sent`; `Rosa Lopez` / Plumber kept `Interview Scheduled`) → `44` unique applications.
  - `24` stuck candidates grouped into `Dana Wu` (12), `Mike Torres` (6), and `Unassigned` (6 Electrician roles).
  - `0` `Rejected` candidates flagged; all `5` multi-job applicants preserved separately; `20` data issues reported (10 missing HM, 5 missing status date, 2 conflicts, 2 missing assessment scores on `Assessment Completed`, 1 exact duplicate).
- **Messy, empty & scale checks:**
  - `sample-data/messy-edge-cases.csv`: reordered columns + 2 unknown columns (`Referral Source`, `Phone Number`), bad/future/blank dates, invalid score, duplicates, conflicts, and unknown status — handled cleanly with 0 crashes.
  - 0-byte and header-only CSVs return a clean empty report with an `EMPTY_FILE` notice.
  - 15,000-row synthetic CSV processed in **~4.0s** (JSON) and exported as a 3-sheet `.xlsx` (925 KB) in **~8.6s**.

---

## 6. What I Would Build Next & Reuse Across 200 Customers

### What I would build next for this customer
1. **Eliminate the manual export/upload:** Pull weekly applicant data directly from Discovered via API or scheduled job every Monday morning.
2. **One-click or scheduled delivery:** Send each hiring manager their own digest via email (or SMS/Slack for field managers who aren't at a desk), and route the **Unassigned + Data Issues** summary directly to the office manager.
3. **Fix root-cause gaps upstream:** Alert the office manager once when an open role (like `Electrician`) has no default hiring manager, rather than flagging 10 unassigned candidates every week.
4. **Role-specific thresholds & business days:** Allow different SLAs per role and exclude weekends/holidays.
5. **Lightweight follow-up tracking:** Let hiring managers mark "called — left voicemail" so the next Monday's digest shows context instead of repeating the same alert cold.

### What can be reused across Discovered's other 200 customers
Nearly the entire backend is customer-agnostic and can serve as a shared **Pipeline SLA & Bottleneck Alerting** module:
- **Shared core (identical for all 200 customers):**
  - **Ingestion & Data-Hygiene Layer:** tolerant `.csv`/`.xlsx` header mapping, multi-format date parsing, exact vs. conflicting duplicate resolution, multi-job applicant preservation, and structured `Data Issues` reporting.
  - **Config-Driven Stuck Engine:** thresholds, funnel stage order, terminal statuses, and suggested next actions are already externalized in configuration (`application.yml` today; per-tenant DB/JSON settings in production).
  - **Owner Digest & Export Renderer:** owner grouping (`Hiring Manager` / `Recruiter` / `Branch`), safe `"Unassigned"` routing, email draft formatting, and streaming 3-sheet `.xlsx` generation.
- **Swapped per customer via config (no code changes):** stage names & funnel order, per-stage or per-role SLA thresholds, default fallback owner for unassigned roles, and delivery channel/schedule.
