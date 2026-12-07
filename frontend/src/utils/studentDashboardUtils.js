export const getGreetingByHour = (date = new Date()) => {
  const hour = date.getHours();
  if (hour < 12) return 'Good morning';
  if (hour < 17) return 'Good afternoon';
  return 'Good evening';
};

export const formatDisplayDate = (date = new Date()) =>
  date.toLocaleDateString('en-US', {
    weekday: 'long',
    month: 'long',
    day: 'numeric',
    year: 'numeric',
  });

export const formatShortDate = (value) => {
  if (!value) return '—';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return '—';
  return parsed.toLocaleDateString('en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  });
};

const formatLpaValue = (amount) => {
  const num = Number(amount);
  if (!Number.isFinite(num) || num <= 0) return null;
  const lpa = Math.round((num / 100000) * 10) / 10;
  return Number.isInteger(lpa) ? String(lpa) : lpa.toFixed(1);
};

export const formatSalaryRange = (salaryMin, salaryMax) => {
  const minText = formatLpaValue(salaryMin);
  const maxText = formatLpaValue(salaryMax);
  if (!minText && !maxText) return null;
  if (minText && maxText) {
    return minText === maxText ? `₹${minText} LPA` : `₹${minText} – ₹${maxText} LPA`;
  }
  if (minText) return `From ₹${minText} LPA`;
  return `Up to ₹${maxText} LPA`;
};

export const parseSkillsList = (skills) => {
  if (!skills) return [];
  if (Array.isArray(skills)) {
    return skills.map((s) => String(s ?? '').trim()).filter(Boolean);
  }
  return String(skills)
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
};

export const normalizeApplicationRecord = (app) => {
  if (!app) return null;

  const job =
    app?.job ??
    app?.jobDetail ??
    app?.jobDTO ??
    app?.applicationJob ??
    app?.jobResponse ??
    {};
  const company = job?.company ?? app?.company ?? {};
  const rawStatus = app?.status ?? app?.applicationStatus ?? app?.state;
  const status = String(rawStatus ?? '').trim().toUpperCase();

  return {
    id: app?.id ?? null,
    jobId: app?.jobId ?? app?.job_id ?? job?.id ?? null,
    status,
    title: app?.jobTitle ?? job?.title ?? app?.title ?? 'Untitled Position',
    companyName: app?.companyName ?? company?.name ?? job?.companyName ?? 'Company',
    location: app?.jobLocation ?? job?.location ?? app?.location ?? null,
    employmentType: app?.jobEmploymentType ?? job?.employmentType ?? null,
    workMode: app?.jobWorkMode ?? job?.workMode ?? null,
    experience: app?.jobExperience ?? job?.experience ?? app?.experience ?? null,
    salaryMin: app?.jobSalaryMin ?? job?.salaryMin ?? app?.salaryMin ?? null,
    salaryMax: app?.jobSalaryMax ?? job?.salaryMax ?? app?.salaryMax ?? null,
    appliedAt: app?.appliedAt ?? app?.appliedDate ?? app?.createdAt ?? app?.applied_on ?? null,
    isPractice: Boolean(app?.practiceApplication || app?.demoData || job?.demoData || company?.demoData),
  };
};

export const computeApplicationMetrics = (applications) => {
  const list = Array.isArray(applications) ? applications : [];
  let pending = 0;
  let shortlisted = 0;
  let selected = 0;
  let rejected = 0;
  const appliedJobIds = new Set();
  let total = 0;

  for (const raw of list) {
    const app = normalizeApplicationRecord(raw);
    if (!app) continue;
    total += 1;
    if (app.jobId != null) {
      appliedJobIds.add(String(app.jobId));
    }
    if (app.status === 'PENDING') pending += 1;
    else if (app.status === 'SHORTLISTED') shortlisted += 1;
    else if (app.status === 'SELECTED') selected += 1;
    else if (app.status === 'REJECTED') rejected += 1;
  }

  return {
    total,
    pending,
    shortlisted,
    selected,
    rejected,
    appliedJobIds,
  };
};

export const PROFILE_COMPLETION_FIELDS = [
  {
    key: 'fullName',
    label: 'Full Name',
    check: (p) => Boolean(String(p?.fullName ?? '').trim()),
  },
  {
    key: 'email',
    label: 'Email',
    check: (p) => Boolean(String(p?.email ?? '').trim()),
  },
  {
    key: 'phone',
    label: 'Phone',
    check: (p) => Boolean(String(p?.phone ?? '').trim()),
  },
  {
    key: 'department',
    label: 'Department / Branch',
    check: (p) => Boolean(String(p?.department ?? p?.branch ?? '').trim()),
  },
  {
    key: 'cgpa',
    label: 'CGPA',
    check: (p) => String(p?.cgpa ?? '').trim() !== '',
  },
  {
    key: 'graduationYear',
    label: 'Graduation Year',
    check: (p) => Boolean(String(p?.graduationYear ?? '').trim()),
  },
  {
    key: 'skills',
    label: 'Skills',
    check: (p) => Boolean(String(p?.skills ?? '').trim()),
  },
  {
    key: 'resumeUrl',
    label: 'Resume Uploaded',
    check: (p) => Boolean(String(p?.resumeUrl ?? '').trim()),
  },
];

export const computeProfileCompletion = (profile) => {
  const safeProfile = profile ?? {};
  let completedCount = 0;

  const items = PROFILE_COMPLETION_FIELDS.map((field) => {
    const ok = field.check(safeProfile);
    if (ok) completedCount += 1;
    return {
      key: field.key,
      label: field.label,
      ok,
    };
  });

  const totalCount = PROFILE_COMPLETION_FIELDS.length;
  const percentage = totalCount > 0 ? Math.round((completedCount / totalCount) * 100) : 0;
  const hasResume = Boolean(String(safeProfile?.resumeUrl ?? '').trim());

  let summaryText = 'Complete your profile and upload a resume to get ready for campus drives.';
  if (percentage >= 100) {
    summaryText = 'Your student profile and resume are complete.';
  } else if (percentage >= 75) {
    summaryText = 'Almost complete — finish the remaining details below.';
  }

  return {
    completedCount,
    totalCount,
    percentage,
    hasResume,
    items,
    summaryText,
  };
};

export const APPLICATION_STATUS_META = {
  PENDING: { label: 'Pending', variant: 'warning' },
  SHORTLISTED: { label: 'Shortlisted', variant: 'information' },
  SELECTED: { label: 'Selected', variant: 'success' },
  REJECTED: { label: 'Rejected', variant: 'danger' },
};

export const getApplicationStatusMeta = (status) => {
  const key = String(status ?? '').trim().toUpperCase();
  return (
    APPLICATION_STATUS_META[key] || {
      label: key || 'Unknown',
      variant: 'neutral',
    }
  );
};

export const extractSectionError = (err, fallback = 'Unable to load this section right now.') => {
  const status = err?.status ?? err?.response?.status;
  if (status === 403) {
    return 'You do not have permission to view this information.';
  }
  return (
    err?.message ||
    err?.details?.message ||
    err?.details?.error ||
    err?.response?.data?.message ||
    err?.response?.data?.error ||
    fallback
  );
};
