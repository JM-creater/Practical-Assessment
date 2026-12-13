import type { ApiErrorResponse, StuckReportResponse } from '../types/report';
import { parseContentDispositionFilename } from '../utils/formatters';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '');

export class ApiRequestError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: string[];

  constructor(message: string, status: number, code = 'REQUEST_FAILED', details: string[] = []) {
    super(message);
    this.name = 'ApiRequestError';
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

function buildReportFormData(file: File, reportDate?: string): FormData {
  const formData = new FormData();
  formData.append('file', file);
  if (reportDate && reportDate.trim().length > 0) {
    formData.append('reportDate', reportDate.trim());
  }
  return formData;
}

async function parseErrorResponse(response: Response): Promise<ApiRequestError> {
  const contentType = response.headers.get('content-type') ?? '';
  if (contentType.includes('application/json')) {
    try {
      const payload = (await response.json()) as Partial<ApiErrorResponse>;
      const message =
        payload.message && payload.message.trim().length > 0
          ? payload.message
          : `Request failed with status ${response.status}.`;
      const code = payload.error ?? `HTTP_${response.status}`;
      const details = Array.isArray(payload.details)
        ? payload.details.filter((item): item is string => typeof item === 'string' && item.trim().length > 0)
        : [];
      return new ApiRequestError(message, response.status, code, details);
    } catch {
      // Fall through to generic message
    }
  }

  try {
    const text = await response.text();
    if (text.trim().length > 0 && text.trim().length < 400) {
      return new ApiRequestError(text.trim(), response.status, `HTTP_${response.status}`);
    }
  } catch {
    // Ignore body read failures
  }

  return new ApiRequestError(
    `Server returned an unexpected error (HTTP ${response.status}).`,
    response.status,
    `HTTP_${response.status}`,
  );
}

function wrapNetworkError(error: unknown): ApiRequestError {
  if (error instanceof ApiRequestError) {
    return error;
  }
  return new ApiRequestError(
    'Unable to reach the reporting service. Confirm the backend is running on http://localhost:8080 and try again.',
    0,
    'NETWORK_ERROR',
  );
}

export async function generateStuckReport(
  file: File,
  reportDate?: string,
): Promise<StuckReportResponse> {
  const url = `${API_BASE_URL}/api/reports/stuck`;
  let response: Response;
  try {
    response = await fetch(url, {
      method: 'POST',
      body: buildReportFormData(file, reportDate),
    });
  } catch (error) {
    throw wrapNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  return (await response.json()) as StuckReportResponse;
}

export async function exportStuckReport(
  file: File,
  reportDate?: string,
): Promise<{ blob: Blob; filename: string }> {
  const url = `${API_BASE_URL}/api/reports/stuck/export`;
  let response: Response;
  try {
    response = await fetch(url, {
      method: 'POST',
      body: buildReportFormData(file, reportDate),
    });
  } catch (error) {
    throw wrapNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const blob = await response.blob();
  const fallbackDate = reportDate && reportDate.trim().length > 0 ? reportDate.trim() : 'latest';
  const filename = parseContentDispositionFilename(
    response.headers.get('content-disposition'),
    fallbackDate,
  );
  return { blob, filename };
}
