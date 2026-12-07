import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  Briefcase,
  Building2,
  ClipboardCheck,
  Download,
  Phone,
  Search,
  ShieldAlert,
  UserX,
  Users as UsersIcon,
  X,
} from 'lucide-react';
import adminService from '../../services/adminService';
import Pagination from '../../components/jobs/Pagination';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatShortDate,
  getRoleBadgeVariant,
  triggerBlobDownload,
} from '../../utils/adminDashboardUtils';
import {
  getApplicationsListRoute,
  getCompanyDetailRoute,
  getJobsListRoute,
  getUserDetailRoute,
} from '../../utils/adminNavigation';

const ROLE_OPTIONS = ['', 'STUDENT', 'RECRUITER', 'ADMIN'];
const VALID_ROLES = ['STUDENT', 'RECRUITER', 'ADMIN'];
const VALID_STATUSES = ['ACTIVE', 'DISABLED'];

const getPageHeading = (role) => {
  if (role === 'STUDENT') return 'Students';
  if (role === 'RECRUITER') return 'Recruiters';
  if (role === 'ADMIN') return 'Administrators';
  return 'Manage Users';
};

const ManageUsers = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const roleFilter = useMemo(() => {
    const raw = String(searchParams.get('role') ?? '').trim().toUpperCase();
    return VALID_ROLES.includes(raw) ? raw : '';
  }, [searchParams]);

  const statusFilter = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_STATUSES.includes(raw) ? raw : '';
  }, [searchParams]);

  const monthFilter = useMemo(() => {
    const raw = String(searchParams.get('month') ?? '').trim();
    return /^\d{4}-\d{2}$/.test(raw) ? raw : '';
  }, [searchParams]);

  const [searchInput, setSearchInput] = useState(() => searchParams.get('search') ?? '');
  const [appliedSearch, setAppliedSearch] = useState(() => searchParams.get('search') ?? '');
  const [sortBy, setSortBy] = useState('id');
  const [sortDirection, setSortDirection] = useState('desc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [usersPage, setUsersPage] = useState({ content: [], totalElements: 0, totalPages: 1 });
  const [exporting, setExporting] = useState(false);

  const [confirmTarget, setConfirmTarget] = useState(null);
  const [toggling, setToggling] = useState(false);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      setAppliedSearch(searchInput.trim());
      setPage(0);
    }, 250);
    return () => clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    setPage(0);
  }, [roleFilter, statusFilter, monthFilter]);

  useEffect(() => {
    if (!confirmTarget || toggling) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') setConfirmTarget(null);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [confirmTarget, toggling]);

  const load = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const params = {
        pageNumber: page,
        pageSize,
        sortBy,
        sortDirection,
      };
      if (roleFilter) params.role = roleFilter;
      if (statusFilter) params.status = statusFilter;
      if (monthFilter) params.month = monthFilter;
      if (appliedSearch) params.search = appliedSearch;

      const data = await adminService.getAdminUsersPaged(params);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setUsersPage({
        content: Array.isArray(data?.content) ? data.content : [],
        totalElements: Number(data?.totalElements) || 0,
        totalPages: Math.max(1, Number(data?.totalPages) || 1),
      });
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load users'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [page, pageSize, sortBy, sortDirection, roleFilter, statusFilter, monthFilter, appliedSearch]);

  useEffect(() => {
    load();
  }, [load]);

  const updateUserFilters = useCallback(
    ({ role, status, month, clearAll = false }) => {
      if (clearAll) {
        setSearchInput('');
        setAppliedSearch('');
        setSearchParams({});
        setPage(0);
        return;
      }
      const next = new URLSearchParams(searchParams);
      if (role !== undefined) {
        const val = String(role ?? '').trim().toUpperCase();
        if (VALID_ROLES.includes(val)) next.set('role', val);
        else next.delete('role');
      }
      if (status !== undefined) {
        const val = String(status ?? '').trim().toUpperCase();
        if (VALID_STATUSES.includes(val)) next.set('status', val);
        else next.delete('status');
      }
      if (month !== undefined) {
        const val = String(month ?? '').trim();
        if (/^\d{4}-\d{2}$/.test(val)) next.set('month', val);
        else next.delete('month');
      }
      setSearchParams(next);
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const confirmToggle = (u, enabled) => {
    setConfirmTarget({ user: u, enabled });
  };

  const applyToggle = async () => {
    if (!confirmTarget || toggling) return;
    const { user, enabled } = confirmTarget;
    setToggling(true);
    try {
      await adminService.updateUserStatus(user.id, enabled);
      if (!mountedRef.current) return;
      toast.success(`${user.email} ${enabled ? 'enabled' : 'disabled'}`);
      setUsersPage((prev) => ({
        ...prev,
        content: prev.content.map((u) => (u.id === user.id ? { ...u, enabled } : u)),
      }));
      setConfirmTarget(null);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to update user status'));
      }
    } finally {
      if (mountedRef.current) {
        setToggling(false);
      }
    }
  };

  const handleExportCsv = async () => {
    if (exporting) return;
    setExporting(true);
    try {
      const params = { sortBy, sortDirection };
      if (roleFilter) params.role = roleFilter;
      if (statusFilter) params.status = statusFilter;
      if (monthFilter) params.month = monthFilter;
      if (appliedSearch) params.search = appliedSearch;
      const blob = await adminService.exportUsersCsv(params);
      const roleTag = roleFilter ? `${roleFilter.toLowerCase()}s` : 'users';
      triggerBlobDownload(blob, `campusjobs-${roleTag}-${new Date().toISOString().slice(0, 10)}.csv`);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to export CSV'));
      }
    } finally {
      if (mountedRef.current) setExporting(false);
    }
  };

  const heading = getPageHeading(roleFilter);
  const isStudentView = roleFilter === 'STUDENT';
  const isRecruiterView = roleFilter === 'RECRUITER';

  if (loading && usersPage.content.length === 0 && !error) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading users">
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <Skeleton className="h-20 w-full rounded-[12px]" />
        <div className="space-y-3">
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-16 rounded-[12px]" />
          ))}
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <UsersIcon className="h-4 w-4" aria-hidden="true" />
            </span>
            <Link
              to="/admin/users"
              className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
              title="View all platform users"
            >
              <Badge variant="neutral">{usersPage.totalElements} Records</Badge>
            </Link>
            {roleFilter ? <Badge variant={getRoleBadgeVariant(roleFilter)}>{roleFilter}</Badge> : null}
            {monthFilter ? (
              <button
                type="button"
                onClick={() => updateUserFilters({ month: '' })}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB] hover:bg-blue-100"
              >
                <span>Month: {monthFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            {heading}
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            {isStudentView
              ? 'All registered students across colleges, departments, and placement applications. Click any student to open their profile.'
              : isRecruiterView
              ? 'All employer recruiters with linked companies, posted roles, and received applications.'
              : 'Inspect all student, recruiter, and admin accounts, or click any row for full profile details.'}
          </p>
        </div>

        <Button
          variant="primary"
          size="sm"
          loading={exporting}
          disabled={exporting || usersPage.totalElements === 0}
          onClick={handleExportCsv}
        >
          <Download className="h-4 w-4" aria-hidden="true" />
          <span>Export CSV</span>
        </Button>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Error loading users"
          action={<Button variant="outline" size="sm" onClick={load}>Retry</Button>}
        >
          {error}
        </Alert>
      ) : null}

      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-12 md:items-end">
          <div className="md:col-span-5">
            <Input
              id="admin-user-search"
              label="Search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search name, email, college, department, company, or ID..."
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="md:col-span-3">
            <Select
              id="admin-user-status"
              label="Account Status"
              value={statusFilter}
              onChange={(e) => updateUserFilters({ status: e.target.value })}
              className="min-h-[44px]"
            >
              <option value="">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="DISABLED">Disabled</option>
            </Select>
          </div>

          <div className="md:col-span-4">
            <Select
              id="admin-user-sort"
              label="Sort By"
              value={`${sortBy}:${sortDirection}`}
              onChange={(e) => {
                const [field, dir] = e.target.value.split(':');
                setSortBy(field);
                setSortDirection(dir);
                setPage(0);
              }}
              className="min-h-[44px]"
            >
              <option value="id:desc">Newest Registered (ID ↓)</option>
              <option value="id:asc">Oldest Registered (ID ↑)</option>
              <option value="createdAt:desc">Registration Date (Newest)</option>
              <option value="email:asc">Email (A–Z)</option>
              {isStudentView ? (
                <option value="applicationCount:desc">Most Applications</option>
              ) : null}
              {isRecruiterView ? (
                <option value="jobsPostedCount:desc">Most Jobs Posted</option>
              ) : null}
            </Select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-[#E2E8F0] pt-4">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-[#64748B]">Role:</span>
            {ROLE_OPTIONS.map((r) => {
              const active = roleFilter === r;
              return (
                <button
                  key={r || 'ALL'}
                  type="button"
                  aria-pressed={active}
                  onClick={() => updateUserFilters({ role: r })}
                  className={`rounded-[8px] border px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                      : 'border-[#E2E8F0] bg-white text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A]'
                  }`}
                >
                  {r || 'ALL'}
                </button>
              );
            })}
          </div>

          {roleFilter || statusFilter || monthFilter || appliedSearch ? (
            <Button variant="ghost" size="sm" onClick={() => updateUserFilters({ clearAll: true })}>
              Clear Filters
            </Button>
          ) : null}
        </div>
      </Card>

      {usersPage.content.length === 0 ? (
        <EmptyState
          icon={UserX}
          title="No users found"
          description="No accounts match your current search or filter selection."
          actionLabel={roleFilter || statusFilter || monthFilter || appliedSearch ? 'Clear Filters' : undefined}
          onAction={() => updateUserFilters({ clearAll: true })}
        />
      ) : (
        <>
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    {isStudentView ? (
                      <>
                        <th className="px-5 py-3.5">Student</th>
                        <th className="px-4 py-3.5">Mobile</th>
                        <th className="px-4 py-3.5">College &amp; Dept</th>
                        <th className="px-4 py-3.5">Grad Year</th>
                        <th className="px-4 py-3.5">Profile</th>
                        <th className="px-4 py-3.5">Applications</th>
                        <th className="px-4 py-3.5">Status</th>
                        <th className="px-4 py-3.5">Registered</th>
                        <th className="px-5 py-3.5 text-right">Actions</th>
                      </>
                    ) : isRecruiterView ? (
                      <>
                        <th className="px-5 py-3.5">Recruiter</th>
                        <th className="px-4 py-3.5">Company</th>
                        <th className="px-4 py-3.5">Phone Verification</th>
                        <th className="px-4 py-3.5">Jobs Posted</th>
                        <th className="px-4 py-3.5">Applications</th>
                        <th className="px-4 py-3.5">Status</th>
                        <th className="px-4 py-3.5">Registered</th>
                        <th className="px-5 py-3.5 text-right">Actions</th>
                      </>
                    ) : (
                      <>
                        <th className="px-5 py-3.5">User</th>
                        <th className="px-4 py-3.5">Role</th>
                        <th className="px-4 py-3.5">Organization / Academic</th>
                        <th className="px-4 py-3.5">Activity</th>
                        <th className="px-4 py-3.5">Status</th>
                        <th className="px-4 py-3.5">Registered</th>
                        <th className="px-5 py-3.5 text-right">Actions</th>
                      </>
                    )}
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {usersPage.content.map((u) => {
                    const isProtectedAdmin =
                      String(u.role).toUpperCase() === 'ADMIN' && Boolean(u.enabled);
                    const detailUrl = getUserDetailRoute(u.id);
                    const isStudent = u.role === 'STUDENT';
                    const isRecruiter = u.role === 'RECRUITER';

                    return (
                      <tr
                        key={u.id}
                        tabIndex={0}
                        onClick={() => navigate(detailUrl)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            navigate(detailUrl);
                          }
                        }}
                        className="cursor-pointer transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2563EB]"
                      >
                        <td className="px-5 py-4">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(detailUrl);
                            }}
                            aria-label={`View details for ${u.fullName || u.email}`}
                            className="rounded text-left font-semibold text-[#0F172A] hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                          >
                            {u.fullName || u.email}
                          </button>
                          <p className="mt-0.5 text-xs text-[#64748B]">{u.email}</p>
                        </td>

                        {isStudentView ? (
                          <>
                            <td className="px-4 py-4 text-xs text-[#64748B]">
                              {u.maskedPhone ? (
                                <span className="inline-flex items-center gap-1">
                                  <Phone className="h-3 w-3" aria-hidden="true" />
                                  <span>{u.maskedPhone}</span>
                                </span>
                              ) : (
                                '—'
                              )}
                            </td>
                            <td className="px-4 py-4 text-xs">
                              <p className="font-medium text-[#0F172A]">{u.collegeName || '—'}</p>
                              <p className="text-[#64748B]">{u.department || u.branch || '—'}</p>
                            </td>
                            <td className="px-4 py-4 text-xs text-[#0F172A]">
                              {u.graduationYear || '—'}
                            </td>
                            <td className="px-4 py-4 text-xs">
                              <span className="font-semibold tabular-nums text-[#0F172A]">
                                {u.profileCompletionPercent ?? 0}%
                              </span>
                            </td>
                            <td className="px-4 py-4">
                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  navigate(getApplicationsListRoute({ studentUserId: u.id }));
                                }}
                                aria-label={`View ${u.applicationCount ?? 0} applications for ${u.fullName || u.email}`}
                                className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-semibold text-[#2563EB] hover:bg-blue-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                              >
                                <ClipboardCheck className="h-3 w-3" aria-hidden="true" />
                                <span>{u.applicationCount ?? 0}</span>
                              </button>
                            </td>
                          </>
                        ) : isRecruiterView ? (
                          <>
                            <td className="px-4 py-4 text-xs">
                              {u.companyId ? (
                                <button
                                  type="button"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    navigate(getCompanyDetailRoute(u.companyId));
                                  }}
                                  className="inline-flex items-center gap-1 font-medium text-[#2563EB] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                                >
                                  <Building2 className="h-3.5 w-3.5" aria-hidden="true" />
                                  <span>{u.companyName || 'View Company'}</span>
                                </button>
                              ) : (
                                '—'
                              )}
                            </td>
                            <td className="px-4 py-4 text-xs">
                              <Badge variant={u.phoneVerified ? 'success' : 'neutral'}>
                                {u.phoneVerified ? 'Verified' : 'Unverified'}
                              </Badge>
                            </td>
                            <td className="px-4 py-4">
                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  navigate(getJobsListRoute({ recruiterId: u.id }));
                                }}
                                aria-label={`View ${u.jobsPostedCount ?? 0} jobs posted by ${u.fullName || u.email}`}
                                className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-semibold text-[#2563EB] hover:bg-blue-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                              >
                                <Briefcase className="h-3 w-3" aria-hidden="true" />
                                <span>{u.jobsPostedCount ?? 0}</span>
                              </button>
                            </td>
                            <td className="px-4 py-4">
                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  navigate(getApplicationsListRoute({ recruiterId: u.id }));
                                }}
                                aria-label={`View ${u.applicationsReceivedCount ?? 0} applications received by ${u.fullName || u.email}`}
                                className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-slate-200 bg-[#F8FAFC] px-2.5 py-0.5 text-xs font-semibold text-[#0F172A] hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                              >
                                <ClipboardCheck className="h-3 w-3" aria-hidden="true" />
                                <span>{u.applicationsReceivedCount ?? 0}</span>
                              </button>
                            </td>
                          </>
                        ) : (
                          <>
                            <td className="px-4 py-4">
                              <Badge variant={getRoleBadgeVariant(u.role)}>{u.role}</Badge>
                            </td>
                            <td className="px-4 py-4 text-xs text-[#64748B]">
                              {isStudent
                                ? [u.collegeName, u.department || u.branch].filter(Boolean).join(' · ') || '—'
                                : isRecruiter
                                ? u.companyName || '—'
                                : 'Platform Admin'}
                            </td>
                            <td className="px-4 py-4 text-xs">
                              {isStudent ? (
                                <button
                                  type="button"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    navigate(getApplicationsListRoute({ studentUserId: u.id }));
                                  }}
                                  className="font-semibold text-[#2563EB] hover:underline"
                                >
                                  {u.applicationCount ?? 0} applications
                                </button>
                              ) : isRecruiter ? (
                                <button
                                  type="button"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    navigate(getJobsListRoute({ recruiterId: u.id }));
                                  }}
                                  className="font-semibold text-[#2563EB] hover:underline"
                                >
                                  {u.jobsPostedCount ?? 0} jobs
                                </button>
                              ) : (
                                '—'
                              )}
                            </td>
                          </>
                        )}

                        <td className="px-4 py-4">
                          <Badge variant={u.enabled ? 'success' : 'neutral'}>
                            {u.enabled ? 'Active' : 'Disabled'}
                          </Badge>
                        </td>
                        <td className="whitespace-nowrap px-4 py-4 text-xs text-[#64748B]">
                          {formatShortDate(u.createdAt)}
                        </td>
                        <td className="px-5 py-4 text-right">
                          <Button
                            variant={u.enabled ? 'danger' : 'primary'}
                            size="sm"
                            onClick={(e) => {
                              e.stopPropagation();
                              confirmToggle(u, !u.enabled);
                            }}
                            disabled={isProtectedAdmin || Boolean(u.demoData)}
                            title={
                              u.demoData
                                ? 'Protected non-authentication account'
                                : isProtectedAdmin
                                ? 'Cannot disable the last/active ADMIN account'
                                : u.enabled
                                ? 'Disable this user'
                                : 'Enable this user'
                            }
                          >
                            {u.demoData ? 'Locked' : u.enabled ? 'Disable' : 'Enable'}
                          </Button>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:hidden">
            {usersPage.content.map((u) => {
              const isProtectedAdmin =
                String(u.role).toUpperCase() === 'ADMIN' && Boolean(u.enabled);
              const detailUrl = getUserDetailRoute(u.id);
              return (
                <Card
                  key={u.id}
                  onClick={() => navigate(detailUrl)}
                  className="cursor-pointer p-4 transition-colors hover:border-slate-300"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="text-xs font-medium text-[#64748B]">ID #{u.id}</p>
                      <p className="mt-0.5 truncate text-sm font-semibold text-[#0F172A]">
                        {u.fullName || u.email}
                      </p>
                      <p className="truncate text-xs text-[#64748B]">{u.email}</p>
                      {u.collegeName ? (
                        <p className="mt-1 truncate text-xs text-[#475569]">{u.collegeName}</p>
                      ) : u.companyName ? (
                        <p className="mt-1 truncate text-xs text-[#475569]">{u.companyName}</p>
                      ) : null}
                    </div>
                    <Badge variant={u.enabled ? 'success' : 'neutral'} className="shrink-0">
                      {u.enabled ? 'Active' : 'Disabled'}
                    </Badge>
                  </div>

                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-3">
                    <div className="flex items-center gap-2">
                      <Badge variant={getRoleBadgeVariant(u.role)}>{u.role}</Badge>
                      <span className="text-xs text-[#64748B]">{formatShortDate(u.createdAt)}</span>
                    </div>

                    <Button
                      variant={u.enabled ? 'danger' : 'primary'}
                      size="sm"
                      onClick={(e) => {
                        e.stopPropagation();
                        confirmToggle(u, !u.enabled);
                      }}
                      disabled={isProtectedAdmin || Boolean(u.demoData)}
                    >
                      {u.demoData ? 'Locked' : u.enabled ? 'Disable' : 'Enable'}
                    </Button>
                  </div>
                </Card>
              );
            })}
          </div>

          <Pagination
            variant="light"
            currentPage={page}
            totalPages={usersPage.totalPages}
            pageSize={pageSize}
            totalElements={usersPage.totalElements}
            loading={loading}
            onPageChange={(nextPage) => setPage(nextPage)}
            onPageSizeChange={(nextSize) => {
              setPage(0);
              setPageSize(nextSize);
            }}
          />
        </>
      )}

      {confirmTarget ? (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-[#0F172A]/45 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="confirm-title"
        >
          <Card className="w-full max-w-md p-6 shadow-xl">
            <div className="flex items-center gap-3">
              <span
                className={`inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-[10px] border ${
                  confirmTarget.enabled
                    ? 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]'
                    : 'border-amber-200 bg-amber-50 text-[#D97706]'
                }`}
              >
                <ShieldAlert className="h-5 w-5" aria-hidden="true" />
              </span>
              <h2 id="confirm-title" className="text-lg font-semibold text-[#0F172A]">
                {confirmTarget.enabled ? 'Enable User Account' : 'Disable User Account'}
              </h2>
            </div>

            <p className="mt-3 text-sm leading-6 text-[#64748B]">
              Are you sure you want to{' '}
              <strong className="text-[#0F172A]">
                {confirmTarget.enabled ? 'enable' : 'disable'}
              </strong>{' '}
              <span className="font-medium text-[#0F172A]">{confirmTarget.user.email}</span>?
            </p>

            {!confirmTarget.enabled ? (
              <Alert variant="warning" className="mt-3">
                A disabled user cannot sign in and active tokens are invalidated. Existing jobs and
                records remain preserved.
              </Alert>
            ) : null}

            <div className="mt-6 flex flex-col-reverse gap-2.5 sm:flex-row sm:justify-end">
              <Button variant="outline" onClick={() => setConfirmTarget(null)} disabled={toggling}>
                Cancel
              </Button>
              <Button
                variant={confirmTarget.enabled ? 'primary' : 'danger'}
                loading={toggling}
                disabled={toggling}
                onClick={applyToggle}
              >
                {toggling ? 'Saving...' : confirmTarget.enabled ? 'Enable' : 'Disable'}
              </Button>
            </div>
          </Card>
        </div>
      ) : null}
    </div>
  );
};

export default React.memo(ManageUsers);
