import { useRef, useState } from 'react';
import type { ChangeEvent, DragEvent, FormEvent } from 'react';
import { formatFileSize, getTodayLocalDate } from '../utils/formatters';

export interface UploadErrorState {
  message: string;
  details?: string[];
}

interface UploadPanelProps {
  selectedFile: File | null;
  reportDate: string;
  isGenerating: boolean;
  isExporting: boolean;
  error: UploadErrorState | null;
  onFileSelect: (file: File | null) => void;
  onReportDateChange: (date: string) => void;
  onGenerate: () => void;
  onExport: () => void;
  onValidationError: (message: string) => void;
}

const ACCEPTED_EXTENSIONS = ['.xlsx', '.csv'];

function isAcceptedFile(file: File): boolean {
  const lower = file.name.toLowerCase();
  return ACCEPTED_EXTENSIONS.some((ext) => lower.endsWith(ext));
}

export function UploadPanel({
  selectedFile,
  reportDate,
  isGenerating,
  isExporting,
  error,
  onFileSelect,
  onReportDateChange,
  onGenerate,
  onExport,
  onValidationError,
}: UploadPanelProps) {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [isDragging, setIsDragging] = useState(false);

  const handleFilePicked = (file: File | undefined) => {
    if (!file) return;
    if (!isAcceptedFile(file)) {
      onValidationError(
        `Unsupported file "${file.name}". Please upload an Excel (.xlsx) or CSV (.csv) candidate export.`,
      );
      return;
    }
    onFileSelect(file);
  };

  const handleInputChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    handleFilePicked(file);
    // Reset value so picking the same file again triggers onChange
    event.target.value = '';
  };

  const handleDragOver = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    if (!isDragging) setIsDragging(true);
  };

  const handleDragLeave = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    if (event.currentTarget.contains(event.relatedTarget as Node | null)) return;
    setIsDragging(false);
  };

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    setIsDragging(false);
    const file = event.dataTransfer.files?.[0];
    handleFilePicked(file);
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!selectedFile) {
      onValidationError('Please select a candidate export (.xlsx or .csv) first.');
      return;
    }
    onGenerate();
  };

  const todayDate = getTodayLocalDate();
  const isBusy = isGenerating || isExporting;

  return (
    <section className="card upload-panel" aria-label="Upload candidate export">
      <form onSubmit={handleSubmit} className="upload-form">
        <div className="upload-grid">
          <div className="upload-dropzone-wrapper">
            <label htmlFor="candidate-file-input" className="field-label">
              Candidate Export File
            </label>
            <div
              className={`dropzone${isDragging ? ' dropzone--active' : ''}${selectedFile ? ' dropzone--has-file' : ''}`}
              role="button"
              tabIndex={0}
              aria-label="Upload .xlsx or .csv file by clicking or dragging and dropping"
              onClick={() => fileInputRef.current?.click()}
              onKeyDown={(event) => {
                if (event.key === 'Enter' || event.key === ' ') {
                  event.preventDefault();
                  fileInputRef.current?.click();
                }
              }}
              onDragOver={handleDragOver}
              onDragLeave={handleDragLeave}
              onDrop={handleDrop}
            >
              <input
                ref={fileInputRef}
                id="candidate-file-input"
                type="file"
                accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"
                className="sr-only"
                onChange={handleInputChange}
              />

              {selectedFile ? (
                <div className="dropzone-selected">
                  <div className="file-icon" aria-hidden="true">
                    <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="2">
                      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                      <polyline points="14 2 14 8 20 8" />
                      <path d="M9 15l2 2 4-4" />
                    </svg>
                  </div>
                  <div className="dropzone-file-meta">
                    <span className="dropzone-filename">{selectedFile.name}</span>
                    <span className="dropzone-filesize">
                      {formatFileSize(selectedFile.size)} &middot; Click or drop to replace
                    </span>
                  </div>
                  <button
                    type="button"
                    className="btn-ghost btn-sm"
                    onClick={(event) => {
                      event.stopPropagation();
                      onFileSelect(null);
                    }}
                    disabled={isBusy}
                  >
                    Remove
                  </button>
                </div>
              ) : (
                <div className="dropzone-empty">
                  <div className="upload-icon" aria-hidden="true">
                    <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="1.8">
                      <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                      <polyline points="17 8 12 3 7 8" />
                      <line x1="12" y1="3" x2="12" y2="15" />
                    </svg>
                  </div>
                  <div className="dropzone-copy">
                    <strong>Drop your .xlsx or .csv file here</strong>
                    <span>or click to browse from your computer</span>
                  </div>
                </div>
              )}
            </div>
          </div>

          <div className="upload-controls">
            <div className="date-field">
              <div className="date-label-row">
                <label htmlFor="report-date-input" className="field-label">
                  Report Date
                </label>
                {reportDate !== todayDate && (
                  <button
                    type="button"
                    className="link-button"
                    onClick={() => onReportDateChange(todayDate)}
                    disabled={isBusy}
                  >
                    Reset to today
                  </button>
                )}
              </div>
              <input
                id="report-date-input"
                type="date"
                className="text-input date-input"
                value={reportDate}
                onChange={(event) => onReportDateChange(event.target.value)}
                disabled={isBusy}
              />
              <p className="field-hint">
                Defaults to today. Override if analyzing a past export, e.g.,{' '}
                <code>2026-12-01</code> for the sample file.
              </p>
            </div>

            <div className="upload-actions">
              <button
                type="submit"
                className="btn-primary"
                disabled={!selectedFile || isGenerating}
              >
                {isGenerating ? (
                  <>
                    <span className="spinner" aria-hidden="true" />
                    Generating Report…
                  </>
                ) : (
                  'Generate Report'
                )}
              </button>

              <button
                type="button"
                className="btn-secondary"
                disabled={!selectedFile || isBusy}
                onClick={onExport}
                title="Download 3-sheet Excel workbook (Stuck, Data Issues, Summary)"
              >
                {isExporting ? (
                  <>
                    <span className="spinner spinner--dark" aria-hidden="true" />
                    Preparing .xlsx…
                  </>
                ) : (
                  <>
                    <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                      <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                      <polyline points="7 10 12 15 17 10" />
                      <line x1="12" y1="15" x2="12" y2="3" />
                    </svg>
                    Download .xlsx Report
                  </>
                )}
              </button>
            </div>
          </div>
        </div>

        {error && (
          <div className="alert alert--error" role="alert">
            <div className="alert-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2">
                <circle cx="12" cy="12" r="10" />
                <line x1="12" y1="8" x2="12" y2="12" />
                <line x1="12" y1="16" x2="12.01" y2="16" />
              </svg>
            </div>
            <div className="alert-body">
              <strong>Could not process report:</strong> {error.message}
              {error.details && error.details.length > 0 && (
                <ul className="alert-details">
                  {error.details.map((detail, idx) => (
                    <li key={`${idx}-${detail}`}>{detail}</li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        )}
      </form>
    </section>
  );
}
