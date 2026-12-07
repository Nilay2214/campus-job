import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import { Briefcase, ClipboardCheck, Download, MapPin, Search, X } from 'lucide-react';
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
  formatSalaryRange,
  formatShortDate,
  getJobStatusMeta,
  triggerBlobDownload,
} from '../../utils/adminDashboardUtils';
import {
  getApplicationsListRoute,
  getCompanyDetailRoute,
  getJobDetailRoute,
} from '../../utils/adminNavigation';

const VALID_STATUSES = ['ACTIVE', 'CLOSED', 'DRAFT'];
const STATUS_OPTIONS = ['', 'ACTIVE', 'CLOSED', 'DRAFT'];
const EMPLOYMENT_TYPES = ['', 'FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP'];

const formatEmploymentType = (value) =>
  String(value || '—')
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());

const AdminJobs = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const statusFilter = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_STATUSES.includes(raw) ? raw : '';
  }, [searchParams]);

  const employmentTypeFilter = useMemo(() => {
    return String(searchParams.get('employmentType') ?? '').trim().toUpperCase();
  }, [searchParams]);

  const companyIdFilter = useMemo(() => {
    const raw = searchParams.get('companyId');
    return raw && /^\d+$/.test(raw) ? raw : '';
  }, [searchParams]);

  const recruiterIdFilter = useMemo(() => {
    const raw = searchParams.get('recruiterId');
    return raw && /^\d+$/.test(raw) ? raw : '';
  }, [searchParams]);

  const [searchInput, setSearchInput] = useState(() => searchParams.get('search') ?? '');
  const [appliedSearch, setAppliedSearch] = useState(() => searchParams.get('search') ?? '');
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDirection, setSortDirection] = useState('desc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState('');
  const [jobsPage, setJobsPage] = useState({ content: [], totalElements: 0, totalPages: 1 });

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
  }, [statusFilter, employmentTypeFilter, companyIdFilter, recruiterIdFilter]);

  const loadJobs = useCallback(async () => {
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
      if (employmentTypeFilter) params.employmentType = employmentTypeFilter;
      if (companyIdFilter) params.companyId = companyIdFilter;
      if (recruiterIdFilter) params.recruiterId = recruiterIdFilter;
      if (appliedSearch) params.search = appliedSearch;

      const data = await adminService.getAdminJobs(params);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setJobsPage({
        content: Array.isArray(data?.content) ? data.content : [],
        totalElements: Number(data?.totalElements) || 0,
        totalPages: Math.max(1, Number(data?.totalPages) || 1),
      });
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load job listings'));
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
    employmentTypeFilter,
    companyIdFilter,
    recruiterIdFilter,
    appliedSearch,
  ]);

  useEffect(() => {
    loadJobs();
  }, [loadJobs]);

  const updateFilters = useCallback(
    ({ status, employmentType, companyId, recruiterId, clearAll = false }) => {
      if (clearAll) {
        setSearchInput('');
        setAppliedSearch('');
        setSearchParams({});
        setPage(0);
        return;
      }
      const next = new URLSearchParams(searchParams);
      if (status !== undefined) {
        const val = String(status || '').trim().toUpperCase();
        if (VALID_STATUSES.includes(val)) next.set('status', val);
        else next.delete('status');
      }
      if (employmentType !== undefined) {
        const val = String(employmentType || '').trim().toUpperCase();
        if (val) next.set('employmentType', val);
        else next.delete('employmentType');
      }
      if (companyId === '') next.delete('companyId');
      if (recruiterId === '') next.delete('recruiterId');
      setSearchParams(next);
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const handleExportCsv = async () => {
    if (exporting) return;
    setExporting(true);
    try {
      const params = { sortBy, sortDirection };
      if (statusFilter) params.status = statusFilter;
      if (employmentTypeFilter) params.employmentType = employmentTypeFilter;
      if (companyIdFilter) params.companyId = companyIdFilter;
      if (recruiterIdFilter) params.recruiterId = recruiterIdFilter;
      if (appliedSearch) params.search = appliedSearch;
      const blob = await adminService.exportJobsCsv(params);
      triggerBlobDownload(blob, `campusjobs-jobs-${new Date().toISOString().slice(0, 10)}.csv`);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to export jobs CSV'));
      }
    } finally {
      if (mountedRef.current) setExporting(false);
    }
  };

  const heading = statusFilter
    ? `${statusFilter.charAt(0) + statusFilter.slice(1).toLowerCase()} Jobs`
    : 'All Jobs';

  if (loading && jobsPage.content.length === 0 && !error) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading jobs">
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
              <Briefcase className="h-4 w-4" aria-hidden="true" />
            </span>
            <Link
              to="/admin/jobs"
              onClick={() => updateFilters({ clearAll: true })}
              className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <Badge variant="neutral">{jobsPage.totalElements} Jobs</Badge>
            </Link>
            {statusFilter ? <Badge variant="information">Status: {statusFilter}</Badge> : null}
            {employmentTypeFilter ? (
              <Badge variant="neutral">{formatEmploymentType(employmentTypeFilter)}</Badge>
            ) : null}
            {companyIdFilter ? (
              <button
                type="button"
                onClick={() => updateFilters({ companyId: '' })}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]"
              >
                <span>Company #{companyIdFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
            {recruiterIdFilter ? (
              <button
                type="button"
                onClick={() => updateFilters({ recruiterId: '' })}
                className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]"
              >
                <span>Recruiter #{recruiterIdFilter}</span>
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            {heading}
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Inspect all platform job listings across active, closed, and draft statuses. Click any row for job details or application counts.
          </p>
        </div>

        <Button
          variant="primary"
          size="sm"
          loading={exporting}
          disabled={exporting || jobsPage.totalElements === 0}
          onClick={handleExportCsv}
        >
          <Download className="h-4 w-4" aria-hidden="true" />
          <span>Export CSV</span>
        </Button>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Unable to load jobs"
          action={<Button variant="outline" size="sm" onClick={loadJobs}>Retry</Button>}
        >
          {error}
        </Alert>
      ) : null}

      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-12 md:items-end">
          <div className="md:col-span-5">
            <Input
              id="admin-job-search"
              label="Search Jobs"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search title, company, location, skills, or ID..."
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="md:col-span-3">
            <Select
              id="admin-job-employment-type"
              label="Employment Type"
              value={employmentTypeFilter}
              onChange={(e) => updateFilters({ employmentType: e.target.value })}
              className="min-h-[44px]"
            >
              <option value="">All Types</option>
              {EMPLOYMENT_TYPES.filter(Boolean).map((type) => (
                <option key={type} value={type}>
                  {formatEmploymentType(type)}
                </option>
              ))}
            </Select>
          </div>

          <div className="md:col-span-4">
            <Select
              id="admin-job-sort"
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
              <option value="createdAt:desc">Newest Posted</option>
              <option value="createdAt:asc">Oldest Posted</option>
              <option value="applicationCount:desc">Most Applications</option>
              <option value="title:asc">Title (A–Z)</option>
            </Select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-[#E2E8F0] pt-4">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-[#64748B]">Status:</span>
            {STATUS_OPTIONS.map((st) => {
              const active = statusFilter === st;
              return (
                <button
                  key={st || 'ALL'}
                  type="button"
                  aria-pressed={active}
                  onClick={() => updateFilters({ status: st })}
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

          {statusFilter || employmentTypeFilter || companyIdFilter || recruiterIdFilter || appliedSearch ? (
            <Button variant="ghost" size="sm" onClick={() => updateFilters({ clearAll: true })}>
              Clear Filters
            </Button>
          ) : null}
        </div>
      </Card>

      {jobsPage.content.length === 0 ? (
        <EmptyState
          icon={Briefcase}
          title="No job listings found"
          description="No jobs match your current filters."
          actionLabel={statusFilter || employmentTypeFilter || appliedSearch ? 'Clear Filters' : undefined}
          onAction={() => updateFilters({ clearAll: true })}
        />
      ) : (
        <>
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">Role &amp; Salary</th>
                    <th className="px-4 py-3.5">Company</th>
                    <th className="px-4 py-3.5">Location &amp; Exp</th>
                    <th className="px-4 py-3.5">Type</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5 text-right">Applications</th>
                    <th className="px-5 py-3.5 text-right">Posted / Deadline</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {jobsPage.content.map((job) => {
                    const statusMeta = getJobStatusMeta(job.status);
                    const detailUrl = getJobDetailRoute(job.id);
                    return (
                      <tr
                        key={job.id}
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
                            aria-label={`View job ${job.title}`}
                            className="rounded text-left font-semibold text-[#0F172A] hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                          >
                            {job.title}
                          </button>
                          <p className="mt-0.5 text-xs text-[#64748B]">
                            {formatSalaryRange(job.salaryMin, job.salaryMax)}
                          </p>
                        </td>
                        <td className="px-4 py-4 text-xs text-[#0F172A]">
                          {job.companyId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getCompanyDetailRoute(job.companyId));
                              }}
                              className="font-medium text-[#2563EB] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                            >
                              {job.companyName || '—'}
                            </button>
                          ) : (
                            job.companyName || '—'
                          )}
                        </td>
                        <td className="px-4 py-4 text-xs">
                          <p className="text-[#0F172A]">{job.location || '—'}</p>
                          <p className="text-[#64748B]">{job.experience ? `Exp: ${job.experience}` : '—'}</p>
                        </td>
                        <td className="px-4 py-4 text-xs text-[#64748B]">
                          {formatEmploymentType(job.employmentType)}
                        </td>
                        <td className="px-4 py-4">
                          <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                        </td>
                        <td className="px-4 py-4 text-right">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(getApplicationsListRoute({ jobId: job.id }));
                            }}
                            aria-label={`View ${job.applicationCount ?? 0} applications for ${job.title}`}
                            className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-semibold text-[#2563EB] hover:bg-blue-100"
                          >
                            <ClipboardCheck className="h-3 w-3" aria-hidden="true" />
                            <span>{job.applicationCount ?? 0}</span>
                          </button>
                        </td>
                        <td className="whitespace-nowrap px-5 py-4 text-right text-xs text-[#64748B]">
                          <p>{formatShortDate(job.createdAt)}</p>
                          <p className="text-[11px] text-[#94A3B8]">Due {formatShortDate(job.deadline)}</p>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:hidden">
            {jobsPage.content.map((job) => {
              const statusMeta = getJobStatusMeta(job.status);
              return (
                <Card
                  key={job.id}
                  onClick={() => navigate(getJobDetailRoute(job.id))}
                  className="cursor-pointer p-4 transition-colors hover:border-slate-300"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <h2 className="truncate text-base font-semibold text-[#0F172A]">{job.title}</h2>
                      <p className="truncate text-xs text-[#64748B]">{job.companyName || '—'}</p>
                    </div>
                    <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                  </div>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-3 text-xs text-[#64748B]">
                    <span className="inline-flex items-center gap-1">
                      <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>{job.location || '—'}</span>
                    </span>
                    <Badge variant="information">{job.applicationCount ?? 0} apps</Badge>
                  </div>
                </Card>
              );
            })}
          </div>

          <Pagination
            variant="light"
            currentPage={page}
            totalPages={jobsPage.totalPages}
            pageSize={pageSize}
            totalElements={jobsPage.totalElements}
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

export default React.memo(AdminJobs);
