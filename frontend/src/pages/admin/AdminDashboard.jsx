import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Award,
  BarChart3,
  Briefcase,
  Building2,
  Calendar,
  FileText,
  GraduationCap,
  ScrollText,
  Shield,
  UserCheck,
  Users,
} from 'lucide-react';
import adminService from '../../services/adminService';
import { useAuth } from '../../context/AuthContext';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Skeleton from '../../components/ui/Skeleton';
import StatCard from '../../components/ui/StatCard';
import {
  extractSectionError,
  formatDateTime,
  formatDisplayDate,
  getAuditActionVariant,
  getGreetingByHour,
} from '../../utils/adminDashboardUtils';

const QUICK_ACTIONS = [
  {
    to: '/admin/users',
    label: 'Manage Users',
    description: 'Search users and enable or disable accounts',
    icon: Users,
  },
  {
    to: '/admin/companies',
    label: 'Manage Companies',
    description: 'Inspect registered employers and job counts',
    icon: Building2,
  },
  {
    to: '/admin/analytics',
    label: 'Placement Analytics',
    description: 'Explore monthly trends and hiring breakdowns',
    icon: BarChart3,
  },
  {
    to: '/admin/reports',
    label: 'Reports',
    description: 'Review platform summaries and top performers',
    icon: FileText,
  },
  {
    to: '/admin/audit-logs',
    label: 'Audit Logs',
    description: 'Inspect recent platform activity entries',
    icon: ScrollText,
  },
];

const AdminDashboard = () => {
  const { user } = useAuth();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [stats, setStats] = useState(null);
  const [recentLogs, setRecentLogs] = useState([]);
  const [seedSummary, setSeedSummary] = useState(null);
  const [seedError, setSeedError] = useState('');
  const [seedBusy, setSeedBusy] = useState('');

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const load = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const [statsRes, logsRes] = await Promise.allSettled([
        adminService.getDashboardStats(),
        adminService.getAdminAuditLogs(),
      ]);

      if (!mountedRef.current || seqRef.current !== seq) return;

      if (statsRes.status === 'rejected') {
        const err = statsRes.reason;
        if (err?.status === 401) return;
        setError(extractSectionError(err, 'Failed to load admin dashboard'));
        setStats(null);
        return;
      }

      setStats(statsRes.value ?? {});
      if (logsRes.status === 'fulfilled' && Array.isArray(logsRes.value)) {
        setRecentLogs(logsRes.value.slice(0, 5));
      } else {
        setRecentLogs([]);
      }
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const handleDemoDryRun = useCallback(async () => {
    setSeedBusy('dry-run');
    setSeedError('');
    try {
      const summary = await adminService.getDemoSeedDryRun('indian-campus-demo-v1');
      if (!mountedRef.current) return;
      setSeedSummary(summary);
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      setSeedError(extractSectionError(e, 'Dry-run request failed'));
    } finally {
      if (mountedRef.current) setSeedBusy('');
    }
  }, []);

  const handleDemoExecute = useCallback(async () => {
    setSeedBusy('execute');
    setSeedError('');
    try {
      const summary = await adminService.executeDemoSeed('indian-campus-demo-v1');
      if (!mountedRef.current) return;
      setSeedSummary(summary);
      await load();
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      setSeedError(extractSectionError(e, 'Demo seed execution failed'));
    } finally {
      if (mountedRef.current) setSeedBusy('');
    }
  }, [load]);

  const greeting = useMemo(() => getGreetingByHour(), []);
  const formattedToday = useMemo(() => formatDisplayDate(), []);
  const adminLabel = useMemo(() => {
    const emailPrefix = String(user?.email ?? '').split('@')[0].trim();
    return user?.fullName?.trim() || emailPrefix || 'Administrator';
  }, [user]);

  const statCards = [
    {
      title: 'Total Students',
      value: stats?.totalStudents ?? 0,
      hint: 'Genuine student accounts',
      icon: <GraduationCap className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
      to: '/admin/users?role=STUDENT&origin=GENUINE',
    },
    {
      title: 'Total Recruiters',
      value: stats?.totalRecruiters ?? 0,
      hint: 'Genuine employer accounts',
      icon: <UserCheck className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-green-200 bg-green-50 text-[#16A34A]',
      to: '/admin/users?role=RECRUITER&origin=GENUINE',
    },
    {
      title: 'Total Admins',
      value: stats?.totalAdmins ?? 0,
      hint: 'Administrative operators',
      icon: <Shield className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-slate-200 bg-slate-100 text-[#172554]',
      to: '/admin/users?role=ADMIN',
    },
    {
      title: 'Total Companies',
      value: stats?.totalCompanies ?? 0,
      hint: 'Genuine recruiting orgs',
      icon: <Building2 className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
      to: '/admin/companies?origin=GENUINE',
    },
    {
      title: 'Total Jobs',
      value: stats?.totalJobs ?? 0,
      hint: 'Genuine campus job postings',
      icon: <Briefcase className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-amber-200 bg-amber-50 text-[#D97706]',
      to: '/admin/reports',
    },
    {
      title: 'Applications',
      value: stats?.totalApplications ?? 0,
      hint: 'Genuine student applications',
      icon: <FileText className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-slate-200 bg-slate-100 text-[#172554]',
      to: '/admin/analytics',
    },
    {
      title: 'Selected Placements',
      value: stats?.selectedPlacements ?? 0,
      hint: 'Genuine confirmed selections',
      icon: <Award className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-green-200 bg-green-50 text-[#16A34A]',
      to: '/admin/reports',
    },
  ];

  const demoMetrics = [
    {
      label: 'Demo Students',
      value: stats?.demoStudents ?? 0,
      to: '/admin/users?role=STUDENT&origin=DEMO',
    },
    {
      label: 'Demo Recruiters',
      value: stats?.demoRecruiters ?? 0,
      to: '/admin/users?role=RECRUITER&origin=DEMO',
    },
    {
      label: 'Demo Companies',
      value: stats?.demoCompanies ?? 0,
      to: '/admin/companies?origin=DEMO',
    },
    {
      label: 'Demo Jobs',
      value: stats?.demoJobs ?? 0,
      to: '/jobs',
    },
    {
      label: 'Demo Applications',
      value: stats?.demoApplications ?? 0,
      to: '/admin/analytics',
    },
    {
      label: 'Demo Selected',
      value: stats?.demoSelectedPlacements ?? 0,
      to: '/admin/reports',
    },
    {
      label: 'Practice Apps',
      value: stats?.practiceApplications ?? 0,
      to: '/admin/audit-logs',
    },
  ];

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading admin dashboard">
        <Skeleton className="h-28 w-full rounded-[12px]" />
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 7 }).map((_, i) => (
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

  if (error) {
    return (
      <div className="mx-auto max-w-3xl">
        <Alert
          variant="danger"
          title="Error loading admin dashboard"
          action={
            <Button variant="outline" size="sm" onClick={load}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 lg:flex-row lg:items-center lg:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2.5 text-xs text-[#64748B]">
            <span className="inline-flex items-center gap-1.5">
              <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{formattedToday}</span>
            </span>
            <Badge variant="violet">
              <Shield className="h-3 w-3" aria-hidden="true" />
              <span>Admin Console</span>
            </Badge>
          </div>
          <h1 className="mt-2 break-words text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            {greeting}, {adminLabel}
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Platform overview, account governance, placement analytics, and activity audit trail.
          </p>
        </div>

        <div className="flex shrink-0 flex-wrap gap-2.5">
          <Link
            to="/admin/users"
            className="inline-flex min-h-[42px] items-center justify-center gap-2 rounded-[10px] bg-[#2563EB] px-4 py-2 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#1D4ED8]"
          >
            <Users className="h-4 w-4" aria-hidden="true" />
            <span>Manage Users</span>
          </Link>
          <Link
            to="/admin/reports"
            className="inline-flex min-h-[42px] items-center justify-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC]"
          >
            <FileText className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
            <span>View Reports</span>
          </Link>
        </div>
      </header>

      {/* Platform KPI Cards */}
      <section
        aria-label="Platform statistics"
        className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4"
      >
        {statCards.map((c) => (
          <StatCard
            key={c.title}
            title={c.title}
            value={c.value}
            hint={c.hint}
            icon={c.icon}
            iconClass={c.iconClass}
            to={c.to}
          />
        ))}
      </section>

      {/* Isolated Demo Showcase Dataset Summary */}
      <Card className="p-5 sm:p-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-base font-semibold text-[#0F172A]">Demonstration Dataset Breakdown</h2>
            <Badge variant="neutral">Synthetic / Non-Auth</Badge>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              loading={seedBusy === 'dry-run'}
              disabled={Boolean(seedBusy)}
              onClick={handleDemoDryRun}
            >
              Preview Dry-Run
            </Button>
            <Button
              type="button"
              variant="primary"
              size="sm"
              loading={seedBusy === 'execute'}
              disabled={Boolean(seedBusy)}
              onClick={handleDemoExecute}
            >
              Execute Demo Seed
            </Button>
          </div>
        </div>
        <p className="mt-1 text-xs text-[#64748B]">
          Excluded from genuine platform adoption KPIs. Mutation requires server feature flag authorization.
        </p>

        {seedError ? (
          <div id="demo-seed-error" className="mt-3 rounded-[10px] border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-700">
            {seedError}
          </div>
        ) : null}

        {seedSummary ? (
          <div id="demo-seed-summary" className="mt-3 rounded-[10px] border border-blue-200 bg-[#EFF6FF] p-3.5 text-xs text-[#0F172A]">
            <p className="font-semibold">
              {seedSummary.dryRun ? 'Dry-Run Plan' : 'Seed Result'} · Batch: {seedSummary.batchId}
            </p>
            <p className="mt-1 text-[#475569]">{seedSummary.message}</p>
            <div className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-6">
              <span>Students: <strong>{seedSummary.studentsInserted}</strong></span>
              <span>Recruiters: <strong>{seedSummary.recruitersInserted}</strong></span>
              <span>Companies: <strong>{seedSummary.companiesInserted}</strong></span>
              <span>Jobs: <strong>{seedSummary.jobsInserted}</strong></span>
              <span>Apps: <strong>{seedSummary.applicationsInserted}</strong></span>
              <span>Genuine Users: <strong>{seedSummary.genuineUsersCount}</strong></span>
            </div>
          </div>
        ) : null}

        <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7">
          {demoMetrics.map((m) => (
            <Link
              key={m.label}
              to={m.to}
              className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3 transition-colors hover:border-[#CBD5E1] hover:bg-white"
            >
              <p className="text-xs font-medium text-[#64748B]">{m.label}</p>
              <p className="mt-1 text-xl font-bold tabular-nums text-[#0F172A]">{m.value}</p>
            </Link>
          ))}
        </div>
      </Card>

      {/* Recent Activity + Management Shortcuts */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <Card className="min-w-0 p-5 sm:p-6 lg:col-span-7">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">Recent Platform Activity</h2>
              <p className="mt-1 text-xs text-[#64748B]">
                Latest audit trail entries derived from platform entities.
              </p>
            </div>
            <Link
              to="/admin/audit-logs"
              className="inline-flex shrink-0 items-center gap-1 rounded-[8px] px-2.5 py-1.5 text-xs font-semibold text-[#2563EB] transition-colors hover:bg-[#EFF6FF] hover:text-[#1D4ED8]"
            >
              <span>View All Logs</span>
              <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
          </div>

          {recentLogs.length === 0 ? (
            <div className="mt-4">
              <EmptyState
                icon={ScrollText}
                title="No activity recorded yet"
                description="Platform user, company, job, and application events will appear here."
                className="py-8"
              />
            </div>
          ) : (
            <div className="mt-4 space-y-3">
              {recentLogs.map((log, i) => (
                <Link
                  key={`${log.timestamp}-${i}`}
                  to="/admin/audit-logs"
                  aria-label={`View audit log entry: ${log.action} by ${log.actor || 'system'}`}
                  className="flex flex-col gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5 transition-all duration-150 hover:border-slate-300 hover:bg-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge variant={getAuditActionVariant(log.action)}>{log.action}</Badge>
                      {log.demoData ? <Badge variant="neutral">Demo</Badge> : null}
                      <span className="truncate text-sm font-medium text-[#0F172A]">
                        {log.actor || '—'}
                      </span>
                    </div>
                    <p className="mt-1 truncate text-xs text-[#64748B]">
                      {log.subject || '—'}
                      {log.details ? ` · ${log.details}` : ''}
                    </p>
                  </div>
                  <span className="shrink-0 text-xs text-[#64748B]">
                    {formatDateTime(log.timestamp)}
                  </span>
                </Link>
              ))}
            </div>
          )}
        </Card>

        <Card className="min-w-0 p-5 sm:p-6 lg:col-span-5">
          <h2 className="text-base font-semibold text-[#0F172A]">Quick Actions</h2>
          <p className="mt-1 text-xs text-[#64748B]">Navigate to key administrative areas.</p>

          <nav aria-label="Admin quick actions" className="mt-4 space-y-2.5">
            {QUICK_ACTIONS.map(({ to, label, description, icon: Icon }) => (
              <Link
                key={to}
                to={to}
                className="group flex min-h-[48px] items-center justify-between gap-3 rounded-[10px] border border-[#E2E8F0] bg-white px-3.5 py-2.5 transition-colors hover:border-[#CBD5E1] hover:bg-[#F8FAFC]"
              >
                <span className="flex min-w-0 items-center gap-3">
                  <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
                    <Icon className="h-4 w-4" aria-hidden="true" />
                  </span>
                  <span className="min-w-0">
                    <span className="block truncate text-sm font-medium text-[#0F172A]">
                      {label}
                    </span>
                    <span className="block truncate text-xs text-[#64748B]">{description}</span>
                  </span>
                </span>
                <ArrowRight
                  className="h-4 w-4 shrink-0 text-[#94A3B8] transition-transform group-hover:translate-x-0.5 group-hover:text-[#0F172A]"
                  aria-hidden="true"
                />
              </Link>
            ))}
          </nav>
        </Card>
      </div>
    </div>
  );
};

export default React.memo(AdminDashboard);
