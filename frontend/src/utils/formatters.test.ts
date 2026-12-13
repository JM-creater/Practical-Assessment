import { describe, expect, it } from 'vitest';
import type { DataIssue, HiringManagerGroup } from '../types/report';
import {
  filterDataIssues,
  filterStuckGroups,
  formatDurationMs,
  formatIssueTypeLabel,
  getOverdueLevel,
  getTodayLocalDate,
  parseContentDispositionFilename,
  sortThresholdEntries,
} from './formatters';

describe('formatters & filtering utilities', () => {
  it('formats local date as YYYY-MM-DD', () => {
    const date = new Date(2026, 11, 1, 9, 30, 0);
    expect(getTodayLocalDate(date)).toBe('2026-12-01');
  });

  it('formats issue types into readable labels', () => {
    expect(formatIssueTypeLabel('MISSING_STATUS_DATE')).toBe('Missing Status Date');
    expect(formatIssueTypeLabel('CONFLICTING_DUPLICATE')).toBe('Conflicting Duplicate');
    expect(formatIssueTypeLabel('CUSTOM_WARNING_TYPE')).toBe('Custom Warning Type');
  });

  it('orders pipeline thresholds in recruiting stage order', () => {
    const sorted = sortThresholdEntries({
      'Offer Sent': 7,
      'New candidate': 3,
      'Interview Requested': 5,
      'Send Assessment': 3,
      'Custom Stage': 10,
    });
    expect(sorted.map(([status]) => status)).toEqual([
      'New candidate',
      'Send Assessment',
      'Interview Requested',
      'Offer Sent',
      'Custom Stage',
    ]);
  });

  it('extracts filename from Content-Disposition header with fallback', () => {
    expect(
      parseContentDispositionFilename(
        'attachment; filename="stuck-candidates-report-2026-12-01.xlsx"',
        '2026-12-13',
      ),
    ).toBe('stuck-candidates-report-2026-12-01.xlsx');

    expect(parseContentDispositionFilename(null, '2026-12-01')).toBe(
      'stuck-candidates-report-2026-12-01.xlsx',
    );
  });

  it('formats durations and overdue levels cleanly', () => {
    expect(formatDurationMs(42)).toBe('42 ms');
    expect(formatDurationMs(1450)).toBe('1.45 s');
    expect(getOverdueLevel(2)).toBe('moderate');
    expect(getOverdueLevel(6)).toBe('high');
    expect(getOverdueLevel(14)).toBe('critical');
  });

  it('filters stuck groups by search, manager, and status', () => {
    const groups: HiringManagerGroup[] = [
      {
        hiringManager: 'Alice Chen',
        unassigned: false,
        stuckCount: 2,
        emailSubject: 'Stuck candidates',
        emailDraft: 'Hi Alice...',
        candidates: [
          {
            sourceRowNumber: 2,
            candidateName: 'Jane Doe',
            email: 'jane@example.com',
            jobTitle: 'Senior Engineer',
            hiringManager: 'Alice Chen',
            status: 'Interview Requested',
            statusDate: '2026-11-12',
            assessmentScore: 88,
            daysInStatus: 19,
            thresholdDays: 5,
            daysOverThreshold: 14,
            stuckReason: 'Waiting for interview confirmation',
            suggestedNextAction: 'Follow up with candidate',
            otherJobsApplied: [],
            hadConflict: false,
          },
          {
            sourceRowNumber: 5,
            candidateName: 'John Smith',
            email: 'john@example.com',
            jobTitle: 'Product Designer',
            hiringManager: 'Alice Chen',
            status: 'New candidate',
            statusDate: '2026-11-24',
            assessmentScore: null,
            daysInStatus: 7,
            thresholdDays: 3,
            daysOverThreshold: 4,
            stuckReason: 'Unreviewed',
            suggestedNextAction: 'Review resume',
            otherJobsApplied: ['UX Lead'],
            hadConflict: true,
          },
        ],
      },
      {
        hiringManager: 'Unassigned',
        unassigned: true,
        stuckCount: 1,
        emailSubject: 'Unassigned candidates',
        emailDraft: 'Needs assignment',
        candidates: [
          {
            sourceRowNumber: 9,
            candidateName: 'Sam Patel',
            email: 'sam@example.com',
            jobTitle: 'QA Analyst',
            hiringManager: 'Unassigned',
            status: 'Offer Sent',
            statusDate: '2026-11-15',
            assessmentScore: 91,
            daysInStatus: 16,
            thresholdDays: 7,
            daysOverThreshold: 9,
            stuckReason: 'No response to offer',
            suggestedNextAction: 'Assign owner and call candidate',
            otherJobsApplied: [],
            hadConflict: false,
          },
        ],
      },
    ];

    const bySearch = filterStuckGroups(groups, { search: 'jane', manager: '', status: '' });
    expect(bySearch).toHaveLength(1);
    expect(bySearch[0].candidates).toHaveLength(1);
    expect(bySearch[0].candidates[0].candidateName).toBe('Jane Doe');

    const byManager = filterStuckGroups(groups, {
      search: '',
      manager: 'Unassigned',
      status: '',
    });
    expect(byManager).toHaveLength(1);
    expect(byManager[0].unassigned).toBe(true);

    const byStatus = filterStuckGroups(groups, {
      search: '',
      manager: '',
      status: 'New candidate',
    });
    expect(byStatus).toHaveLength(1);
    expect(byStatus[0].candidates[0].candidateName).toBe('John Smith');
  });

  it('filters data issues by type and search query', () => {
    const issues: DataIssue[] = [
      {
        rowNumber: 12,
        issueType: 'MISSING_STATUS_DATE',
        severity: 'ERROR',
        candidateName: 'Lee Wong',
        email: 'lee@example.com',
        jobTitle: 'Data Engineer',
        hiringManager: 'Bob',
        status: 'New candidate',
        rawValue: '',
        message: 'Status date is missing; candidate cannot be evaluated.',
      },
      {
        rowNumber: 18,
        issueType: 'EXACT_DUPLICATE',
        severity: 'INFO',
        candidateName: 'Maria Cruz',
        email: 'maria@example.com',
        jobTitle: 'PM',
        hiringManager: 'Alice',
        status: 'Send Assessment',
        rawValue: null,
        message: 'Exact duplicate row removed.',
      },
    ];

    expect(filterDataIssues(issues, { issueType: 'MISSING_STATUS_DATE', search: '' })).toHaveLength(1);
    expect(filterDataIssues(issues, { issueType: '', search: 'maria' })).toHaveLength(1);
    expect(filterDataIssues(issues, { issueType: '', search: '12' })).toHaveLength(1);
  });
});
