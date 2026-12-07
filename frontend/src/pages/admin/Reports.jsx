import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Award,
  Briefcase,
  Building2,
  CheckCircle2,
  Clock,
  Download,
  FileText,
  GraduationCap,
  RefreshCw,
  UserCheck,
  XCircle,
} from 'lucide-react';
import adminService from '../../services/adminService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Skeleton from '../../components/ui/Skeleton';
import StatCard from '../../components/ui/StatCard';
import { extractSectionError, getJobStatusMeta } from '../../utils/adminDashboardUtils';

const escapeCsvCell = (value) => {
  const str = String(value ?? '');
  const safe = /^[=+\-@\t\r]/.test(str) ? `'${str}` : str;
  return `"${safe.replace(/"/g, '""')}"`;
};

const Reports = () => {
  const navigate = useNavigate();
  const [report, setReport] = useState(null);
  const [includeDemo, setIncludeDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadReports = useCallback(async ({ isRefresh = false, showDemo = includeDemo } = {}) => {
    const seq = ++seqRef.current;
    if (isRefresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }
    setError('');
    try {
      const data = await adminService.getAdminReports({ includeDemo: showDemo });
      if (!mountedRef.current || seqRef.current !== seq) return;
      setReport(data || {});
    } catch (err) {
      if (!mountedRef.current || seqRef.current !== seq) return;
      if (err?.status === 401) return;
      setError(extractSectionError(err, 'Failed to load platform reports'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  }, [includeDemo]);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  const funnelStages = useMemo(() => {
    const total = Number(report?.totalApplications) || 0;
    const stages = [
      {
        label: 'Pending Review',
        count: Number(report?.pendingApplications) || 0,
        barClass: 'bg-[#D97706]',
        badgeVariant: 'warning',
        icon: Clock,
      },
      {
        label: 'Shortlisted',
        count: Number(report?.shortlistedApplications) || 0,
        barClass: 'bg-[#2563EB]',
        badgeVariant: 'information',
        icon: FileText,
      },
      {
        label: 'Selected Placements',
        count: Number(report?.selectedPlacements) || 0,
        barClass: 'bg-[#16A34A]',
        badgeVariant: 'success',
        icon: CheckCircle2,
      },
      {
        label: 'Rejected',
        count: Number(report?.rejectedApplications) || 0,
        barClass: 'bg-[#DC2626]',
        badgeVariant: 'danger',
        icon: XCircle,
      },
    ];
    return stages.map((stage) => ({
      ...stage,
      pct: total > 0 ? Math.round((stage.count / total) * 100) : 0,
    }));
  }, [report]);

  const topJobs = useMemo(
    () => (Array.isArray(report?.topJobsByApplications) ? report.topJobsByApplications : []),
    [report]
  );

  const companiesByJobs = useMemo(
    () => (Array.isArray(report?.companiesByJobs) ? report.companiesByJobs : []),
    [report]
  );

  const maxJobsPerCompany = useMemo(
    () => companiesByJobs.reduce((max, c) => Math.max(max, Number(c?.jobCount) || 0), 1),
    [companiesByJobs]
  );

  const handleExportCsv = () => {
    if (!report) return;
    const rows = [
      ['Section', 'Metric / Name', 'Secondary Info', 'Value'],
      ['Summary', 'Total Students', '', report.totalStudents ?? 0],
      ['Summary', 'Total Recruiters', '', report.totalRecruiters ?? 0],
      ['Summary', 'Total Companies', '', report.totalCompanies ?? 0],
      ['Summary', 'Total Jobs', '', report.totalJobs ?? 0],
      ['Summary', 'Active Jobs', '', report.activeJobs ?? 0],
      ['Summary', 'Total Applications', '', report.totalApplications ?? 0],
      ['Summary', 'Pending Applications', '', report.pendingApplications ?? 0],
      ['Summary', 'Shortlisted Applications', '', report.shortlistedApplications ?? 0],
      ['Summary', 'Selected Placements', '', report.selectedPlacements ?? 0],
      ['Summary', 'Rejected Applications', '', report.rejectedApplications ?? 0],
      ...topJobs.map((job) => [
        'Top Job',
        job.title || '',
        `${job.companyName || ''} (${job.status || ''})`,
        job.applicationCount ?? 0,
      ]),
      ...companiesByJobs.map((company) => [
        'Company Jobs',
        company.companyName || '',
        '',
        company.jobCount ?? 0,
      ]),
    ];

    const csv = rows.map((row) => row.map(escapeCsvCell).join(',')).join('\r\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `campusjobs-admin-report-${new Date().toISOString().slice(0, 10)}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
  };

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading admin reports">
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-28 rounded-[12px]" />
          ))}
        </div>
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <Skeleton className="h-72 rounded-[12px] lg:col-span-7" />
          <Skeleton className="h-72 rounded-[12px] lg:col-span-5" />
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:flex-row sm:items-center sm:justify-between sm:p-6">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-xs font-medium text-[#2563EB]">
            <FileText className="h-4 w-4" aria-hidden="true" />
            <span>Platform Summary</span>
          </div>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-[#0F172A]">
            Placement &amp; Activity Reports
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Platform-wide enrollment, hiring funnel conversion, and top performing jobs and employers.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="button"
            aria-pressed={includeDemo}
            onClick={() => {
              const next = !includeDemo;
              setIncludeDemo(next);
              loadReports({ isRefresh: true, showDemo: next });
            }}
            className={`inline-flex min-h-[36px] items-center gap-1.5 rounded-[10px] border px-3 py-1.5 text-xs font-semibold transition-colors ${
              includeDemo
                ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                : 'border-[#E2E8F0] bg-white text-[#64748B] hover:bg-[#F8FAFC]'
            }`}
          >
            <span>{includeDemo ? 'Showing Genuine + Demo' : 'Genuine Data Only'}</span>
          </button>

          <Button
            variant="outline"
            size="sm"
            loading={refreshing}
            onClick={() => loadReports({ isRefresh: true })}
          >
            <RefreshCw className="h-4 w-4" aria-hidden="true" />
            <span>Refresh</span>
          </Button>
          <Button
            variant="primary"
            size="sm"
            disabled={!report}
            onClick={handleExportCsv}
          >
            <Download className="h-4 w-4" aria-hidden="true" />
            <span>Export CSV</span>
          </Button>
        </div>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Unable to load platform reports"
          action={
            <Button variant="outline" size="sm" onClick={() => loadReports()}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      ) : null}

      {/* Platform totals */}
      <section aria-label="Platform report metrics" className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          title="Total Students"
          value={report?.totalStudents ?? 0}
          hint="Registered candidates"
          icon={<GraduationCap className="h-5 w-5" aria-hidden="true" />}
          iconClass="border-blue-100 bg-[#EFF6FF] text-[#2563EB]"
          to="/admin/users?role=STUDENT"
        />
        <StatCard
          title="Total Recruiters"
          value={report?.totalRecruiters ?? 0}
          hint={`${report?.totalCompanies ?? 0} companies registered`}
          icon={<UserCheck className="h-5 w-5" aria-hidden="true" />}
          iconClass="border-green-200 bg-green-50 text-[#16A34A]"
          to="/admin/users?role=RECRUITER"
        />
        <StatCard
          title="Jobs & Active Roles"
          value={report?.totalJobs ?? 0}
          hint={`${report?.activeJobs ?? 0} currently active`}
          icon={<Briefcase className="h-5 w-5" aria-hidden="true" />}
          iconClass="border-amber-200 bg-amber-50 text-[#D97706]"
          to="/admin/analytics"
        />
        <StatCard
          title="Selected Placements"
          value={report?.selectedPlacements ?? 0}
          hint={`Out of ${report?.totalApplications ?? 0} total applications`}
          icon={<Award className="h-5 w-5" aria-hidden="true" />}
          iconClass="border-slate-200 bg-slate-100 text-[#172554]"
          to="/admin/analytics"
        />
      </section>

      {/* Application Funnel */}
      <Card className="p-5 sm:p-6">
        <div className="mb-4 flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-base font-semibold text-[#0F172A]">Application Funnel Breakdown</h2>
            <p className="text-xs text-[#64748B]">
              Distribution of all {report?.totalApplications ?? 0} submitted applications across review stages
            </p>
          </div>
          <Badge variant="neutral">{report?.totalApplications ?? 0} total</Badge>
        </div>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {funnelStages.map((stage) => {
            const Icon = stage.icon;
            return (
              <button
                key={stage.label}
                type="button"
                onClick={() => navigate('/admin/analytics')}
                aria-label={`${stage.label}: ${stage.count} (${stage.pct}%). View placement analytics`}
                className="w-full cursor-pointer rounded-[12px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 text-left transition-all duration-150 hover:border-slate-300 hover:bg-white hover:shadow-xs focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1.5 text-xs font-medium text-[#64748B]">
                    <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>{stage.label}</span>
                  </span>
                  <Badge variant={stage.badgeVariant}>{stage.pct}%</Badge>
                </div>
                <p className="mt-2 text-2xl font-bold tabular-nums text-[#0F172A]">{stage.count}</p>
                <div className="mt-3 h-2 w-full overflow-hidden rounded-full bg-[#E2E8F0]">
                  <div
                    className={`h-full rounded-full ${stage.barClass}`}
                    style={{ width: `${stage.count === 0 ? 0 : Math.max(4, stage.pct)}%` }}
                  />
                </div>
              </button>
            );
          })}
        </div>
      </Card>

      {/* Top Jobs + Companies by Jobs */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <Card className="overflow-hidden lg:col-span-7">
          <div className="flex items-center justify-between gap-3 border-b border-[#E2E8F0] px-5 py-4 sm:px-6">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">Top Jobs by Applications</h2>
              <p className="text-xs text-[#64748B]">Most applied roles across CampusJobs</p>
            </div>
            <Badge variant="information">{topJobs.length}</Badge>
          </div>

          {topJobs.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Briefcase}
                title="No job application data yet"
                description="Top jobs will appear once recruiters post roles and students apply."
              />
            </div>
          ) : (
            <>
              <div className="hidden overflow-x-auto sm:block">
                <table className="w-full border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                      <th className="px-6 py-3">Role</th>
                      <th className="px-6 py-3">Company</th>
                      <th className="px-6 py-3">Status</th>
                      <th className="px-6 py-3 text-right">Applications</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[#E2E8F0] bg-white">
                    {topJobs.map((job, idx) => {
                      const statusMeta = getJobStatusMeta(job?.status);
                      const companyName = job?.companyName || '';
                      const targetUrl = companyName
                        ? `/admin/companies?search=${encodeURIComponent(companyName)}`
                        : '/admin/companies';
                      return (
                        <tr
                          key={job?.jobId ?? `${job?.title}-${idx}`}
                          onClick={() => navigate(targetUrl)}
                          className="cursor-pointer transition-colors hover:bg-[#F8FAFC]"
                        >
                          <td className="px-6 py-3.5 font-medium text-[#0F172A]">
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(targetUrl);
                              }}
                              aria-label={`View employer ${companyName || 'details'} for ${job?.title || 'job'}`}
                              className="rounded text-left hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                            >
                              {job?.title || 'Untitled job'}
                            </button>
                          </td>
                          <td className="px-6 py-3.5 text-[#64748B]">
                            {companyName || '—'}
                          </td>
                          <td className="px-6 py-3.5">
                            <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                          </td>
                          <td className="px-6 py-3.5 text-right font-semibold tabular-nums text-[#0F172A]">
                            {job?.applicationCount ?? 0}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              <div className="divide-y divide-[#E2E8F0] sm:hidden">
                {topJobs.map((job, idx) => {
                  const statusMeta = getJobStatusMeta(job?.status);
                  const companyName = job?.companyName || '';
                  const targetUrl = companyName
                    ? `/admin/companies?search=${encodeURIComponent(companyName)}`
                    : '/admin/companies';
                  return (
                    <button
                      key={job?.jobId ?? `${job?.title}-${idx}`}
                      type="button"
                      onClick={() => navigate(targetUrl)}
                      aria-label={`View employer ${companyName || 'details'} for ${job?.title || 'job'}`}
                      className="w-full cursor-pointer space-y-2 px-4 py-3.5 text-left transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <p className="truncate font-medium text-[#0F172A]">
                            {job?.title || 'Untitled job'}
                          </p>
                          <p className="truncate text-xs text-[#64748B]">{companyName || '—'}</p>
                        </div>
                        <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                      </div>
                      <p className="text-xs font-semibold text-[#0F172A]">
                        {job?.applicationCount ?? 0} application{Number(job?.applicationCount) === 1 ? '' : 's'}
                      </p>
                    </button>
                  );
                })}
              </div>
            </>
          )}
        </Card>

        <Card className="overflow-hidden lg:col-span-5">
          <div className="flex items-center justify-between gap-3 border-b border-[#E2E8F0] px-5 py-4 sm:px-6">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">Companies by Job Postings</h2>
              <p className="text-xs text-[#64748B]">Hiring activity by employer</p>
            </div>
            <Badge variant="neutral">{companiesByJobs.length}</Badge>
          </div>

          {companiesByJobs.length === 0 ? (
            <div className="p-6">
              <EmptyState
                icon={Building2}
                title="No company job counts"
                description="Employer job totals will appear once companies publish roles."
              />
            </div>
          ) : (
            <div className="divide-y divide-[#E2E8F0]">
              {companiesByJobs.map((company, idx) => {
                const count = Number(company?.jobCount) || 0;
                const pct = count === 0 ? 0 : Math.max(6, Math.round((count / maxJobsPerCompany) * 100));
                const companyName = company?.companyName || '';
                const targetUrl = companyName
                  ? `/admin/companies?search=${encodeURIComponent(companyName)}`
                  : '/admin/companies';
                return (
                  <button
                    key={`${companyName || 'company'}-${idx}`}
                    type="button"
                    onClick={() => navigate(targetUrl)}
                    className="w-full cursor-pointer px-5 py-3.5 text-left transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] sm:px-6"
                  >
                    <div className="flex items-center justify-between gap-3 text-sm">
                      <span className="truncate font-medium text-[#0F172A]">
                        {companyName || 'Unknown company'}
                      </span>
                      <span className="shrink-0 font-semibold tabular-nums text-[#0F172A]">
                        {count} job{count === 1 ? '' : 's'}
                      </span>
                    </div>
                    <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-[#E2E8F0]">
                      <div className="h-full rounded-full bg-[#172554]" style={{ width: `${pct}%` }} />
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </Card>
      </div>
    </div>
  );
};

export default Reports;
