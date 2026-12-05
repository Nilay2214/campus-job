import {
  extractSectionError,
  formatDisplayDate,
  formatSalaryRange,
  formatShortDate,
  getApplicationStatusMeta,
  getGreetingByHour,
} from './studentDashboardUtils';

export {
  extractSectionError,
  formatDisplayDate,
  formatSalaryRange,
  formatShortDate,
  getApplicationStatusMeta,
  getGreetingByHour,
};

export const JOB_STATUS_META = {
  ACTIVE: { label: 'Active', variant: 'success' },
  CLOSED: { label: 'Closed', variant: 'neutral' },
  DRAFT: { label: 'Draft', variant: 'warning' },
};

export const getJobStatusMeta = (status) => {
  const key = String(status ?? 'ACTIVE').trim().toUpperCase();
  return JOB_STATUS_META[key] || { label: key || 'Unknown', variant: 'neutral' };
};

export const COMPANY_PROFILE_FIELDS = [
  { key: 'name', label: 'Company Name' },
  { key: 'industry', label: 'Industry' },
  { key: 'location', label: 'Location' },
  { key: 'website', label: 'Website' },
  { key: 'description', label: 'Description' },
];

export const computeCompanyOverview = (company) => {
  if (!company) {
    return {
      exists: false,
      completedCount: 0,
      totalCount: COMPANY_PROFILE_FIELDS.length,
      percentage: 0,
      items: COMPANY_PROFILE_FIELDS.map((f) => ({ ...f, ok: false })),
    };
  }

  let completedCount = 0;
  const items = COMPANY_PROFILE_FIELDS.map((field) => {
    const ok = Boolean(String(company?.[field.key] ?? '').trim());
    if (ok) completedCount += 1;
    return { ...field, ok };
  });

  const totalCount = COMPANY_PROFILE_FIELDS.length;
  const percentage = Math.round((completedCount / totalCount) * 100);

  return {
    exists: true,
    completedCount,
    totalCount,
    percentage,
    items,
  };
};
