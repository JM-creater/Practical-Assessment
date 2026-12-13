# Definition of "Done", Stuck Rules & Customer Questions

*(Written before building, based on the customer request and inspection of the sample export.)*

## Definition of "Done"

The feature is done when all of these are true:

1. **Input:** The user can upload a `.xlsx` or `.csv` file with the 7 columns (`Candidate Name`, `Email`, `Job Title`, `Hiring Manager`, `Status`, `Status Date`, `Assessment Score`), including when columns are reordered or extra unknown columns are present.
2. **Cleaning:** All 3 date formats (`yyyy-mm-dd`, `d mmm yyyy`, `m/d/yyyy`) and Excel serial dates are parsed into one standard date (`yyyy-MM-dd`). Unparseable dates are reported as data issues, not crashed on.
3. **Duplicates:** Exact duplicates are collapsed. Conflicting rows for the same person and job are resolved by the rule below and flagged.
4. **Stuck detection:** Every non-terminal candidate is checked against the thresholds, and the result is deterministic for the same file and report date.
5. **Grouping:** Stuck candidates are grouped by hiring manager, with blanks under `"Unassigned"`.
6. **Data issues:** Missing `Status Date`, missing `Assessment Score` on `Assessment Completed`, missing `Hiring Manager`, unparseable dates, extra unknown columns, empty files, exact duplicates removed, and conflicts are listed separately and never silently dropped.
7. **Output:** The user can view the results on screen (with ready-to-send hiring manager summaries / copyable email drafts) and download them as `.xlsx` with 3 sheets (`Stuck`, `Data Issues`, `Summary`).
8. **Verified against the sample:** 47 rows in, 1 exact duplicate removed (`hana.lee@example.com` / HVAC Technician), `Rejected` never flagged, the 5 multi-job applicants kept as separate applications, and the 2 conflicting pairs (`tara.reyes@example.com` / HVAC Technician, `rosa.lopez@example.com` / Plumber) flagged and resolved.
9. **Tests:** Unit and integration tests cover date parsing, deduplication, conflict resolution, each stuck threshold, reordered/extra columns, empty files, and 10,000+ row exports.

---

## "Stuck" Rules

`Age = reportDate − Status Date` (in calendar days). The `reportDate` defaults to today and can be overridden in the UI or via the API parameter.

| Status | Stuck after (days > threshold) | Why they are stuck | Suggested next action |
|---|---|---|---|
| `New candidate` | > 3 days | New applicant has not been reviewed or sent an assessment | Review application and send assessment or move to next step |
| `Send Assessment` | > 3 days | Assessment link sent, candidate has not completed it | Follow up with candidate to complete their assessment |
| `Assessment Completed` | > 3 days | Finished assessment, nobody has called or advanced them | Review assessment score and call candidate for a phone screen |
| `Interview Requested` | > 5 days | Invited to interview, never booked a time | Follow up with candidate to book an interview slot |
| `Interview Scheduled` | > 7 days | Interview stage has not been updated for over a week | Confirm interview outcome and update candidate status |
| `Offer Sent` | > 7 days | Offer pending with no status update for over a week | Follow up with candidate on pending offer |
| `Rejected` *(and other terminal statuses: Hired, Withdrawn, Declined)* | Never (terminal) | — | — |

*(Note on boundary condition: a candidate is stuck when `age > threshold`, e.g., sitting in `Interview Scheduled` for more than 7 days = 8+ days; or sitting in `Assessment Completed` for more than 3 days = 4+ days. Thresholds are externalized in `application.yml` so they can be tuned without code changes.)*

### Edge-Case Rules
- **Missing `Status Date`:** Not flagged as stuck (age cannot be computed); reported as a `MISSING_STATUS_DATE` data issue so the office manager can follow up.
- **Unparseable `Status Date`:** Not crashed on; reported as an `UNPARSEABLE_DATE` data issue.
- **Future `Status Date` (`Status Date > reportDate`):** Not flagged as stuck; reported as a `FUTURE_STATUS_DATE` data issue.
- **Conflicting rows (same normalized email and same job title):** Keep the furthest funnel stage (`New candidate` → `Send Assessment` → `Assessment Completed` → `Interview Requested` → `Interview Scheduled` → `Offer Sent` → `Hired`/`Rejected`; tie-break by latest date, then non-blank score/manager) and flag as a `CONFLICTING_DUPLICATE` data issue showing both rows for manual review.
- **Exact duplicate rows:** Collapse into a single record and log an `EXACT_DUPLICATE` data issue.
- **Same person, different jobs:** Kept as separate applications (deduplication key is `(email, jobTitle)`), and annotated with their other active job titles so hiring managers have full context.
- **Missing `Hiring Manager`:** Kept in the stuck report under `"Unassigned"` and flagged as a `MISSING_HIRING_MANAGER` data issue.
- **`Assessment Completed` with no `Assessment Score`:** Still evaluated for being stuck, and flagged as a `MISSING_ASSESSMENT_SCORE` data issue.
- **Reordered columns / unknown extra columns:** Columns are matched by header name (case-insensitive); extra columns are safely ignored and logged as an `UNKNOWN_COLUMN` informational issue.
- **Empty file (0 bytes or headers-only):** Returns a clean empty report with an `EMPTY_FILE` notice instead of failing.

---

## Questions for the Customer

1. Are these thresholds right (3 / 3 / 3 / 5 / 7 / 7 days), and should they be configurable per status or per job role (e.g., urgent trades like HVAC vs. Office Assistant)?
2. Who owns the `Electrician` applicants, who currently have no hiring manager assigned?
3. For conflicting duplicate rows (same person, same job, e.g., `Offer Sent` on Nov 24 vs. `New candidate` on Nov 30), should the **furthest funnel stage** or the **newest status date** win?
4. Besides `Rejected`, which statuses in Discovered are terminal (e.g., `Hired`, `Withdrawn`, `Declined`)?
5. When running the report on a past export, should "today" default to the run date or the latest date in the file?
6. Should rows with missing `Status Date` be excluded from the hiring manager's stuck list (shown only to the office manager in Data Issues), or also surfaced to the hiring manager?
7. Does the office manager prefer one combined `.xlsx` workbook (with a sheet per view) or individual email drafts / files per hiring manager — and would she eventually want one-click email sending?

---

## Output Format Rationale

- **Interactive Web UI (React + TypeScript):** Gives the office manager an immediate, scannable Monday-morning view grouped by Hiring Manager (with a dedicated **Data Issues** tab so messy rows are never hidden) plus a one-click **"Copy Email Draft"** button per hiring manager so each list is genuinely *ready to send* in seconds.
- **Downloadable `.xlsx` Workbook (3 sheets: `Stuck`, `Data Issues`, `Summary`):** Fits naturally into how a 60-person home services team already shares operational tracking sheets, and preserves full auditability for both hiring managers and the office manager.
