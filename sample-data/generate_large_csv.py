"""Generate a synthetic 15,000-row CSV applicant export for stress testing."""
from pathlib import Path

OUT = Path(__file__).parent / "large-15000-rows.csv"
TOTAL_ROWS = 15_000

MANAGERS = ["Dana Wu", "Mike Torres", "Sam Patel", ""]
JOBS = ["HVAC Technician", "Plumber", "Electrician", "Office Assistant", "Customer Service Rep"]
STATUSES = [
    "New candidate",
    "Send Assessment",
    "Assessment Completed",
    "Interview Requested",
    "Interview Scheduled",
    "Offer Sent",
    "Rejected",
]
DATES = ["2026-11-10", "15 Nov 2026", "11/20/2026", "2026-11-29", ""]

with OUT.open("w", encoding="utf-8", newline="\n") as f:
    f.write("Candidate Name,Email,Job Title,Hiring Manager,Status,Status Date,Assessment Score\n")
    for i in range(1, TOTAL_ROWS + 1):
        name = f"Test Candidate {i}"
        email = f"candidate{i}@example.com"
        job = JOBS[i % len(JOBS)]
        hm = "" if job == "Electrician" else MANAGERS[i % len(MANAGERS)]
        status = STATUSES[i % len(STATUSES)]
        date_val = DATES[i % len(DATES)]
        score = "" if (i % 9 == 0) else str(60 + (i % 40))
        f.write(f"{name},{email},{job},{hm},{status},{date_val},{score}\n")

print(f"Wrote {TOTAL_ROWS:,} rows to {OUT}")
