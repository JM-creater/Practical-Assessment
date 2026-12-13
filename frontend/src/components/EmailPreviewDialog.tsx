import { useEffect, useRef, useState } from 'react';
import type { HiringManagerGroup } from '../types/report';
import { copyTextToClipboard } from '../utils/formatters';

interface EmailPreviewDialogProps {
  group: HiringManagerGroup | null;
  onClose: () => void;
}

export function EmailPreviewDialog({ group, onClose }: EmailPreviewDialogProps) {
  const dialogRef = useRef<HTMLDialogElement | null>(null);
  const [copiedField, setCopiedField] = useState<'subject' | 'draft' | null>(null);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (group) {
      setCopiedField(null);
      if (!dialog.open) {
        dialog.showModal();
      }
    } else if (dialog.open) {
      dialog.close();
    }
  }, [group]);

  const handleCopy = async (field: 'subject' | 'draft', text: string) => {
    const ok = await copyTextToClipboard(text);
    if (ok) {
      setCopiedField(field);
      window.setTimeout(() => {
        setCopiedField((current) => (current === field ? null : current));
      }, 2200);
    }
  };

  return (
    <dialog
      ref={dialogRef}
      className="email-dialog"
      aria-labelledby="email-dialog-title"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClick={(event) => {
        // Close when clicking the native backdrop outside the dialog surface
        if (event.target === dialogRef.current) {
          onClose();
        }
      }}
    >
      {group && (
        <div className="email-dialog-surface">
          <header className="email-dialog-header">
            <div>
              <div className="email-dialog-title-row">
                <h2 id="email-dialog-title" className="email-dialog-title">
                  Email Draft &mdash; {group.hiringManager}
                </h2>
                {group.unassigned && <span className="badge badge--amber">Unassigned</span>}
              </div>
              <p className="email-dialog-subtitle">
                Ready-to-send follow-up covering {group.stuckCount} stuck{' '}
                {group.stuckCount === 1 ? 'candidate' : 'candidates'}.
              </p>
            </div>
            <button
              type="button"
              className="icon-close-btn"
              onClick={onClose}
              aria-label="Close email preview"
            >
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2">
                <line x1="18" y1="6" x2="6" y2="18" />
                <line x1="6" y1="6" x2="18" y2="18" />
              </svg>
            </button>
          </header>

          <div className="email-dialog-body">
            <div className="email-field">
              <div className="email-field-header">
                <span className="email-field-label">Subject</span>
                <button
                  type="button"
                  className={`btn-ghost btn-xs${copiedField === 'subject' ? ' btn-copied' : ''}`}
                  onClick={() => handleCopy('subject', group.emailSubject)}
                >
                  {copiedField === 'subject' ? 'Copied!' : 'Copy Subject'}
                </button>
              </div>
              <div className="email-subject-box">{group.emailSubject}</div>
            </div>

            <div className="email-field">
              <div className="email-field-header">
                <span className="email-field-label">Message Body</span>
              </div>
              <pre className="email-draft-box">{group.emailDraft}</pre>
            </div>
          </div>

          <footer className="email-dialog-footer">
            <button type="button" className="btn-secondary" onClick={onClose}>
              Close
            </button>
            <button
              type="button"
              className={`btn-primary${copiedField === 'draft' ? ' btn-primary--copied' : ''}`}
              onClick={() => handleCopy('draft', group.emailDraft)}
            >
              {copiedField === 'draft' ? 'Copied to Clipboard!' : 'Copy Email Draft'}
            </button>
          </footer>
        </div>
      )}
    </dialog>
  );
}
