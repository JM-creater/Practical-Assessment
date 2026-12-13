# What to Build Next & How to Reuse Across 200 Customers

## What I Would Build Next for This Customer

Right now, this tool cuts the office manager's Monday morning work from **two hours of spreadsheet filtering** down to **under two minutes** (upload export, review Data Issues, copy each hiring manager's email draft or download the Excel workbook). If this were a real 60-person home services customer, here is what I would build next, in order of impact:

1. **Remove the manual Monday export & upload:** Connect directly to Discovered via API or scheduled weekly export so the report runs automatically every Monday at 7:00 AM without anyone downloading a spreadsheet.
2. **One-click or scheduled email / SMS delivery:** Instead of copying email drafts manually, send each hiring manager their own concise Monday digest (email or Slack/SMS — especially helpful for field managers like HVAC/Plumbing leads who live on their phones) and send the **Unassigned + Data Issues** summary straight to the office manager.
3. **Fix root-cause data gaps upstream:** Alert the office manager once when an open job (like `Electrician`) has no default Hiring Manager assigned, so those 10 unassigned candidates stop happening every week.
4. **Role-specific thresholds & business-day math:** Let the customer tune thresholds per job (e.g., urgent trades like HVAC Technicians flagged after 2 business days instead of 3 calendar days) and exclude weekends/holidays.
5. **Snooze / "Already Followed Up" tracking:** Store lightweight week-over-week history so hiring managers can mark a candidate as "left voicemail — check back Thursday" instead of seeing the same name without context next Monday.

---

## What Can Be Reused for Discovered's Other 200 Customers

Almost the entire backend engine is already customer-agnostic and can be packaged as a shared **"Pipeline SLA & Bottleneck Alerting"** capability across all 200 customers:

- **Reusable Core (same across all 200 customers):**
  - **Normalization & Data-Hygiene Layer** (`FileParsingService`, `DateParsingService`, `CandidateCleaningService`): header-tolerant ingestion, multi-format date parsing, exact vs. conflicting duplicate resolution, multi-job applicant preservation, and a structured `Data Issues` audit feed. Every customer's ATS data has these same messy patterns.
  - **Rule-Driven SLA Engine** (`StuckEvaluationService`): status thresholds, funnel stage ordering, terminal status lists, and suggested next actions are externalized in configuration (`application.yml` today; a per-tenant JSON/database config tomorrow) rather than hardcoded.
  - **Grouped Digest & Multi-Channel Renderer**: grouping by owner (`Hiring Manager`, `Recruiter`, or `Branch Manager`), handling `"Unassigned"` safely, and rendering both a human-readable email digest and a 3-sheet Excel report (`Stuck`, `Data Issues`, `Summary`).
- **Customer-Specific Configuration (swapped per tenant without code changes):**
  - Custom status names and funnel order (each customer may have slightly different stage labels in Discovered)
  - Per-status or per-job SLA thresholds (e.g., 2 days vs. 7 days)
  - Default owner fallback rules (e.g., route unassigned `Electrician` roles to the Operations Lead)
  - Delivery channel and schedule (Monday 8 AM email vs. daily Slack digest vs. CSV/XLSX download)

In short: **one shared pipeline-health engine + per-customer rule config** turns a one-off Monday spreadsheet workaround into a sticky, zero-maintenance feature across the entire 200-customer base.
