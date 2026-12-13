import { useState } from 'react';
import { ApiRequestError, exportStuckReport, generateStuckReport } from './api/reportApi';
import { DataIssuesTab } from './components/DataIssuesTab';
import { EmailPreviewDialog } from './components/EmailPreviewDialog';
import { StuckCandidatesTab } from './components/StuckCandidatesTab';
import { SummaryBar } from './components/SummaryBar';
import { UploadPanel } from './components/UploadPanel';
import type { UploadErrorState } from './components/UploadPanel';
import type { HiringManagerGroup, StuckReportResponse } from './types/report';
import { formatNumber, getTodayLocalDate } from './utils/formatters';

type ActiveTab = 'stuck' | 'issues';

export function App() {
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [reportDate, setReportDate] = useState<string>(() => getTodayLocalDate());
  const [report, setReport] = useState<StuckReportResponse | null>(null);
  const [activeTab, setActiveTab] = useState<ActiveTab>('stuck');
  const [isGenerating, setIsGenerating] = useState(false);
  const [isExporting, setIsExporting] = useState(false);
  const [error, setError] = useState<UploadErrorState | null>(null);
  const [previewGroup, setPreviewGroup] = useState<HiringManagerGroup | null>(null);

  const handleFileSelect = (file: File | null) => {
    setSelectedFile(file);
    setError(null);
  };

  const handleGenerate = async () => {
    if (!selectedFile) return;
    setIsGenerating(true);
    setError(null);
    try {
      const data = await generateStuckReport(selectedFile, reportDate);
      setReport(data);
      setActiveTab('stuck');
    } catch (err) {
      if (err instanceof ApiRequestError) {
        setError({ message: err.message, details: err.details });
      } else {
        setError({
          message: err instanceof Error ? err.message : 'An unexpected error occurred.',
        });
      }
    } finally {
      setIsGenerating(false);
    }
  };

  const handleExport = async () => {
    if (!selectedFile) return;
    setIsExporting(true);
    setError(null);
    try {
      const { blob, filename } = await exportStuckReport(selectedFile, reportDate);
      const objectUrl = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = objectUrl;
      link.download = filename;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
    } catch (err) {
      if (err instanceof ApiRequestError) {
        setError({ message: err.message, details: err.details });
      } else {
        setError({
          message: err instanceof Error ? err.message : 'Failed to download Excel report.',
        });
      }
    } finally {
      setIsExporting(false);
    }
  };

  return (
    <div className="app-shell">
      <header className="app-header">
        <div className="container app-header-inner">
          <div className="brand-block">
            <div className="brand-mark" aria-hidden="true">
              <svg viewBox="0 0 32 32" width="32" height="32">
                <rect width="32" height="32" rx="8" fill="#0f172a" />
                <path
                  d="M9 11h14M9 16h10M9 21h7"
                  stroke="#38bdf8"
                  strokeWidth="2.5"
                  strokeLinecap="round"
                />
                <circle cx="23" cy="21" r="3" fill="#f59e0b" />
              </svg>
            </div>
            <div>
              <h1 className="app-title">Stuck Candidates Reporter</h1>
              <p className="app-subtitle">
                Upload a candidate export to find overdue applicants, spot data issues, and send
                ready-made follow-ups to hiring managers.
              </p>
            </div>
          </div>
        </div>
      </header>

      <main className="container app-main">
        <UploadPanel
          selectedFile={selectedFile}
          reportDate={reportDate}
          isGenerating={isGenerating}
          isExporting={isExporting}
          error={error}
          onFileSelect={handleFileSelect}
          onReportDateChange={setReportDate}
          onGenerate={handleGenerate}
          onExport={handleExport}
          onValidationError={(message) => setError({ message })}
        />

        {report && (
          <>
            <SummaryBar
              summary={report.summary}
              reportDate={report.reportDate}
              fileName={report.fileName}
            />

            <section className="report-workspace" aria-label="Detailed report">
              <div className="tabs-bar" role="tablist" aria-label="Report sections">
                <button
                  id="tab-stuck"
                  type="button"
                  role="tab"
                  aria-selected={activeTab === 'stuck'}
                  aria-controls="panel-stuck"
                  className={`tab-btn${activeTab === 'stuck' ? ' tab-btn--active' : ''}`}
                  onClick={() => setActiveTab('stuck')}
                >
                  Stuck Candidates (by Hiring Manager)
                  <span
                    className={`tab-badge${report.summary.stuckCandidates > 0 ? ' tab-badge--red' : ''}`}
                  >
                    {formatNumber(report.summary.stuckCandidates)}
                  </span>
                </button>

                <button
                  id="tab-issues"
                  type="button"
                  role="tab"
                  aria-selected={activeTab === 'issues'}
                  aria-controls="panel-issues"
                  className={`tab-btn${activeTab === 'issues' ? ' tab-btn--active' : ''}`}
                  onClick={() => setActiveTab('issues')}
                >
                  Data Issues
                  <span
                    className={`tab-badge${report.summary.totalDataIssues > 0 ? ' tab-badge--amber' : ''}`}
                  >
                    {formatNumber(report.summary.totalDataIssues)}
                  </span>
                </button>
              </div>

              {activeTab === 'stuck' ? (
                <div id="panel-stuck" role="tabpanel" aria-labelledby="tab-stuck">
                  <StuckCandidatesTab
                    groups={report.stuck}
                    onPreviewEmail={(group) => setPreviewGroup(group)}
                  />
                </div>
              ) : (
                <div id="panel-issues" role="tabpanel" aria-labelledby="tab-issues">
                  <DataIssuesTab
                    issues={report.issues}
                    issueCountsByType={report.summary.issueCountsByType}
                  />
                </div>
              )}
            </section>
          </>
        )}
      </main>

      <EmailPreviewDialog group={previewGroup} onClose={() => setPreviewGroup(null)} />
    </div>
  );
}

export default App;
