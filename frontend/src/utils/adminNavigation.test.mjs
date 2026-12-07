import test from 'node:test';
import assert from 'node:assert/strict';
import {
  ADMIN_DASHBOARD_KPI_DESTINATIONS,
  getApplicationsListRoute,
  getApplicationDetailRoute,
  getCompanyDetailRoute,
  getJobDetailRoute,
  getJobsListRoute,
  getUserDetailRoute,
} from './adminNavigation.js';

test('all 12 Admin dashboard KPI destinations point to unified filtered routes', () => {
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.totalStudents, '/admin/users?role=STUDENT');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.totalRecruiters, '/admin/users?role=RECRUITER');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.totalCompanies, '/admin/companies');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.totalJobs, '/admin/jobs');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.activeJobs, '/admin/jobs?status=ACTIVE');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.closedJobs, '/admin/jobs?status=CLOSED');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.draftJobs, '/admin/jobs?status=DRAFT');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.totalApplications, '/admin/applications');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.pendingApplications, '/admin/applications?status=PENDING');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.shortlistedApplications, '/admin/applications?status=SHORTLISTED');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.rejectedApplications, '/admin/applications?status=REJECTED');
  assert.equal(ADMIN_DASHBOARD_KPI_DESTINATIONS.selectedPlacements, '/admin/applications?status=SELECTED');
});

test('interactive chart filters build stage, month, and employmentType query routes', () => {
  assert.equal(getApplicationsListRoute({ status: 'pending' }), '/admin/applications?status=PENDING');
  assert.equal(getApplicationsListRoute({ status: 'SELECTED', month: '2026-12' }), '/admin/applications?status=SELECTED&month=2026-12');
  assert.equal(getJobsListRoute({ employmentType: 'full_time' }), '/admin/jobs?employmentType=FULL_TIME');
});

test('table row helpers route to existing user, company, job, and application detail pages', () => {
  assert.equal(getUserDetailRoute(42), '/admin/users/42');
  assert.equal(getCompanyDetailRoute(15, 'Sahyadri Labs'), '/admin/companies/15');
  assert.equal(getCompanyDetailRoute(null, 'Sahyadri Labs'), '/admin/companies?search=Sahyadri+Labs');
  assert.equal(getJobDetailRoute(60105), '/admin/jobs/60105');
  assert.equal(getApplicationDetailRoute(7009), '/admin/applications/7009');
});
