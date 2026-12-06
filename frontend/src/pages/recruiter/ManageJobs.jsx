import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  Briefcase,
  Calendar,
  Edit3,
  ExternalLink,
  MapPin,
  PlusCircle,
  Search,
  Trash2,
  Users,
} from 'lucide-react';
import { deleteRecruiterJob, getRecruiterJobs } from '../../services/recruiterJobService';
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
} from '../../utils/recruiterDashboardUtils';

const STATUS_OPTIONS = [
  { value: '', label: 'All Statuses' },
  { value: 'ACTIVE', label: 'Active' },
  { value: 'CLOSED', label: 'Closed' },
  { value: 'DRAFT', label: 'Draft' },
];

const SORT_OPTIONS = [
  { value: 'createdAt', label: 'Newest' },
  { value: 'deadline', label: 'Deadline' },
  { value: 'salaryMin', label: 'Salary' },
  { value: 'title', label: 'Title' },
];

const VALID_JOB_STATUSES = ['ACTIVE', 'CLOSED', 'DRAFT'];

const ManageJobs = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [jobsPage, setJobsPage] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sortBy, setSortBy] = useState('createdAt');
  const [direction, setDirection] = useState('desc');
  const [searchTitle, setSearchTitle] = useState('');
  const [appliedTitle, setAppliedTitle] = useState('');

  const status = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_JOB_STATUSES.includes(raw) ? raw : '';
  }, [searchParams]);

  useEffect(() => {
    setPage(0);
  }, [status]);

  const handleStatusChange = useCallback(
    (nextStatus) => {
      const normalized = String(nextStatus ?? '').trim().toUpperCase();
      const next = new URLSearchParams(searchParams);
      if (VALID_JOB_STATUSES.includes(normalized)) {
        next.set('status', normalized);
      } else {
        next.delete('status');
      }
      setSearchParams(next);
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const queryParams = useMemo(() => {
    const params = { page, size, sortBy, direction };
    if (status) params.status = status;
    if (appliedTitle.trim()) params.title = appliedTitle.trim();
    return params;
  }, [page, size, sortBy, direction, status, appliedTitle]);

  const fetchJobs = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const res = await getRecruiterJobs(queryParams);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setJobsPage(res ?? null);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      const msg = extractSectionError(e, 'Failed to load jobs');
      setError(msg);
      setJobsPage(null);
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [queryParams]);

  useEffect(() => {
    fetchJobs();
  }, [fetchJobs]);

  const jobs = jobsPage?.content ?? [];
  const totalPages = jobsPage?.totalPages ?? 0;
  const totalElements = jobsPage?.totalElements ?? 0;

  const applySearch = () => {
    setPage(0);
    setAppliedTitle(searchTitle);
  };

  const onDelete = async (jobId) => {
    if (!jobId || deletingId) return;
    const confirmed = window.confirm('Are you sure you want to delete this job?');
    if (!confirmed) return;

    setDeletingId(jobId);
    setError('');
    try {
      await deleteRecruiterJob(jobId);
      if (!mountedRef.current) return;
      toast.success('Job deleted successfully');
      await fetchJobs();
    } catch (e) {
      if (e?.status !== 401) {
        const msg = extractSectionError(e, 'Failed to delete job');
        toast.error(msg);
      }
    } finally {
      if (mountedRef.current) {
        setDeletingId(null);
      }
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 md:flex-row md:items-center md:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Briefcase className="h-4 w-4" aria-hidden="true" />
            </span>
            {!loading && !error ? <Badge variant="neutral">{totalElements} Jobs</Badge> : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Manage Jobs
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Search, filter, update, and track applicants across your posted jobs.
          </p>
        </div>

        <Button
          type="button"
          variant="primary"
          onClick={() => navigate('/recruiter/jobs/new')}
          className="min-h-[42px] w-full shrink-0 md:w-auto"
        >
          <PlusCircle className="h-4 w-4" aria-hidden="true" />
          <span>Post New Job</span>
        </Button>
      </header>

      {/* Filters & Search */}
      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-12 md:items-end">
          <div className="md:col-span-5">
            <Input
              id="searchTitle"
              label="Search by Job Title"
              value={searchTitle}
              onChange={(e) => setSearchTitle(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') applySearch();
              }}
              aria-label="Search job title"
              placeholder="e.g., Software Engineer"
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="md:col-span-3">
            <Select
              id="status"
              label="Status"
              value={status}
              onChange={(e) => handleStatusChange(e.target.value)}
              aria-label="Filter status"
              className="min-h-[44px]"
            >
              {STATUS_OPTIONS.map((o) => (
                <option key={o.value} value={o.value}>
                  {o.label}
                </option>
              ))}
            </Select>
          </div>

          <div className="md:col-span-2">
            <Select
              id="sortBy"
              label="Sort By"
              value={sortBy}
              onChange={(e) => {
                const next = e.target.value;
                setSortBy(next);
                setDirection(next === 'title' ? 'asc' : 'desc');
                setPage(0);
              }}
              aria-label="Sort by"
              className="min-h-[44px]"
            >
              {SORT_OPTIONS.map((o) => (
                <option key={o.value} value={o.value}>
                  {o.label}
                </option>
              ))}
            </Select>
          </div>

          <div className="md:col-span-2">
            <Button
              type="button"
              variant="primary"
              onClick={applySearch}
              disabled={loading}
              aria-label="Apply search"
              className="min-h-[44px] w-full"
            >
              <Search className="h-4 w-4" aria-hidden="true" />
              <span>Search</span>
            </Button>
          </div>
        </div>
      </Card>

      {/* Content */}
      {loading ? (
        <div className="space-y-3" role="status" aria-label="Loading recruiter jobs">
          {[1, 2, 3, 4].map((idx) => (
            <Skeleton key={idx} className="h-24 w-full rounded-[12px]" />
          ))}
        </div>
      ) : error ? (
        <Alert
          variant="danger"
          title="Error loading jobs"
          action={
            <Button variant="outline" size="sm" onClick={fetchJobs}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      ) : jobs.length === 0 ? (
        (() => {
          const hasFilters = Boolean(status || appliedTitle.trim());
          return (
            <EmptyState
              icon={Briefcase}
              title={hasFilters ? 'No Matching Jobs' : 'No Jobs Posted'}
              description={
                hasFilters
                  ? 'No jobs match your current search or status filter.'
                  : 'Create your first job posting to start receiving student applications.'
              }
              actionLabel={hasFilters ? 'Clear Filters' : 'Post New Job'}
              onAction={() => {
                if (hasFilters) {
                  setSearchTitle('');
                  setAppliedTitle('');
                  handleStatusChange('');
                  setPage(0);
                } else {
                  navigate('/recruiter/jobs/new');
                }
              }}
            />
          );
        })()
      ) : (
        <>
          {/* Desktop Table */}
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">Job Title</th>
                    <th className="px-4 py-3.5">Location</th>
                    <th className="px-4 py-3.5">Type &amp; Mode</th>
                    <th className="px-4 py-3.5">Salary</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5">Created</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {jobs.map((job) => {
                    const jobId = job?.id ?? job?.jobId;
                    const statusMeta = getJobStatusMeta(job?.status);
                    const salaryText =
                      formatSalaryRange(job?.salaryMin, job?.salaryMax) || 'Not disclosed';
                    const isActiveJob =
                      String(job?.status ?? 'ACTIVE').trim().toUpperCase() === 'ACTIVE';
                    const isDeletingThis =
                      deletingId != null && String(deletingId) === String(jobId);

                    return (
                      <tr key={jobId ?? job?.title} className="hover:bg-[#F8FAFC]">
                        <td className="px-5 py-4">
                          <p className="font-semibold text-[#0F172A]">{job?.title ?? '—'}</p>
                          <p className="mt-0.5 text-xs text-[#64748B]">
                            {job?.company?.name ?? job?.companyName ?? 'Company'}
                            {job?.experience ? ` · Exp: ${job.experience}` : ''}
                          </p>
                        </td>
                        <td className="px-4 py-4 text-xs font-medium text-[#0F172A]">
                          {job?.location ?? '—'}
                        </td>
                        <td className="px-4 py-4">
                          <div className="flex flex-wrap gap-1.5">
                            {job?.employmentType ? (
                              <Badge variant="information">{job.employmentType}</Badge>
                            ) : null}
                            {job?.workMode ? (
                              <Badge variant="neutral">{job.workMode}</Badge>
                            ) : null}
                          </div>
                        </td>
                        <td className="whitespace-nowrap px-4 py-4 text-xs font-semibold text-[#172554]">
                          {salaryText}
                        </td>
                        <td className="whitespace-nowrap px-4 py-4">
                          <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                        </td>
                        <td className="whitespace-nowrap px-4 py-4 text-xs text-[#64748B]">
                          {formatShortDate(job?.createdAt ?? job?.postedAt)}
                        </td>
                        <td className="whitespace-nowrap px-5 py-4 text-right">
                          <div className="inline-flex items-center gap-1.5">
                            {isActiveJob ? (
                              <Button
                                type="button"
                                variant="outline"
                                size="sm"
                                disabled={!jobId}
                                onClick={() => navigate(`/jobs/${jobId}`)}
                                aria-label="View"
                              >
                                <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                                <span>View</span>
                              </Button>
                            ) : null}

                            <Button
                              type="button"
                              variant="outline"
                              size="sm"
                              disabled={!jobId}
                              onClick={() => navigate(`/recruiter/jobs/${jobId}/edit`)}
                              aria-label="Edit"
                            >
                              <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
                              <span>Edit</span>
                            </Button>

                            <Button
                              type="button"
                              variant="secondary"
                              size="sm"
                              disabled={!jobId}
                              onClick={() => navigate(`/recruiter/jobs/${jobId}/applications`)}
                              aria-label="Applicants"
                            >
                              <Users className="h-3.5 w-3.5" aria-hidden="true" />
                              <span>Applicants</span>
                            </Button>

                            <Button
                              type="button"
                              variant="danger"
                              size="sm"
                              loading={isDeletingThis}
                              disabled={!jobId || Boolean(deletingId)}
                              onClick={() => onDelete(jobId)}
                              aria-label="Delete"
                            >
                              {!isDeletingThis ? (
                                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                              ) : null}
                              <span>Delete</span>
                            </Button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Mobile & Tablet Card Grid */}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:hidden">
            {jobs.map((job) => {
              const jobId = job?.id ?? job?.jobId;
              const statusMeta = getJobStatusMeta(job?.status);
              const salaryText = formatSalaryRange(job?.salaryMin, job?.salaryMax) || 'Not disclosed';
              const isActiveJob =
                String(job?.status ?? 'ACTIVE').trim().toUpperCase() === 'ACTIVE';
              const isDeletingThis = deletingId != null && String(deletingId) === String(jobId);

              return (
                <Card key={jobId ?? job?.title} className="flex flex-col justify-between p-5">
                  <div>
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <h2 className="truncate text-base font-semibold text-[#0F172A]">
                          {job?.title ?? '—'}
                        </h2>
                        <p className="mt-0.5 truncate text-xs text-[#64748B]">
                          {job?.company?.name ?? job?.companyName ?? 'Company'}
                        </p>
                      </div>
                      <Badge variant={statusMeta.variant} className="shrink-0">
                        {statusMeta.label}
                      </Badge>
                    </div>

                    <div className="mt-3 flex flex-wrap gap-1.5">
                      {job?.employmentType ? (
                        <Badge variant="information">{job.employmentType}</Badge>
                      ) : null}
                      {job?.workMode ? <Badge variant="neutral">{job.workMode}</Badge> : null}
                    </div>

                    <div className="mt-3 grid grid-cols-2 gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3 text-xs text-[#64748B]">
                      <span className="flex items-center gap-1 truncate text-[#0F172A]">
                        <MapPin className="h-3.5 w-3.5 shrink-0 text-[#64748B]" aria-hidden="true" />
                        <span className="truncate">{job?.location ?? '—'}</span>
                      </span>
                      <span className="truncate font-semibold text-[#172554]">{salaryText}</span>
                      <span className="flex items-center gap-1 truncate">
                        <Calendar className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                        <span>{formatShortDate(job?.createdAt ?? job?.postedAt)}</span>
                      </span>
                      <span className="truncate">Exp: {job?.experience || '—'}</span>
                    </div>
                  </div>

                  <div className="mt-4 flex flex-wrap gap-2 border-t border-[#E2E8F0] pt-4">
                    {isActiveJob ? (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={!jobId}
                        onClick={() => navigate(`/jobs/${jobId}`)}
                      >
                        View
                      </Button>
                    ) : null}
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={!jobId}
                      onClick={() => navigate(`/recruiter/jobs/${jobId}/edit`)}
                    >
                      Edit
                    </Button>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      disabled={!jobId}
                      onClick={() => navigate(`/recruiter/jobs/${jobId}/applications`)}
                      className="flex-1"
                    >
                      Applicants
                    </Button>
                    <Button
                      type="button"
                      variant="danger"
                      size="sm"
                      loading={isDeletingThis}
                      disabled={!jobId || Boolean(deletingId)}
                      onClick={() => onDelete(jobId)}
                    >
                      Delete
                    </Button>
                  </div>
                </Card>
              );
            })}
          </div>

          <Pagination
            variant="light"
            currentPage={page}
            totalPages={totalPages}
            pageSize={size}
            totalElements={totalElements}
            loading={loading}
            onPageChange={(nextPage) => setPage(nextPage)}
            onPageSizeChange={(nextSize) => {
              setPage(0);
              setSize(nextSize);
            }}
          />
        </>
      )}
    </div>
  );
};

export default React.memo(ManageJobs);
