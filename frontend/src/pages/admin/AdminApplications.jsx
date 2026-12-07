import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ClipboardCheck, Download, Eye, Search, X } from 'lucide-react';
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
  getApplicationStatusMeta,
  triggerBlobDownload,
} from '../../utils/adminDashboardUtils';
import {
  getApplicationDetailRoute,
  getApplicationPageTitle,
  getCompanyDetailRoute,
  getJobDetailRoute,
  getUserDetailRoute,
} from '../../utils/adminNavigation';

const VALID_STATUSES = ['PENDING', 'SHORTLISTED', 'SELECTED', 'REJECTED'];
const STATUS_OPTIONS = ['', ...VALID_STATUSES];

const AdminApplications = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const statusFilter = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_STATUSES.includes(raw) ? raw : '';
  }, [searchParams]);

  const jobIdFilter = useMemo(() => {
    const raw = searchParams.get('jobId');
    return raw && /^\d+$/.test(raw) ? raw : '';
  }, [searchParams]);

  const companyIdFilter = useMemo(() => {
    const raw = searchParams.get('companyId');
    return raw && /^\d+$/.test(raw) ? raw : '';
  }, [searchParams]);

  const studentUserIdFilter = useMemo(() => {
    const raw = searchParams.get('studentUserId');
    return raw && /^\d+$/.test(raw) ? raw : '';
  }, [searchParams]);

  const recruiterIdFilter = useMemo(() => {
    const raw = searchParams.get('recruiterId');
    return raw && /^\d+$/.test(raw) ? raw : '';
  }, [searchParams]);

  const monthFilter = useMemo(() => {
    const raw = String(searchParams.get('month') ?? '').trim();
    return /^\d{4}-\d{2}$/.test(raw) ? raw : '';
  }, [searchParams]);

  const [searchInput, setSearchInput] = useState(() => searchParams.get('search') ?? '');
  const [appliedSearch, setAppliedSearch] = useState(() => searchParams.get('search') ?? '');
  const [sortBy, setSortBy] = useState('appliedAt');
  const [sortDirection, setSortDirection] = useState('desc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState('');
  const [appsPage, setAppsPage] = useState({ content: [], totalElements: 0, totalPages: 1 });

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
  }, [statusFilter, jobIdFilter, companyIdFilter, studentUserIdFilter, recruiterIdFilter, monthFilter]);

  const loadApplications = useCallback(async () => {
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
      if (statusFilter) params.status = statusFilter;
      if (jobIdFilter) params.jobId = jobIdFilter;
      if (companyIdFilter) params.companyId = companyIdFilter;
      if (studentUserIdFilter) params.studentUserId = studentUserIdFilter;
      if (recruiterIdFilter) params.recruiterId = recruiterIdFilter;
      if (monthFilter) params.month = monthFilter;
      if (appliedSearch) params.search = appliedSearch;

      const data = await adminService.getAdminApplications(params);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setAppsPage({
        content: Array.isArray(data?.content) ? data.content : [],
        totalElements: Number(data?.totalElements) || 0,
        totalPages: Math.max(1, Number(data?.totalPages) || 1),
      });
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load applications'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [
    page,
    pageSize,
    sortBy,
    sortDirection,
    statusFilter,
    jobIdFilter,
    companyIdFilter,
    studentUserIdFilter,
    recruiterIdFilter,
    monthFilter,
    appliedSearch,
  ]);

  useEffect(() => {
    loadApplications();
  }, [loadApplications]);

  const updateStatusFilter = useCallback(
    (nextStatus) => {
      const next = new URLSearchParams(searchParams);
      const val = String(nextStatus || '').trim().toUpperCase();
      if (VALID_STATUSES.includes(val)) next.set('status', val);
      else next.delete('status');
      setSearchParams(next);
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const removeParam = useCallback(
    (paramKey) => {
      const next = new URLSearchParams(searchParams);
      next.delete(paramKey);
      setSearchParams(next);
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const clearAllFilters = useCallback(() => {
    setSearchInput('');
    setAppliedSearch('');
    setSearchParams({});
    setPage(0);
  }, [setSearchParams]);

  const handleExportCsv = async () => {
    if (exporting) return;
    setExporting(true);
    try {
      const params = { sortBy, sortDirection };
      if (statusFilter) params.status = statusFilter;
      if (jobIdFilter) params.jobId = jobIdFilter;
      if (companyIdFilter) params.companyId = companyIdFilter;
      if (studentUserIdFilter) params.studentUserId = studentUserIdFilter;
      if (recruiterIdFilter) params.recruiterId = recruiterIdFilter;
      if (monthFilter) params.month = monthFilter;
      if (appliedSearch) params.search = appliedSearch;
      const blob = await adminService.exportApplicationsCsv(params);
      const tag = statusFilter ? `${statusFilter.toLowerCase()}-students` : 'applications';
      triggerBlobDownload(blob, `campusjobs-${tag}-${new Date().toISOString().slice(0, 10)}.csv`);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to export CSV'));
      }
    } finally {
      if (mountedRef.current) setExporting(false);
    }
  };

  const pageHeading = getApplicationPageTitle(statusFilter);

  if (loading && appsPage.content.length === 0 && !error) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading applications">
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
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:flex-row sm:items-center sm:justify-between sm:p-6">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <ClipboardCheck className="h-4 w-4" aria-hidden="true" />
            </span>
            <Link
              to="/admin/applications"
              onClick={clearAllFilters}
              className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <Badge variant="neutral">{appsPage.totalElements} Records</Badge>
            </Link>
            {statusFilter ? <Badge variant={getApplicationStatusMeta(statusFilter).variant}>{statusFilter}</Badge> : null}
            {monthFilter ? (
              <button
                type="button"
                onClick={() => removeParam('month')}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB] hover:bg-blue-100"
              >
                <span>Month: {monthFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
            {jobIdFilter ? (
              <button
                type="button"
                onClick={() => removeParam('jobId')}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]"
              >
                <span>Job #{jobIdFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
            {companyIdFilter ? (
              <button
                type="button"
                onClick={() => removeParam('companyId')}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]"
              >
                <span>Company #{companyIdFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
            {studentUserIdFilter ? (
              <button
                type="button"
                onClick={() => removeParam('studentUserId')}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]"
              >
                <span>Student #{studentUserIdFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
            {recruiterIdFilter ? (
              <button
                type="button"
                onClick={() => removeParam('recruiterId')}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]"
              >
                <span>Recruiter #{recruiterIdFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            {pageHeading}
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Click a student name for account details, job or company to inspect listings, or open the application record.
          </p>
        </div>

        <Button
          variant="primary"
          size="sm"
          loading={exporting}
          disabled={exporting || appsPage.totalElements === 0}
          onClick={handleExportCsv}
        >
          <Download className="h-4 w-4" aria-hidden="true" />
          <span>Export CSV</span>
        </Button>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Unable to load applications"
          action={<Button variant="outline" size="sm" onClick={loadApplications}>Retry</Button>}
        >
          {error}
        </Alert>
      ) : null}

      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-12 md:items-end">
          <div className="md:col-span-8">
            <Input
              id="admin-app-search"
              label="Search Applications"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search student name, college, email, role, company, or ID..."
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="md:col-span-4">
            <Select
              id="admin-app-sort"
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
              <option value="appliedAt:desc">Most Recent</option>
              <option value="appliedAt:asc">Oldest First</option>
              <option value="studentName:asc">Student Name (A–Z)</option>
              <option value="jobTitle:asc">Job Role (A–Z)</option>
              <option value="companyName:asc">Company Name (A–Z)</option>
            </Select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-[#E2E8F0] pt-4">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-[#64748B]">Stage:</span>
            {STATUS_OPTIONS.map((st) => {
              const active = statusFilter === st;
              return (
                <button
                  key={st || 'ALL'}
                  type="button"
                  aria-pressed={active}
                  onClick={() => updateStatusFilter(st)}
                  className={`rounded-[8px] border px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                      : 'border-[#E2E8F0] bg-white text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A]'
                  }`}
                >
                  {st || 'ALL'}
                </button>
              );
            })}
          </div>

          {statusFilter || jobIdFilter || companyIdFilter || studentUserIdFilter || recruiterIdFilter || monthFilter || appliedSearch ? (
            <Button variant="ghost" size="sm" onClick={clearAllFilters}>
              Clear Filters
            </Button>
          ) : null}
        </div>
      </Card>

      {appsPage.content.length === 0 ? (
        <EmptyState
          icon={ClipboardCheck}
          title="No applications found"
          description="No matching student applications were found for your current filter selection."
          actionLabel={statusFilter || appliedSearch || monthFilter ? 'Clear Filters' : undefined}
          onAction={clearAllFilters}
        />
      ) : (
        <>
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">Student</th>
                    <th className="px-4 py-3.5">College</th>
                    <th className="px-4 py-3.5">Job</th>
                    <th className="px-4 py-3.5">Company</th>
                    <th className="px-4 py-3.5">Applied On</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-5 py-3.5 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {appsPage.content.map((app) => {
                    const statusMeta = getApplicationStatusMeta(app.status);
                    const detailUrl = getApplicationDetailRoute(app.id);
                    return (
                      <tr
                        key={app.id}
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
                          {app.studentUserId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getUserDetailRoute(app.studentUserId));
                              }}
                              aria-label={`Open student profile for ${app.studentName || 'student'}`}
                              className="rounded text-left font-semibold text-[#0F172A] hover:text-[#2563EB] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                            >
                              {app.studentName || 'Unknown Student'}
                            </button>
                          ) : (
                            <span className="font-semibold text-[#0F172A]">
                              {app.studentName || 'Unknown Student'}
                            </span>
                          )}
                          <p className="mt-0.5 text-xs text-[#64748B]">{app.studentEmail || '—'}</p>
                        </td>
                        <td className="px-4 py-4 text-xs">
                          <p className="font-medium text-[#0F172A]">{app.collegeName || '—'}</p>
                          <p className="text-[#64748B]">
                            {app.branch || '—'}
                            {app.cgpa ? ` · ${app.cgpa} CGPA` : ''}
                          </p>
                        </td>
                        <td className="px-4 py-4 text-xs text-[#0F172A]">
                          {app.jobId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getJobDetailRoute(app.jobId));
                              }}
                              className="font-medium text-[#2563EB] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                            >
                              {app.jobTitle || '—'}
                            </button>
                          ) : (
                            app.jobTitle || '—'
                          )}
                        </td>
                        <td className="px-4 py-4 text-xs">
                          {app.companyId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getCompanyDetailRoute(app.companyId, app.companyName));
                              }}
                              className="font-medium text-[#0F172A] hover:text-[#2563EB] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                            >
                              {app.companyName || '—'}
                            </button>
                          ) : (
                            app.companyName || '—'
                          )}
                        </td>
                        <td className="whitespace-nowrap px-4 py-4 text-xs text-[#64748B]">
                          {formatShortDate(app.appliedAt)}
                        </td>
                        <td className="px-4 py-4">
                          <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                        </td>
                        <td className="px-5 py-4 text-right">
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(detailUrl);
                            }}
                          >
                            <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                            <span>View</span>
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
            {appsPage.content.map((app) => {
              const statusMeta = getApplicationStatusMeta(app.status);
              return (
                <Card
                  key={app.id}
                  onClick={() => navigate(getApplicationDetailRoute(app.id))}
                  className="cursor-pointer p-4 transition-colors hover:border-slate-300"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <h2 className="truncate text-sm font-semibold text-[#0F172A]">
                        {app.studentName || 'Unknown candidate'}
                      </h2>
                      <p className="truncate text-xs text-[#64748B]">{app.collegeName || app.studentEmail || '—'}</p>
                      <p className="mt-1 truncate text-xs font-medium text-[#0F172A]">
                        {app.jobTitle || '—'} · {app.companyName || '—'}
                      </p>
                    </div>
                    <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                  </div>
                  <p className="mt-3 border-t border-[#E2E8F0] pt-3 text-xs text-[#64748B]">
                    Applied {formatShortDate(app.appliedAt)}
                  </p>
                </Card>
              );
            })}
          </div>

          <Pagination
            variant="light"
            currentPage={page}
            totalPages={appsPage.totalPages}
            pageSize={pageSize}
            totalElements={appsPage.totalElements}
            loading={loading}
            onPageChange={(nextPage) => setPage(nextPage)}
            onPageSizeChange={(nextSize) => {
              setPage(0);
              setPageSize(nextSize);
            }}
          />
        </>
      )}
    </div>
  );
};

export default React.memo(AdminApplications);
