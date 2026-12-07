/**
 * Shared route builders for unified Admin KPIs, interactive charts, and clickable table rows.
 */

export const getUsersListRoute = ({ role, status } = {}) => {
  const params = new URLSearchParams();
  if (role) params.set('role', String(role).trim().toUpperCase());
  if (status) params.set('status', String(status).trim().toUpperCase());
  const qs = params.toString();
  return qs ? `/admin/users?${qs}` : '/admin/users';
};

export const getCompaniesListRoute = ({ search } = {}) => {
  const params = new URLSearchParams();
  if (search) params.set('search', String(search).trim());
  const qs = params.toString();
  return qs ? `/admin/companies?${qs}` : '/admin/companies';
};

export const getJobsListRoute = ({ status, employmentType, companyId } = {}) => {
  const params = new URLSearchParams();
  if (status) params.set('status', String(status).trim().toUpperCase());
  if (employmentType) params.set('employmentType', String(employmentType).trim().toUpperCase());
  if (companyId) params.set('companyId', String(companyId));
  const qs = params.toString();
  return qs ? `/admin/jobs?${qs}` : '/admin/jobs';
};

export const getApplicationsListRoute = ({ status, month, jobId, companyId } = {}) => {
  const params = new URLSearchParams();
  if (status) params.set('status', String(status).trim().toUpperCase());
  if (month) params.set('month', String(month).trim());
  if (jobId) params.set('jobId', String(jobId));
  if (companyId) params.set('companyId', String(companyId));
  const qs = params.toString();
  return qs ? `/admin/applications?${qs}` : '/admin/applications';
};

export const getUserDetailRoute = (userId) => (userId ? `/admin/users/${userId}` : '/admin/users');

export const getCompanyDetailRoute = (companyId, fallbackName) =>
  companyId
    ? `/admin/companies/${companyId}`
    : fallbackName
    ? getCompaniesListRoute({ search: fallbackName })
    : '/admin/companies';

export const getJobDetailRoute = (jobId) => (jobId ? `/admin/jobs/${jobId}` : '/admin/jobs');

export const getApplicationDetailRoute = (applicationId) =>
  applicationId ? `/admin/applications/${applicationId}` : '/admin/applications';

export const ADMIN_DASHBOARD_KPI_DESTINATIONS = {
  totalStudents: getUsersListRoute({ role: 'STUDENT' }),
  totalRecruiters: getUsersListRoute({ role: 'RECRUITER' }),
  totalCompanies: getCompaniesListRoute(),
  totalJobs: getJobsListRoute(),
  activeJobs: getJobsListRoute({ status: 'ACTIVE' }),
  closedJobs: getJobsListRoute({ status: 'CLOSED' }),
  draftJobs: getJobsListRoute({ status: 'DRAFT' }),
  totalApplications: getApplicationsListRoute(),
  pendingApplications: getApplicationsListRoute({ status: 'PENDING' }),
  shortlistedApplications: getApplicationsListRoute({ status: 'SHORTLISTED' }),
  rejectedApplications: getApplicationsListRoute({ status: 'REJECTED' }),
  selectedPlacements: getApplicationsListRoute({ status: 'SELECTED' }),
};
