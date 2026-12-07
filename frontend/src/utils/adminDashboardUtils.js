import {
  extractSectionError,
  formatDisplayDate,
  formatSalaryRange,
  formatShortDate,
  getGreetingByHour,
} from './studentDashboardUtils';
import { getApplicationStatusMeta, getJobStatusMeta } from './recruiterDashboardUtils';

export {
  extractSectionError,
  formatDisplayDate,
  formatSalaryRange,
  formatShortDate,
  getApplicationStatusMeta,
  getGreetingByHour,
  getJobStatusMeta,
};

export const triggerBlobDownload = (blobData, filename) => {
  const blob =
    blobData instanceof Blob
      ? blobData
      : new Blob([blobData], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
};

export const formatDateTime = (value) => {
  if (!value) return '—';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return '—';
  return d.toLocaleString('en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
};

export const getSafeExternalUrl = (value) => {
  if (!value) return null;
  const trimmed = String(value).trim();
  if (!trimmed || /[\u0000-\u001f\u007f\s]/.test(trimmed)) return null;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol === 'http:' || parsed.protocol === 'https:') {
      return parsed.href;
    }
    return null;
  } catch {
    return null;
  }
};

export const getRoleBadgeVariant = (role) => {
  const key = String(role ?? '').trim().toUpperCase();
  if (key === 'STUDENT') return 'information';
  if (key === 'RECRUITER') return 'success';
  if (key === 'ADMIN') return 'violet';
  return 'neutral';
};

export const getAuditActionVariant = (action) => {
  const a = String(action ?? '').trim().toUpperCase();
  if (a.includes('DELETE') || a.includes('DISABLE') || a.includes('FAIL')) return 'danger';
  if (a.includes('CREATE') || a.includes('ENABLE') || a.includes('REGISTER')) return 'success';
  if (a.includes('UPDATE') || a.includes('STATUS')) return 'information';
  if (a.includes('LOGIN') || a.includes('AUTH')) return 'violet';
  return 'neutral';
};
