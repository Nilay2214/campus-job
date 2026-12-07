import api from '../api/api';

/**
 * Admin Service
 * Central place for all unified admin dashboard, analytics, report, and entity API calls.
 */

export const getDashboardStats = async () => {
  const res = await api.get('/api/admin/dashboard');
  return res.data;
};

export const getAdminUsers = async (params = {}) => {
  const res = await api.get('/api/admin/users', { params });
  return res.data;
};

export const getAdminUsersPaged = async (params = {}) => {
  const res = await api.get('/api/admin/users/paged', { params });
  return res.data;
};

export const getAdminUserDetail = async (id) => {
  const res = await api.get(`/api/admin/users/${id}`);
  return res.data;
};

export const exportUsersCsv = async (params = {}) => {
  const res = await api.get('/api/admin/users/export', { params, responseType: 'blob' });
  return res.data;
};

export const updateUserStatus = async (id, enabled) => {
  const res = await api.patch(`/api/admin/users/${id}/status`, { enabled });
  return res.data;
};

export const getAdminCompanies = async (params = {}) => {
  const res = await api.get('/api/admin/companies', { params });
  return res.data;
};

export const getAdminCompaniesPaged = async (params = {}) => {
  const res = await api.get('/api/admin/companies/paged', { params });
  return res.data;
};

export const getAdminCompanyDetail = async (id) => {
  const res = await api.get(`/api/admin/companies/${id}`);
  return res.data;
};

export const exportCompaniesCsv = async (params = {}) => {
  const res = await api.get('/api/admin/companies/export', { params, responseType: 'blob' });
  return res.data;
};

export const getAdminJobs = async (params = {}) => {
  const res = await api.get('/api/admin/jobs', { params });
  return res.data;
};

export const getAdminJobDetail = async (id) => {
  const res = await api.get(`/api/admin/jobs/${id}`);
  return res.data;
};

export const exportJobsCsv = async (params = {}) => {
  const res = await api.get('/api/admin/jobs/export', { params, responseType: 'blob' });
  return res.data;
};

export const getAdminApplications = async (params = {}) => {
  const res = await api.get('/api/admin/applications', { params });
  return res.data;
};

export const getAdminApplicationDetail = async (id) => {
  const res = await api.get(`/api/admin/applications/${id}`);
  return res.data;
};

export const updatePracticeApplicationStatus = async (applicationId, status) => {
  const res = await api.patch(`/api/admin/practice-applications/${applicationId}/status`, { status });
  return res.data;
};

export const exportApplicationsCsv = async (params = {}) => {
  const res = await api.get('/api/admin/applications/export', { params, responseType: 'blob' });
  return res.data;
};

export const getAdminAnalytics = async () => {
  const res = await api.get('/api/admin/analytics');
  return res.data;
};

export const getAdminReports = async () => {
  const res = await api.get('/api/admin/reports');
  return res.data;
};

export const exportReportsCsv = async () => {
  const res = await api.get('/api/admin/reports/export', { responseType: 'blob' });
  return res.data;
};

export const getAdminAuditLogs = async () => {
  const res = await api.get('/api/admin/audit-logs');
  return res.data;
};

const adminService = {
  getDashboardStats,
  getAdminUsers,
  getAdminUsersPaged,
  getAdminUserDetail,
  exportUsersCsv,
  updateUserStatus,
  getAdminCompanies,
  getAdminCompaniesPaged,
  getAdminCompanyDetail,
  exportCompaniesCsv,
  getAdminJobs,
  getAdminJobDetail,
  exportJobsCsv,
  getAdminApplications,
  getAdminApplicationDetail,
  updatePracticeApplicationStatus,
  exportApplicationsCsv,
  getAdminAnalytics,
  getAdminReports,
  exportReportsCsv,
  getAdminAuditLogs,
};

export default adminService;
