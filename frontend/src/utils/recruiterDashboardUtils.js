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

export const MIN_JOB_TITLE_LENGTH = 3;

export const parseLocalDateOnly = (value) => {
  if (!value) return null;
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(value).trim());
  if (match) {
    const [, y, m, d] = match;
    const date = new Date(Number(y), Number(m) - 1, Number(d));
    if (
      date.getFullYear() === Number(y) &&
      date.getMonth() === Number(m) - 1 &&
      date.getDate() === Number(d)
    ) {
      date.setHours(0, 0, 0, 0);
      return date;
    }
    return null;
  }
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return null;
  parsed.setHours(0, 0, 0, 0);
  return parsed;
};

export const isValidFutureOrToday = (value) => {
  const target = parseLocalDateOnly(value);
  if (!target) return false;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return target.getTime() >= today.getTime();
};

export const toDateOnly = (value) => {
  if (!value) return '';
  const match = /^(\d{4}-\d{2}-\d{2})/.exec(String(value).trim());
  if (match) return match[1];
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return '';
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
};

export const toLocalDateTime = (dateOnly) => {
  if (!dateOnly) return null;
  return `${dateOnly}T23:59:59`;
};

export const normalizeSkillsInput = (value) => {
  if (value == null) return '';
  const raw = Array.isArray(value) ? value.join(', ') : String(value);
  return raw
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
    .join(', ');
};

export const validateRecruiterJobForm = (form, { requireCompanyId = true } = {}) => {
  const title = String(form?.title ?? '').trim();
  if (!title) return 'Job Title is required.';
  if (title.length < MIN_JOB_TITLE_LENGTH) {
    return `Job Title must be at least ${MIN_JOB_TITLE_LENGTH} characters.`;
  }

  if (requireCompanyId) {
    const companyId = String(form?.companyId ?? '').trim();
    if (!companyId) return 'Company is required.';
  }

  const location = String(form?.location ?? '').trim();
  if (!location) return 'Location is required.';

  const exp = String(form?.experience ?? '').trim();
  if (!exp) return 'Experience is required.';

  const salaryMin = Number(form?.salaryMin);
  if (form?.salaryMin === '' || !Number.isFinite(salaryMin) || salaryMin <= 0) {
    return 'Minimum salary must be greater than 0.';
  }

  const salaryMax = Number(form?.salaryMax);
  if (form?.salaryMax === '' || !Number.isFinite(salaryMax) || salaryMax <= 0) {
    return 'Maximum salary is required and must be greater than 0.';
  }
  if (salaryMax < salaryMin) return 'Salary Max must be >= Salary Min.';

  const skills = normalizeSkillsInput(form?.requiredSkills);
  if (!skills) return 'Required Skills is required.';

  const description = String(form?.description ?? '').trim();
  if (!description) return 'Job Description is required.';

  if (!isValidFutureOrToday(form?.deadline)) {
    return 'Application Deadline must be today or in the future.';
  }

  return '';
};
