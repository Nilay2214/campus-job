import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Award,
  BarChart3,
  Briefcase,
  Building2,
  FileText,
  RefreshCw,
  TrendingUp,
  Users,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import adminService from '../../services/adminService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Skeleton from '../../components/ui/Skeleton';
import StatCard from '../../components/ui/StatCard';
import { extractSectionError } from '../../utils/adminDashboardUtils';
import {
  getApplicationsListRoute,
  getCompanyDetailRoute,
  getJobsListRoute,
  getUsersListRoute,
} from '../../utils/adminNavigation';

const MONTH_NAMES = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

const STATUS_COLORS = {
  PENDING: '#D97706',
  SHORTLISTED: '#2563EB',
  SELECTED: '#16A34A',
  REJECTED: '#DC2626',
};

const FALLBACK_CHART_COLORS = ['#2563EB', '#16A34A', '#172554', '#D97706', '#64748B'];

const formatMonthLabel = (year, month) => {
  const mIdx = Number(month) - 1;
  const monthName = MONTH_NAMES[mIdx] || String(month || '');
  return year ? `${monthName} ${year}` : monthName;
};

const formatEnumLabel = (value) =>
  String(value || 'Unknown')
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/\b\w/g, (ch) => ch.toUpperCase());

const LightTooltip = ({ active, payload, label }) => {
  if (!active || !payload?.length) return null;
  return (
    <div className="rounded-[10px] border border-[#E2E8F0] bg-white px-3 py-2 shadow-md">
      {label ? <p className="mb-1 text-xs font-semibold text-[#0F172A]">{label}</p> : null}
      <div className="space-y-1">
        {payload.map((entry, idx) => (
          <div key={idx} className="flex items-center justify-between gap-4 text-xs">
            <span className="flex items-center gap-1.5 text-[#64748B]">
              <span
                className="inline-block h-2 w-2 rounded-full"
                style={{ backgroundColor: entry.color || '#2563EB' }}
              />
              <span>{entry.name}</span>
            </span>
            <span className="font-semibold tabular-nums text-[#0F172A]">{entry.value ?? 0}</span>
          </div>
        ))}
      </div>
    </div>
  );
};

const PlacementAnalytics = () => {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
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

  const loadAnalytics = useCallback(async ({ isRefresh = false } = {}) => {
    const seq = ++seqRef.current;
    if (isRefresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }
    setError('');
    try {
      const res = await adminService.getAdminAnalytics();
      if (!mountedRef.current || seqRef.current !== seq) return;
      setData(res || {});
    } catch (err) {
      if (!mountedRef.current || seqRef.current !== seq) return;
      if (err?.status === 401) return;
      setError(extractSectionError(err, 'Failed to load placement analytics'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  }, []);

  useEffect(() => {
    loadAnalytics();
  }, [loadAnalytics]);

  const statusData = useMemo(() => {
    const map = data?.applicationsByStatus || {};
    return Object.entries(map).map(([key, value], idx) => ({
      rawKey: key,
      name: formatEnumLabel(key),
      value: Number(value) || 0,
      color: STATUS_COLORS[key] || FALLBACK_CHART_COLORS[idx % FALLBACK_CHART_COLORS.length],
    }));
  }, [data]);

  const monthlyComparison = useMemo(() => {
    const byKey = new Map();
    const upsert = (list, field) => {
      (list || []).forEach((item) => {
        const y = Number(item?.year) || 0;
        const m = Number(item?.month) || 0;
        const sortKey = y * 100 + m;
        const id = `${y}-${String(m).padStart(2, '0')}`;
        if (!byKey.has(id)) {
          byKey.set(id, {
            id,
            sortKey,
            label: formatMonthLabel(y, m),
            applications: 0,
            placements: 0,
          });
        }
        byKey.get(id)[field] = Number(item?.count) || 0;
      });
    };
    upsert(data?.applicationsByMonth, 'applications');
    upsert(data?.placementsByMonth, 'placements');
    return Array.from(byKey.values()).sort((a, b) => a.sortKey - b.sortKey);
  }, [data]);

  const registrationComparison = useMemo(() => {
    const byKey = new Map();
    const upsert = (list, field) => {
      (list || []).forEach((item) => {
        const y = Number(item?.year) || 0;
        const m = Number(item?.month) || 0;
        const sortKey = y * 100 + m;
        const id = `${y}-${String(m).padStart(2, '0')}`;
        if (!byKey.has(id)) {
          byKey.set(id, {
            id,
            sortKey,
            label: formatMonthLabel(y, m),
            students: 0,
            recruiters: 0,
            total: 0,
          });
        }
        byKey.get(id)[field] = Number(item?.count) || 0;
      });
    };
    upsert(data?.studentGrowth, 'students');
    upsert(data?.recruiterGrowth, 'recruiters');
    upsert(data?.userGrowth, 'total');
    return Array.from(byKey.values()).sort((a, b) => a.sortKey - b.sortKey);
  }, [data]);

  const jobsByTypeData = useMemo(() => {
    const map = data?.jobsByType || {};
    return Object.entries(map)
      .map(([key, value]) => ({
        rawKey: key,
        name: formatEnumLabel(key),
        count: Number(value) || 0,
      }))
      .sort((a, b) => b.count - a.count);
  }, [data]);

  const topCompanies = useMemo(() => {
    return Array.isArray(data?.topCompanies) ? data.topCompanies : [];
  }, [data]);

  const maxCompanyApplications = useMemo(() => {
    return topCompanies.reduce((max, c) => Math.max(max, Number(c?.applicationCount) || 0), 1);
  }, [topCompanies]);

  const kpis = useMemo(() => {
    const totalApplications = statusData.reduce((acc, s) => acc + s.value, 0);
    const selectedPlacements =
      statusData.find((s) => s.rawKey === 'SELECTED')?.value ?? 0;
    const selectionRate =
      totalApplications > 0 ? Math.round((selectedPlacements / totalApplications) * 100) : 0;
    const totalJobs = jobsByTypeData.reduce((acc, j) => acc + j.count, 0);
    const totalStudents = registrationComparison.reduce((acc, u) => acc + u.students, 0);
    const totalRecruiters = registrationComparison.reduce((acc, u) => acc + u.recruiters, 0);

    return [
      {
        title: 'Total Applications',
        value: totalApplications,
        hint: 'View all student applications',
        icon: <FileText className="h-5 w-5" aria-hidden="true" />,
        iconClass: 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
        to: getApplicationsListRoute(),
      },
      {
        title: 'Selected Placements',
        value: selectedPlacements,
        hint: `${selectionRate}% overall selection rate`,
        icon: <Award className="h-5 w-5" aria-hidden="true" />,
        iconClass: 'border-green-200 bg-green-50 text-[#16A34A]',
        to: getApplicationsListRoute({ status: 'SELECTED' }),
      },
      {
        title: 'Jobs Tracked',
        value: totalJobs,
        hint: `Across ${jobsByTypeData.length} job type${jobsByTypeData.length === 1 ? '' : 's'}`,
        icon: <Briefcase className="h-5 w-5" aria-hidden="true" />,
        iconClass: 'border-amber-200 bg-amber-50 text-[#D97706]',
        to: getJobsListRoute(),
      },
      {
        title: 'Registered Students',
        value: totalStudents,
        hint: `${totalRecruiters} recruiters across ${topCompanies.length} top companies`,
        icon: <Users className="h-5 w-5" aria-hidden="true" />,
        iconClass: 'border-slate-200 bg-slate-100 text-[#172554]',
        to: getUsersListRoute({ role: 'STUDENT' }),
      },
    ];
  }, [statusData, jobsByTypeData, registrationComparison, topCompanies]);

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading placement analytics">
        <h1 className="sr-only">Placement Analytics</h1>
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-28 rounded-[12px]" />
          ))}
        </div>
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <Skeleton className="h-80 rounded-[12px] lg:col-span-7" />
          <Skeleton className="h-80 rounded-[12px] lg:col-span-5" />
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:flex-row sm:items-center sm:justify-between sm:p-6">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-xs font-medium text-[#2563EB]">
            <BarChart3 className="h-4 w-4" aria-hidden="true" />
            <span>Admin Analytics</span>
          </div>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-[#0F172A]">
            Placement Analytics
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Click any KPI, chart bar, status segment, or company row to open matching records.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <Button
            variant="outline"
            size="sm"
            loading={refreshing}
            onClick={() => loadAnalytics({ isRefresh: true })}
          >
            <RefreshCw className="h-4 w-4" aria-hidden="true" />
            <span>Refresh</span>
          </Button>
        </div>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Unable to load placement analytics"
          action={<Button variant="outline" size="sm" onClick={() => loadAnalytics()}>Retry</Button>}
        >
          {error}
        </Alert>
      ) : null}

      <section aria-label="Analytics key metrics" className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {kpis.map((item) => (
          <StatCard
            key={item.title}
            title={item.title}
            value={item.value}
            hint={item.hint}
            icon={item.icon}
            iconClass={item.iconClass}
            to={item.to}
          />
        ))}
      </section>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Monthly Applications & Placements */}
        <Card className="p-5 sm:p-6 lg:col-span-7">
          <div className="mb-4 flex items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">
                Monthly Applications &amp; Placements
              </h2>
              <p className="mt-0.5 text-xs text-[#64748B]">
                Click any bar to inspect applications or selected students for that month
              </p>
            </div>
            <Link
              to="/admin/applications"
              className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <Badge variant="information">{monthlyComparison.length} months</Badge>
            </Link>
          </div>

          {monthlyComparison.length === 0 ? (
            <EmptyState
              icon={TrendingUp}
              title="No monthly trend data yet"
              description="Application and placement trends will appear as students apply to jobs."
            />
          ) : (
            <div className="min-w-0">
              <ResponsiveContainer width="100%" height={264}>
                <BarChart data={monthlyComparison} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                  <XAxis
                    dataKey="label"
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={{ stroke: '#E2E8F0' }}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip content={<LightTooltip />} />
                  <Legend wrapperStyle={{ fontSize: '12px', color: '#64748B' }} />
                  <Bar
                    dataKey="applications"
                    name="Applications"
                    fill="#2563EB"
                    radius={[6, 6, 0, 0]}
                    maxBarSize={36}
                    cursor="pointer"
                    onClick={(barData) => {
                      const monthId = barData?.payload?.id || barData?.id;
                      navigate(getApplicationsListRoute({ month: monthId }));
                    }}
                  />
                  <Bar
                    dataKey="placements"
                    name="Selected Placements"
                    fill="#16A34A"
                    radius={[6, 6, 0, 0]}
                    maxBarSize={36}
                    cursor="pointer"
                    onClick={(barData) => {
                      const monthId = barData?.payload?.id || barData?.id;
                      navigate(getApplicationsListRoute({ status: 'SELECTED', month: monthId }));
                    }}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>

        {/* Applications by Status */}
        <Card className="p-5 sm:p-6 lg:col-span-5">
          <div className="mb-4 flex items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">
                Applications by Status
              </h2>
              <p className="mt-0.5 text-xs text-[#64748B]">
                Click any slice or stage button to open the matching student list
              </p>
            </div>
          </div>

          {statusData.length === 0 ? (
            <EmptyState
              icon={FileText}
              title="No application status data"
              description="Status distributions appear once applications are recorded."
            />
          ) : (
            <div className="space-y-4">
              <div className="min-w-0">
                <ResponsiveContainer width="100%" height={220}>
                  <PieChart>
                    <Pie
                      data={statusData}
                      dataKey="value"
                      nameKey="name"
                      cx="50%"
                      cy="50%"
                      innerRadius={52}
                      outerRadius={84}
                      paddingAngle={2}
                      cursor="pointer"
                      onClick={(slice) => {
                        const rawStatus = slice?.rawKey || slice?.payload?.rawKey;
                        navigate(getApplicationsListRoute({ status: rawStatus }));
                      }}
                    >
                      {statusData.map((entry) => (
                        <Cell
                          key={entry.rawKey}
                          fill={entry.color}
                          stroke="#FFFFFF"
                          strokeWidth={2}
                          cursor="pointer"
                        />
                      ))}
                    </Pie>
                    <Tooltip content={<LightTooltip />} />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <div className="grid grid-cols-2 gap-2 border-t border-[#E2E8F0] pt-3">
                {statusData.map((entry) => (
                  <button
                    key={entry.rawKey}
                    type="button"
                    onClick={() => navigate(getApplicationsListRoute({ status: entry.rawKey }))}
                    aria-label={`${entry.name}: ${entry.value}. Filter applications to ${entry.name}`}
                    className="flex w-full cursor-pointer items-center justify-between rounded-[8px] border border-[#E2E8F0] bg-[#F8FAFC] px-3 py-2 text-left text-xs transition-all duration-150 hover:border-slate-300 hover:bg-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                  >
                    <span className="flex items-center gap-2 font-medium text-[#0F172A]">
                      <span
                        className="inline-block h-2.5 w-2.5 rounded-full"
                        style={{ backgroundColor: entry.color }}
                      />
                      <span>{entry.name}</span>
                    </span>
                    <span className="font-semibold tabular-nums text-[#0F172A]">{entry.value}</span>
                  </button>
                ))}
              </div>
            </div>
          )}
        </Card>
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Monthly Student & Recruiter Registrations */}
        <Card className="p-5 sm:p-6 lg:col-span-6">
          <div className="mb-4 flex items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">
                Monthly Student &amp; Recruiter Registrations
              </h2>
              <p className="mt-0.5 text-xs text-[#64748B]">
                Click Student or Recruiter bars to open accounts registered in that month
              </p>
            </div>
            <div className="flex items-center gap-1.5">
              <Link
                to={getUsersListRoute({ role: 'STUDENT' })}
                className="rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-[11px] font-semibold text-[#2563EB] hover:bg-blue-100"
              >
                Students
              </Link>
              <Link
                to={getUsersListRoute({ role: 'RECRUITER' })}
                className="rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[11px] font-semibold text-[#16A34A] hover:bg-green-100"
              >
                Recruiters
              </Link>
            </div>
          </div>

          {registrationComparison.length === 0 ? (
            <EmptyState
              icon={Users}
              title="No user growth history"
              description="Monthly registration metrics will appear here."
            />
          ) : (
            <div className="min-w-0">
              <ResponsiveContainer width="100%" height={240}>
                <BarChart data={registrationComparison} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                  <XAxis
                    dataKey="label"
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={{ stroke: '#E2E8F0' }}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip content={<LightTooltip />} />
                  <Legend wrapperStyle={{ fontSize: '12px', color: '#64748B' }} />
                  <Bar
                    dataKey="students"
                    name="Students"
                    fill="#2563EB"
                    radius={[6, 6, 0, 0]}
                    maxBarSize={30}
                    cursor="pointer"
                    onClick={(barData) => {
                      const monthId = barData?.payload?.id || barData?.id;
                      navigate(getUsersListRoute({ role: 'STUDENT', month: monthId }));
                    }}
                  />
                  <Bar
                    dataKey="recruiters"
                    name="Recruiters"
                    fill="#16A34A"
                    radius={[6, 6, 0, 0]}
                    maxBarSize={30}
                    cursor="pointer"
                    onClick={(barData) => {
                      const monthId = barData?.payload?.id || barData?.id;
                      navigate(getUsersListRoute({ role: 'RECRUITER', month: monthId }));
                    }}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>

        {/* Jobs by Employment Type */}
        <Card className="p-5 sm:p-6 lg:col-span-6">
          <div className="mb-4 flex items-center justify-between gap-3">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">Jobs by Employment Type</h2>
              <p className="mt-0.5 text-xs text-[#64748B]">
                Click a category bar to view jobs of that employment type
              </p>
            </div>
            <Link
              to="/admin/jobs"
              className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <Badge variant="neutral">{jobsByTypeData.reduce((a, b) => a + b.count, 0)} jobs</Badge>
            </Link>
          </div>

          {jobsByTypeData.length === 0 ? (
            <EmptyState
              icon={Briefcase}
              title="No job categories found"
              description="Job type distribution appears once employers publish roles."
            />
          ) : (
            <div className="min-w-0">
              <ResponsiveContainer width="100%" height={240}>
                <BarChart data={jobsByTypeData} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                  <XAxis
                    dataKey="name"
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={{ stroke: '#E2E8F0' }}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip content={<LightTooltip />} />
                  <Bar
                    dataKey="count"
                    name="Jobs"
                    fill="#2563EB"
                    radius={[6, 6, 0, 0]}
                    maxBarSize={44}
                    cursor="pointer"
                    onClick={(barData) => {
                      const rawType = barData?.rawKey || barData?.payload?.rawKey;
                      navigate(getJobsListRoute({ employmentType: rawType }));
                    }}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>
      </div>

      {/* Top Companies Leaderboard */}
      <Card className="overflow-hidden">
        <div className="flex flex-col gap-1 border-b border-[#E2E8F0] px-5 py-4 sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <div>
            <h2 className="text-base font-semibold text-[#0F172A]">Top Hiring Companies</h2>
            <p className="text-xs text-[#64748B]">
              Click a company row for its profile, or click Posted Jobs / Applications counts to filter records
            </p>
          </div>
          <Link
            to="/admin/companies"
            className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
          >
            <Badge variant="neutral">{topCompanies.length} ranked</Badge>
          </Link>
        </div>

        {topCompanies.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={Building2}
              title="No company activity recorded"
              description="Top hiring companies will appear once jobs and applications exist."
            />
          </div>
        ) : (
          <>
            <div className="hidden overflow-x-auto md:block">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-6 py-3">Company</th>
                    <th className="px-6 py-3">Posted Jobs</th>
                    <th className="px-6 py-3">Applications</th>
                    <th className="px-6 py-3">Application Share</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] bg-white">
                  {topCompanies.map((company, idx) => {
                    const apps = Number(company?.applicationCount) || 0;
                    const jobs = Number(company?.jobCount) || 0;
                    const pct = Math.max(4, Math.round((apps / maxCompanyApplications) * 100));
                    const companyName = company?.companyName || '';
                    const targetUrl = getCompanyDetailRoute(company?.companyId, companyName);
                    return (
                      <tr
                        key={`${company?.companyId ?? companyName}-${idx}`}
                        tabIndex={0}
                        onClick={() => navigate(targetUrl)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            navigate(targetUrl);
                          }
                        }}
                        className="cursor-pointer transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2563EB]"
                      >
                        <td className="px-6 py-3.5 font-medium text-[#0F172A]">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(targetUrl);
                            }}
                            aria-label={`View employer profile for ${companyName || 'company'}`}
                            className="flex items-center gap-2.5 rounded text-left hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                          >
                            <span className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-[#EFF6FF] text-xs font-semibold text-[#2563EB]">
                              {idx + 1}
                            </span>
                            <span>{companyName || 'Unknown company'}</span>
                          </button>
                        </td>
                        <td className="px-6 py-3.5 tabular-nums">
                          {company?.companyId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getJobsListRoute({ companyId: company.companyId }));
                              }}
                              className="inline-flex cursor-pointer items-center rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-semibold text-[#2563EB] hover:bg-blue-100"
                            >
                              {jobs}
                            </button>
                          ) : (
                            jobs
                          )}
                        </td>
                        <td className="px-6 py-3.5 font-semibold tabular-nums">
                          {company?.companyId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getApplicationsListRoute({ companyId: company.companyId }));
                              }}
                              className="inline-flex cursor-pointer items-center rounded-full border border-slate-200 bg-[#F8FAFC] px-2.5 py-0.5 text-xs font-semibold text-[#0F172A] hover:bg-slate-100"
                            >
                              {apps}
                            </button>
                          ) : (
                            apps
                          )}
                        </td>
                        <td className="px-6 py-3.5">
                          <div className="h-2 w-44 overflow-hidden rounded-full bg-[#E2E8F0]">
                            <div
                              className="h-full rounded-full bg-[#2563EB]"
                              style={{ width: `${apps === 0 ? 0 : pct}%` }}
                            />
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>

            <div className="divide-y divide-[#E2E8F0] md:hidden">
              {topCompanies.map((company, idx) => {
                const companyName = company?.companyName || '';
                const targetUrl = getCompanyDetailRoute(company?.companyId, companyName);
                return (
                  <button
                    key={`${company?.companyId ?? companyName}-${idx}`}
                    type="button"
                    onClick={() => navigate(targetUrl)}
                    className="flex w-full cursor-pointer items-center justify-between gap-3 px-4 py-3.5 text-left transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                  >
                    <div className="min-w-0">
                      <p className="truncate font-medium text-[#0F172A]">
                        {idx + 1}. {companyName || 'Unknown company'}
                      </p>
                      <p className="mt-0.5 text-xs text-[#64748B]">
                        {company?.jobCount ?? 0} job{Number(company?.jobCount) === 1 ? '' : 's'}
                      </p>
                    </div>
                    <Badge variant="information">{company?.applicationCount ?? 0} apps</Badge>
                  </button>
                );
              })}
            </div>
          </>
        )}
      </Card>
    </div>
  );
};

export default PlacementAnalytics;
