import type { DataIssue, HiringManagerGroup } from '../types/report';

export function getTodayLocalDate(now: Date = new Date()): string {
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function formatDurationMs(ms: number): string {
  if (ms < 1000) return `${Math.round(ms)} ms`;
  return `${(ms / 1000).toFixed(2)} s`;
}

export function formatNumber(value: number): string {
  return value.toLocaleString();
}

const KNOWN_ISSUE_LABELS: Record<string, string> = {
  MISSING_STATUS_DATE: 'Missing Status Date',
  MISSING_HIRING_MANAGER: 'Missing Hiring Manager',
  MISSING_ASSESSMENT_SCORE: 'Missing Assessment Score',
  CONFLICTING_DUPLICATE: 'Conflicting Duplicate',
  EXACT_DUPLICATE: 'Exact Duplicate',
  UNPARSEABLE_DATE: 'Unparseable Date',
  INVALID_DATE: 'Invalid Date',
  FUTURE_DATE: 'Future Date',
  FUTURE_STATUS_DATE: 'Future Status Date',
  MISSING_REQUIRED_FIELD: 'Missing Required Field',
  UNKNOWN_COLUMN: 'Unknown Column',
  IGNORED_COLUMN: 'Ignored Column',
  EMPTY_FILE: 'Empty File',
  MISSING_EMAIL: 'Missing Email',
  MISSING_CANDIDATE_NAME: 'Missing Candidate Name',
  MISSING_JOB_TITLE: 'Missing Job Title',
  MISSING_STATUS: 'Missing Status',
  UNKNOWN_STATUS: 'Unknown Status',
  INVALID_ASSESSMENT_SCORE: 'Invalid Assessment Score',
};

export function formatIssueTypeLabel(issueType: string): string {
  const trimmed = issueType.trim();
  if (!trimmed) return 'Unknown Issue';
  const normalizedKey = trimmed.toUpperCase().replace(/[\s-]+/g, '_');
  if (KNOWN_ISSUE_LABELS[normalizedKey]) {
    return KNOWN_ISSUE_LABELS[normalizedKey];
  }
  if (trimmed.includes('_') || trimmed === trimmed.toUpperCase()) {
    return trimmed
      .toLowerCase()
      .split(/[_\s]+/)
      .filter(Boolean)
      .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
      .join(' ');
  }
  return trimmed;
}

const PIPELINE_STATUS_ORDER = [
  'New candidate',
  'Send Assessment',
  'Assessment Completed',
  'Interview Requested',
  'Interview Scheduled',
  'Offer Sent',
];

export function sortThresholdEntries(thresholdsDays: Record<string, number>): Array<[string, number]> {
  const orderMap = new Map(PIPELINE_STATUS_ORDER.map((s, idx) => [s.toLowerCase(), idx]));
  return Object.entries(thresholdsDays).sort(([a], [b]) => {
    const idxA = orderMap.get(a.toLowerCase());
    const idxB = orderMap.get(b.toLowerCase());
    if (idxA !== undefined && idxB !== undefined) return idxA - idxB;
    if (idxA !== undefined) return -1;
    if (idxB !== undefined) return 1;
    return a.localeCompare(b);
  });
}

export function parseContentDispositionFilename(
  headerValue: string | null,
  fallbackDate: string,
): string {
  if (headerValue) {
    const utf8Match = /filename\*=UTF-8''([^;\n]+)/i.exec(headerValue);
    if (utf8Match && utf8Match[1]) {
      try {
        return decodeURIComponent(utf8Match[1].trim().replace(/^"|"$/g, ''));
      } catch {
        // Fallback below
      }
    }
    const asciiMatch = /filename="?([^";\n]+)"?/i.exec(headerValue);
    if (asciiMatch && asciiMatch[1]) {
      return asciiMatch[1].trim();
    }
  }
  return `stuck-candidates-report-${fallbackDate}.xlsx`;
}

export type OverdueLevel = 'critical' | 'high' | 'moderate';

export function getOverdueLevel(daysOverThreshold: number): OverdueLevel {
  if (daysOverThreshold >= 10) return 'critical';
  if (daysOverThreshold >= 4) return 'high';
  return 'moderate';
}

export interface StuckFilterCriteria {
  search: string;
  manager: string;
  status: string;
}

export function filterStuckGroups(
  groups: HiringManagerGroup[],
  criteria: StuckFilterCriteria,
): HiringManagerGroup[] {
  const query = criteria.search.trim().toLowerCase();
  const managerFilter = criteria.manager;
  const statusFilter = criteria.status;

  const filtered: HiringManagerGroup[] = [];

  for (const group of groups) {
    if (managerFilter && group.hiringManager !== managerFilter) {
      continue;
    }

    const matchingCandidates = group.candidates.filter((candidate) => {
      if (statusFilter && candidate.status !== statusFilter) {
        return false;
      }
      if (!query) {
        return true;
      }
      return (
        candidate.candidateName.toLowerCase().includes(query) ||
        candidate.email.toLowerCase().includes(query) ||
        candidate.jobTitle.toLowerCase().includes(query) ||
        candidate.status.toLowerCase().includes(query) ||
        candidate.hiringManager.toLowerCase().includes(query)
      );
    });

    if (matchingCandidates.length > 0) {
      filtered.push({
        ...group,
        candidates: matchingCandidates,
      });
    }
  }

  return filtered;
}

export interface IssueFilterCriteria {
  search: string;
  issueType: string;
}

export function filterDataIssues(
  issues: DataIssue[],
  criteria: IssueFilterCriteria,
): DataIssue[] {
  const query = criteria.search.trim().toLowerCase();
  const issueTypeFilter = criteria.issueType;

  return issues.filter((issue) => {
    if (issueTypeFilter && issue.issueType !== issueTypeFilter) {
      return false;
    }
    if (!query) {
      return true;
    }
    const haystack = [
      issue.rowNumber !== null ? String(issue.rowNumber) : '',
      issue.issueType,
      formatIssueTypeLabel(issue.issueType),
      issue.severity,
      issue.candidateName ?? '',
      issue.email ?? '',
      issue.jobTitle ?? '',
      issue.hiringManager ?? '',
      issue.status ?? '',
      issue.rawValue ?? '',
      issue.message,
    ]
      .join(' ')
      .toLowerCase();

    return haystack.includes(query);
  });
}

export async function copyTextToClipboard(text: string): Promise<boolean> {
  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // Fall back to textarea copy below
    }
  }

  try {
    const textarea = document.createElement('textarea');
    textarea.value = text;
    textarea.setAttribute('readonly', '');
    textarea.style.position = 'fixed';
    textarea.style.opacity = '0';
    textarea.style.pointerEvents = 'none';
    document.body.appendChild(textarea);
    textarea.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(textarea);
    return ok;
  } catch {
    return false;
  }
}
