import type { ReportSummary } from '../types/report';
import { formatDurationMs, formatNumber, sortThresholdEntries } from '../utils/formatters';

interface SummaryBarProps {
  summary: ReportSummary;
  reportDate: string;
  fileName: string;
}

export function SummaryBar({ summary, reportDate, fileName }: SummaryBarProps) {
  const duplicatesCleaned =
    summary.exactDuplicatesRemoved + summary.conflictingDuplicatesResolved;
  const thresholds = sortThresholdEntries(summary.thresholdsDays ?? {});

  return (
    <section className="summary-section" aria-label="Report summary">
      <div className="summary-meta-strip">
        <span className="summary-meta-file" title={fileName}>
          Source: <strong>{fileName}</strong>
        </span>
        <span className="summary-meta-sep" aria-hidden="true">
          &bull;
        </span>
        <span>
          As of <strong>{reportDate}</strong>
        </span>
      </div>

      <div className="kpi-grid">
        <article className="kpi-card">
          <span className="kpi-label">Rows Read</span>
          <strong className="kpi-value">{formatNumber(summary.totalRawRows)}</strong>
          <span className="kpi-sub">
            {formatNumber(summary.uniqueApplications)} unique applications
          </span>
        </article>

        <article
          className={`kpi-card${summary.stuckCandidates > 0 ? ' kpi-card--accent-red' : ' kpi-card--accent-green'}`}
        >
          <span className="kpi-label">Stuck Candidates</span>
          <strong className="kpi-value">{formatNumber(summary.stuckCandidates)}</strong>
          <span className="kpi-sub">
            {summary.stuckCandidates === 0
              ? 'All active candidates on track'
              : 'Past stage follow-up threshold'}
          </span>
        </article>

        <article
          className={`kpi-card${summary.unassignedStuckCount > 0 ? ' kpi-card--accent-amber' : ''}`}
        >
          <span className="kpi-label">Hiring Managers</span>
          <div className="kpi-value-row">
            <strong className="kpi-value">{formatNumber(summary.hiringManagerGroups)}</strong>
            {summary.unassignedStuckCount > 0 && (
              <span className="badge badge--amber">
                {formatNumber(summary.unassignedStuckCount)} Unassigned
              </span>
            )}
          </div>
          <span className="kpi-sub">
            {summary.unassignedStuckCount > 0
              ? 'Includes unassigned candidates needing owner'
              : 'Groups with stuck candidates'}
          </span>
        </article>

        <article
          className={`kpi-card${summary.totalDataIssues > 0 ? ' kpi-card--accent-amber' : ''}`}
        >
          <span className="kpi-label">Data Issues</span>
          <strong className="kpi-value">{formatNumber(summary.totalDataIssues)}</strong>
          <span className="kpi-sub">
            {summary.totalDataIssues === 0
              ? 'No export anomalies detected'
              : 'Flagged for review in Data Issues tab'}
          </span>
        </article>

        <article className="kpi-card">
          <span className="kpi-label">Duplicates Cleaned</span>
          <strong className="kpi-value">{formatNumber(duplicatesCleaned)}</strong>
          <span className="kpi-sub">
            {formatNumber(summary.exactDuplicatesRemoved)} exact &middot;{' '}
            {formatNumber(summary.conflictingDuplicatesResolved)} conflicts
          </span>
        </article>

        <article className="kpi-card">
          <span className="kpi-label">Processing Time</span>
          <strong className="kpi-value">{formatDurationMs(summary.processingTimeMs)}</strong>
          <span className="kpi-sub">Server-side analysis</span>
        </article>
      </div>

      {summary.ignoredColumns && summary.ignoredColumns.length > 0 && (
        <div className="alert alert--info" role="status">
          <div className="alert-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2">
              <circle cx="12" cy="12" r="10" />
              <line x1="12" y1="16" x2="12" y2="12" />
              <line x1="12" y1="8" x2="12.01" y2="8" />
            </svg>
          </div>
          <div className="alert-body">
            <strong>Ignored extra columns ({summary.ignoredColumns.length}):</strong>{' '}
            {summary.ignoredColumns.map((col, index) => (
              <span key={col}>
                <code>{col}</code>
                {index < summary.ignoredColumns.length - 1 ? ', ' : ''}
              </span>
            ))}
          </div>
        </div>
      )}

      {thresholds.length > 0 && (
        <details className="thresholds-strip" open>
          <summary className="thresholds-summary">
            <span className="thresholds-title">Active Thresholds</span>
            <span className="thresholds-caption">
              Candidates exceeding these days in status are flagged as stuck
            </span>
          </summary>
          <div className="thresholds-pills">
            {thresholds.map(([status, days]) => (
              <span key={status} className="threshold-pill">
                <span className="threshold-status">{status}</span>
                <span className="threshold-days">&gt;{days}d</span>
              </span>
            ))}
          </div>
        </details>
      )}
    </section>
  );
}
