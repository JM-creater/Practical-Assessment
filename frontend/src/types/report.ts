export interface StuckReportResponse {
  reportDate: string; // YYYY-MM-DD
  fileName: string;
  summary: ReportSummary;
  stuck: HiringManagerGroup[];
  issues: DataIssue[];
}

export interface ReportSummary {
  totalRawRows: number;
  exactDuplicatesRemoved: number;
  conflictingDuplicatesResolved: number;
  uniqueApplications: number;
  stuckCandidates: number;
  hiringManagerGroups: number;
  unassignedStuckCount: number;
  totalDataIssues: number;
  issueCountsByType: Record<string, number>;
  stuckCountsByStatus: Record<string, number>;
  processingTimeMs: number;
  thresholdsDays: Record<string, number>;
  ignoredColumns: string[];
}

export interface HiringManagerGroup {
  hiringManager: string;
  unassigned: boolean;
  stuckCount: number;
  candidates: StuckCandidate[];
  emailSubject: string;
  emailDraft: string;
}

export interface StuckCandidate {
  sourceRowNumber: number;
  candidateName: string;
  email: string;
  jobTitle: string;
  hiringManager: string;
  status: string;
  statusDate: string; // YYYY-MM-DD
  assessmentScore: number | null;
  daysInStatus: number;
  thresholdDays: number;
  daysOverThreshold: number;
  stuckReason: string;
  suggestedNextAction: string;
  otherJobsApplied: string[];
  hadConflict: boolean;
}

export type IssueSeverity = 'INFO' | 'WARNING' | 'ERROR';

export interface DataIssue {
  rowNumber: number | null;
  issueType: string;
  severity: IssueSeverity;
  candidateName: string | null;
  email: string | null;
  jobTitle: string | null;
  hiringManager: string | null;
  status: string | null;
  rawValue: string | null;
  message: string;
}

export interface ApiErrorResponse {
  error: string;
  message: string;
  details?: string[];
}
