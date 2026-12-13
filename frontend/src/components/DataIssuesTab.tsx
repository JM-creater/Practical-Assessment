import { useEffect, useMemo, useState } from 'react';
import type { DataIssue } from '../types/report';
import {
  filterDataIssues,
  formatIssueTypeLabel,
  formatNumber,
} from '../utils/formatters';

interface DataIssuesTabProps {
  issues: DataIssue[];
  issueCountsByType: Record<string, number>;
}

const PAGE_SIZE = 50;

export function DataIssuesTab({ issues, issueCountsByType }: DataIssuesTabProps) {
  const [selectedType, setSelectedType] = useState('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(1);

  const issueTypeChips = useMemo(() => {
    const counts = new Map<string, number>();
    for (const [type, count] of Object.entries(issueCountsByType ?? {})) {
      if (count > 0) {
        counts.set(type, count);
      }
    }
    for (const issue of issues) {
      if (!counts.has(issue.issueType)) {
        counts.set(issue.issueType, 0);
      }
    }
    // Recompute exact counts from issues array if map missed any
    const exactCounts = new Map<string, number>();
    for (const issue of issues) {
      exactCounts.set(issue.issueType, (exactCounts.get(issue.issueType) ?? 0) + 1);
    }
    for (const [type, count] of exactCounts.entries()) {
      counts.set(type, count);
    }

    return Array.from(counts.entries()).sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]));
  }, [issues, issueCountsByType]);

  const filteredIssues = useMemo(
    () =>
      filterDataIssues(issues, {
        search,
        issueType: selectedType,
      }),
    [issues, search, selectedType],
  );

  useEffect(() => {
    setPage(1);
  }, [search, selectedType, issues]);

  const totalPages = Math.max(1, Math.ceil(filteredIssues.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages);
  const startIndex = (safePage - 1) * PAGE_SIZE;
  const visibleIssues = filteredIssues.slice(startIndex, startIndex + PAGE_SIZE);

  if (issues.length === 0) {
    return (
      <div className="card empty-state">
        <div className="empty-state-icon empty-state-icon--success" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="2">
            <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14" />
            <polyline points="22 4 12 14.01 9 11.01" />
          </svg>
        </div>
        <h3>No data issues detected</h3>
        <p>All rows in this export had valid dates, statuses, owners, and no duplicate conflicts.</p>
      </div>
    );
  }

  return (
    <div className="tab-content-stack">
      <div className="card issues-toolbar">
        <div className="chip-bar" role="group" aria-label="Filter by issue type">
          <button
            type="button"
            className={`filter-chip${selectedType === '' ? ' filter-chip--active' : ''}`}
            onClick={() => setSelectedType('')}
          >
            All <span className="chip-count">{formatNumber(issues.length)}</span>
          </button>
          {issueTypeChips.map(([type, count]) => (
            <button
              key={type}
              type="button"
              className={`filter-chip${selectedType === type ? ' filter-chip--active' : ''}`}
              onClick={() => setSelectedType(type)}
            >
              {formatIssueTypeLabel(type)}{' '}
              <span className="chip-count">{formatNumber(count)}</span>
            </button>
          ))}
        </div>

        <div className="issues-search-row">
          <label htmlFor="issues-search-input" className="sr-only">
            Search data issues
          </label>
          <input
            id="issues-search-input"
            type="search"
            className="text-input issues-search-input"
            placeholder="Search by row #, candidate, manager, raw value, or message…"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          {(search || selectedType) && (
            <button
              type="button"
              className="btn-ghost btn-sm"
              onClick={() => {
                setSearch('');
                setSelectedType('');
              }}
            >
              Clear filters
            </button>
          )}
          <div className="filter-summary">
            Showing <strong>{formatNumber(filteredIssues.length)}</strong> of{' '}
            <strong>{formatNumber(issues.length)}</strong> issues
          </div>
        </div>
      </div>

      {filteredIssues.length === 0 ? (
        <div className="card empty-state">
          <h3>No matching data issues</h3>
          <p>Adjust your search text or issue type filter to see flagged rows.</p>
        </div>
      ) : (
        <div className="card issues-table-card">
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th scope="col">Row #</th>
                  <th scope="col">Severity</th>
                  <th scope="col">Issue Type</th>
                  <th scope="col">Candidate / Job / Manager / Status</th>
                  <th scope="col">Raw Value</th>
                  <th scope="col">Message</th>
                </tr>
              </thead>
              <tbody>
                {visibleIssues.map((issue, idx) => {
                  const severityClass = `severity-badge--${issue.severity.toLowerCase()}`;
                  const contextParts = [
                    issue.jobTitle ? `Job: ${issue.jobTitle}` : null,
                    issue.hiringManager ? `HM: ${issue.hiringManager}` : null,
                    issue.status ? `Status: ${issue.status}` : null,
                  ].filter((item): item is string => Boolean(item));

                  return (
                    <tr key={`${startIndex + idx}-${issue.rowNumber ?? 'na'}-${issue.issueType}`}>
                      <td className="cell-nowrap cell-mono">
                        {issue.rowNumber !== null ? issue.rowNumber : '—'}
                      </td>
                      <td className="cell-nowrap">
                        <span className={`severity-badge ${severityClass}`}>
                          {issue.severity}
                        </span>
                      </td>
                      <td className="cell-nowrap">
                        <span className="issue-type-badge">
                          {formatIssueTypeLabel(issue.issueType)}
                        </span>
                      </td>
                      <td className="cell-context">
                        {issue.candidateName || issue.email ? (
                          <div className="issue-candidate-line">
                            {issue.candidateName && <strong>{issue.candidateName}</strong>}
                            {issue.email && (
                              <span className="issue-email">{issue.email}</span>
                            )}
                          </div>
                        ) : null}
                        {contextParts.length > 0 ? (
                          <div className="issue-meta-line">{contextParts.join(' · ')}</div>
                        ) : !issue.candidateName && !issue.email ? (
                          <span className="text-muted">—</span>
                        ) : null}
                      </td>
                      <td className="cell-raw">
                        {issue.rawValue !== null && issue.rawValue !== '' ? (
                          <code className="raw-value-pill">{issue.rawValue}</code>
                        ) : (
                          <span className="text-muted">—</span>
                        )}
                      </td>
                      <td className="cell-message">{issue.message}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {totalPages > 1 && (
            <div className="pagination-bar">
              <span className="pagination-info">
                Showing {formatNumber(startIndex + 1)}&ndash;
                {formatNumber(Math.min(startIndex + PAGE_SIZE, filteredIssues.length))} of{' '}
                {formatNumber(filteredIssues.length)} issues
              </span>
              <div className="pagination-controls">
                <button
                  type="button"
                  className="btn-secondary btn-xs"
                  disabled={safePage <= 1}
                  onClick={() => setPage((p) => Math.max(1, p - 1))}
                >
                  Previous
                </button>
                <span className="pagination-page">
                  Page {safePage} of {totalPages}
                </span>
                <button
                  type="button"
                  className="btn-secondary btn-xs"
                  disabled={safePage >= totalPages}
                  onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                >
                  Next
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
