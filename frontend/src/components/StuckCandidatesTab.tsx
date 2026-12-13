import { useEffect, useMemo, useState } from 'react';
import type { HiringManagerGroup } from '../types/report';
import {
  copyTextToClipboard,
  filterStuckGroups,
  formatNumber,
  getOverdueLevel,
} from '../utils/formatters';

interface StuckCandidatesTabProps {
  groups: HiringManagerGroup[];
  onPreviewEmail: (group: HiringManagerGroup) => void;
}

const PAGE_SIZE = 50;

interface ManagerGroupCardProps {
  group: HiringManagerGroup;
  totalInOriginalGroup: number;
  isFiltered: boolean;
  onPreviewEmail: (group: HiringManagerGroup) => void;
}

function ManagerGroupCard({
  group,
  totalInOriginalGroup,
  isFiltered,
  onPreviewEmail,
}: ManagerGroupCardProps) {
  const [page, setPage] = useState(1);
  const [copied, setCopied] = useState(false);

  const totalPages = Math.max(1, Math.ceil(group.candidates.length / PAGE_SIZE));

  useEffect(() => {
    setPage(1);
  }, [group.candidates.length, group.hiringManager]);

  const safePage = Math.min(page, totalPages);
  const startIndex = (safePage - 1) * PAGE_SIZE;
  const visibleCandidates = group.candidates.slice(startIndex, startIndex + PAGE_SIZE);

  const handleCopyDraft = async () => {
    const ok = await copyTextToClipboard(group.emailDraft);
    if (ok) {
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2200);
    }
  };

  return (
    <section
      className={`card manager-card${group.unassigned ? ' manager-card--unassigned' : ''}`}
      aria-label={`Hiring manager ${group.hiringManager}`}
    >
      <header className="manager-card-header">
        <div className="manager-title-block">
          <div className="manager-title-row">
            <h3 className="manager-name">{group.hiringManager}</h3>
            {group.unassigned && (
              <span className="badge badge--amber-strong">
                Unassigned &mdash; Needs Owner
              </span>
            )}
            <span className="badge badge--slate">
              {isFiltered && group.candidates.length !== totalInOriginalGroup
                ? `${formatNumber(group.candidates.length)} of ${formatNumber(totalInOriginalGroup)} stuck`
                : `${formatNumber(group.candidates.length)} stuck`}
            </span>
          </div>
          {group.unassigned && (
            <p className="manager-warning-note">
              These candidates have no Hiring Manager listed in the export. Assign an owner before
              following up.
            </p>
          )}
        </div>

        <div className="manager-actions">
          <button
            type="button"
            className="btn-secondary btn-sm"
            onClick={() => onPreviewEmail(group)}
          >
            Preview Email
          </button>
          <button
            type="button"
            className={`btn-action btn-sm${copied ? ' btn-action--copied' : ''}`}
            onClick={handleCopyDraft}
          >
            {copied ? 'Copied!' : 'Copy Email Draft'}
          </button>
        </div>
      </header>

      <div className="table-scroll">
        <table className="data-table">
          <thead>
            <tr>
              <th scope="col">Candidate</th>
              <th scope="col">Job Title</th>
              <th scope="col">Status</th>
              <th scope="col">Status Date</th>
              <th scope="col">Days Stuck</th>
              <th scope="col">Score</th>
              <th scope="col">Why Stuck</th>
              <th scope="col">Suggested Next Action</th>
            </tr>
          </thead>
          <tbody>
            {visibleCandidates.map((candidate) => {
              const overdueLevel = getOverdueLevel(candidate.daysOverThreshold);
              return (
                <tr key={`${candidate.sourceRowNumber}-${candidate.email}-${candidate.jobTitle}`}>
                  <td className="cell-candidate">
                    <div className="candidate-name">{candidate.candidateName}</div>
                    <div className="candidate-email">{candidate.email}</div>
                    {(candidate.otherJobsApplied.length > 0 || candidate.hadConflict) && (
                      <div className="candidate-badges">
                        {candidate.otherJobsApplied.length > 0 && (
                          <span
                            className="micro-badge micro-badge--blue"
                            title={`Also applied to: ${candidate.otherJobsApplied.join(', ')}`}
                          >
                            Other jobs: {candidate.otherJobsApplied.join(', ')}
                          </span>
                        )}
                        {candidate.hadConflict && (
                          <span
                            className="micro-badge micro-badge--amber"
                            title="Multiple conflicting rows were merged for this application"
                          >
                            Conflict resolved
                          </span>
                        )}
                      </div>
                    )}
                  </td>
                  <td className="cell-job">{candidate.jobTitle}</td>
                  <td>
                    <span className="status-pill">{candidate.status}</span>
                  </td>
                  <td className="cell-nowrap cell-mono">{candidate.statusDate}</td>
                  <td className="cell-nowrap">
                    <span className={`overdue-pill overdue-pill--${overdueLevel}`}>
                      <strong>{candidate.daysInStatus}d</strong> (+{candidate.daysOverThreshold}d)
                    </span>
                  </td>
                  <td className="cell-nowrap cell-score">
                    {candidate.assessmentScore !== null ? candidate.assessmentScore : '—'}
                  </td>
                  <td className="cell-reason">{candidate.stuckReason}</td>
                  <td className="cell-action">{candidate.suggestedNextAction}</td>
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
            {formatNumber(Math.min(startIndex + PAGE_SIZE, group.candidates.length))} of{' '}
            {formatNumber(group.candidates.length)} candidates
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
    </section>
  );
}

export function StuckCandidatesTab({ groups, onPreviewEmail }: StuckCandidatesTabProps) {
  const [search, setSearch] = useState('');
  const [managerFilter, setManagerFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');

  const managerOptions = useMemo(
    () => groups.map((g) => ({ name: g.hiringManager, count: g.stuckCount, unassigned: g.unassigned })),
    [groups],
  );

  const statusOptions = useMemo(() => {
    const counts = new Map<string, number>();
    for (const group of groups) {
      for (const candidate of group.candidates) {
        counts.set(candidate.status, (counts.get(candidate.status) ?? 0) + 1);
      }
    }
    return Array.from(counts.entries()).sort((a, b) => b[1] - a[1]);
  }, [groups]);

  const originalCounts = useMemo(
    () => new Map(groups.map((g) => [g.hiringManager, g.candidates.length])),
    [groups],
  );

  const filteredGroups = useMemo(
    () =>
      filterStuckGroups(groups, {
        search,
        manager: managerFilter,
        status: statusFilter,
      }),
    [groups, search, managerFilter, statusFilter],
  );

  const totalStuck = useMemo(
    () => groups.reduce((sum, g) => sum + g.candidates.length, 0),
    [groups],
  );

  const filteredStuckCount = useMemo(
    () => filteredGroups.reduce((sum, g) => sum + g.candidates.length, 0),
    [filteredGroups],
  );

  const hasActiveFilters = Boolean(search.trim() || managerFilter || statusFilter);

  if (totalStuck === 0) {
    return (
      <div className="card empty-state">
        <div className="empty-state-icon empty-state-icon--success" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="2">
            <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14" />
            <polyline points="22 4 12 14.01 9 11.01" />
          </svg>
        </div>
        <h3>No stuck candidates found</h3>
        <p>
          Every active candidate in this export is within their stage threshold (or no active rows
          were present). Check the Data Issues tab if you expected records to appear.
        </p>
      </div>
    );
  }

  return (
    <div className="tab-content-stack">
      <div className="card filter-toolbar">
        <div className="filter-field filter-field--search">
          <label htmlFor="stuck-search-input" className="sr-only">
            Search stuck candidates
          </label>
          <input
            id="stuck-search-input"
            type="search"
            className="text-input"
            placeholder="Search candidate, email, job title, or status…"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>

        <div className="filter-field">
          <label htmlFor="manager-filter-select" className="sr-only">
            Filter by Hiring Manager
          </label>
          <select
            id="manager-filter-select"
            className="select-input"
            value={managerFilter}
            onChange={(event) => setManagerFilter(event.target.value)}
          >
            <option value="">All Hiring Managers ({managerOptions.length})</option>
            {managerOptions.map((opt) => (
              <option key={opt.name} value={opt.name}>
                {opt.name} ({opt.count})
              </option>
            ))}
          </select>
        </div>

        <div className="filter-field">
          <label htmlFor="status-filter-select" className="sr-only">
            Filter by Status
          </label>
          <select
            id="status-filter-select"
            className="select-input"
            value={statusFilter}
            onChange={(event) => setStatusFilter(event.target.value)}
          >
            <option value="">All Statuses ({statusOptions.length})</option>
            {statusOptions.map(([status, count]) => (
              <option key={status} value={status}>
                {status} ({count})
              </option>
            ))}
          </select>
        </div>

        {hasActiveFilters && (
          <button
            type="button"
            className="btn-ghost btn-sm"
            onClick={() => {
              setSearch('');
              setManagerFilter('');
              setStatusFilter('');
            }}
          >
            Clear filters
          </button>
        )}

        <div className="filter-summary">
          Showing <strong>{formatNumber(filteredStuckCount)}</strong> of{' '}
          <strong>{formatNumber(totalStuck)}</strong> stuck
        </div>
      </div>

      {filteredGroups.length === 0 ? (
        <div className="card empty-state">
          <h3>No matching stuck candidates</h3>
          <p>Try broadening your search or clearing the Hiring Manager / Status filters.</p>
          <button
            type="button"
            className="btn-secondary btn-sm"
            onClick={() => {
              setSearch('');
              setManagerFilter('');
              setStatusFilter('');
            }}
          >
            Reset all filters
          </button>
        </div>
      ) : (
        <div className="manager-groups-list">
          {filteredGroups.map((group) => (
            <ManagerGroupCard
              key={group.hiringManager}
              group={group}
              totalInOriginalGroup={originalCounts.get(group.hiringManager) ?? group.stuckCount}
              isFiltered={hasActiveFilters}
              onPreviewEmail={onPreviewEmail}
            />
          ))}
        </div>
      )}
    </div>
  );
}
