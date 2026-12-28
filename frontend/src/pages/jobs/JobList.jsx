import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { Briefcase, RefreshCw, SlidersHorizontal } from 'lucide-react';
import jobService from '../../services/jobService';
import companyService from '../../services/companyService';
import applicationService from '../../services/applicationService';
import studentProfileService from '../../services/studentProfileService';
import { useAuth } from '../../context/AuthContext';
import SearchBar from '../../components/jobs/SearchBar';
import FilterSidebar from '../../components/jobs/FilterSidebar';
import JobCard from '../../components/jobs/JobCard';
import Pagination from '../../components/jobs/Pagination';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import { extractSectionError } from '../../utils/studentDashboardUtils';

const DEFAULT_FILTERS = {
  employmentType: '',
  workMode: '',
  salaryMin: '',
  salaryMax: '',
  requiredSkills: '',
  companyId: '',
};

const normalizeNumberIfPresent = (v) => {
  if (v === '' || v === null || v === undefined) return undefined;
  const n = Number(v);
  return Number.isFinite(n) ? n : undefined;
};

const JobList = () => {
  const navigate = useNavigate();
  const { role: currentRole } = useAuth();
  const isStudent = currentRole === 'STUDENT';

  // Pagination & Sorting
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sortBy, setSortBy] = useState('createdAt');
  const [direction, setDirection] = useState('desc');

  // Search & Filter draft controls
  const [title, setTitle] = useState('');
  const [location, setLocation] = useState('');
  const [filters, setFilters] = useState(DEFAULT_FILTERS);
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(false);

  // Applied text/numeric criteria (debounced on typing, immediate on submit/reset)
  const [appliedCriteria, setAppliedCriteria] = useState({
    title: '',
    location: '',
    ...DEFAULT_FILTERS,
  });

  // Data state
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [jobsPage, setJobsPage] = useState(null);
  const [companies, setCompanies] = useState([]);
  const [appliedJobIds, setAppliedJobIds] = useState(() => new Set());
  const [applyingJobId, setApplyingJobId] = useState(null);
  const [profileNeedsResume, setProfileNeedsResume] = useState(false);
  const [practiceConfirmJob, setPracticeConfirmJob] = useState(null);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);
  const isFirstCriteriaSyncRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  // Load companies + student's existing applications once on mount
  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const list = await companyService.getAllCompanies();
        if (!cancelled) setCompanies(Array.isArray(list) ? list : []);
      } catch {
        if (!cancelled) setCompanies([]);
      }
    })();

    if (isStudent) {
      (async () => {
        try {
          const [appsRes, profileRes] = await Promise.allSettled([
            applicationService.getMyApplications(),
            studentProfileService.getStudentProfile(),
          ]);
          if (cancelled) return;
          if (appsRes.status === 'fulfilled') {
            const data = appsRes.value;
            const list = Array.isArray(data) ? data : data?.content ?? data?.items ?? [];
            const ids = new Set();
            for (const app of list) {
              const jid = app?.jobId ?? app?.job?.id;
              if (jid != null) ids.add(String(jid));
            }
            setAppliedJobIds(ids);
          }
          if (profileRes.status === 'fulfilled') {
            const p = profileRes.value;
            const missingResume = !String(p?.resumeUrl ?? '').trim();
            setProfileNeedsResume(missingResume);
          }
        } catch {
          // Non-fatal: individual job detail still validates duplicates
        }
      })();
    }

    return () => {
      cancelled = true;
    };
  }, [isStudent]);

  // Debounce text/numeric inputs cleanly while avoiding duplicate fetch on initial mount
  useEffect(() => {
    if (isFirstCriteriaSyncRef.current) {
      isFirstCriteriaSyncRef.current = false;
      return undefined;
    }
    const timer = setTimeout(() => {
      setAppliedCriteria({
        title,
        location,
        ...filters,
      });
    }, 250);
    return () => clearTimeout(timer);
  }, [title, location, filters]);

  const commitCriteriaNow = useCallback(
    (nextTitle = title, nextLocation = location, nextFilters = filters) => {
      setPage(0);
      setAppliedCriteria({
        title: nextTitle,
        location: nextLocation,
        ...nextFilters,
      });
    },
    [title, location, filters]
  );

  const resetSearch = useCallback(() => {
    setTitle('');
    setLocation('');
    commitCriteriaNow('', '', filters);
  }, [commitCriteriaNow, filters]);

  const resetFilters = useCallback(() => {
    setFilters(DEFAULT_FILTERS);
    commitCriteriaNow(title, location, DEFAULT_FILTERS);
  }, [commitCriteriaNow, title, location]);

  const clearAll = useCallback(() => {
    setTitle('');
    setLocation('');
    setFilters(DEFAULT_FILTERS);
    commitCriteriaNow('', '', DEFAULT_FILTERS);
  }, [commitCriteriaNow]);

  const queryParams = useMemo(() => {
    const params = {
      page,
      size,
      sortBy,
      direction,
    };

    if (appliedCriteria.title?.trim()) params.title = appliedCriteria.title.trim();
    if (appliedCriteria.location?.trim()) params.location = appliedCriteria.location.trim();
    if (appliedCriteria.employmentType) params.employmentType = appliedCriteria.employmentType;
    if (appliedCriteria.workMode) params.workMode = appliedCriteria.workMode;

    const salaryMin = normalizeNumberIfPresent(appliedCriteria.salaryMin);
    const salaryMax = normalizeNumberIfPresent(appliedCriteria.salaryMax);
    if (salaryMin !== undefined) params.salaryMin = salaryMin;
    if (salaryMax !== undefined) params.salaryMax = salaryMax;

    if (appliedCriteria.requiredSkills?.trim()) {
      params.requiredSkills = appliedCriteria.requiredSkills.trim();
    }
    if (appliedCriteria.companyId) params.companyId = appliedCriteria.companyId;

    return params;
  }, [page, size, sortBy, direction, appliedCriteria]);

  const fetchJobs = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');

    try {
      const data = await jobService.getJobs(queryParams);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setJobsPage(data ?? null);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load jobs'));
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

  const handleViewDetails = useCallback(
    (jobId) => {
      if (!jobId) return;
      navigate(`/jobs/${jobId}`);
    },
    [navigate]
  );

  const submitApplication = useCallback(
    async (jobId) => {
      if (!isStudent || !jobId || applyingJobId) return;
      setApplyingJobId(jobId);
      try {
        const created = await applicationService.applyToJob(jobId);
        if (!mountedRef.current) return;
        setAppliedJobIds((prev) => {
          const next = new Set(prev);
          next.add(String(jobId));
          return next;
        });
        setPracticeConfirmJob(null);
        toast.success(
          created?.practiceApplication
            ? 'Practice application recorded in My Applications.'
            : 'Application submitted successfully!'
        );
      } catch (e) {
        if (e?.status !== 401) {
          toast.error(extractSectionError(e, 'Failed to apply for this job'));
        }
      } finally {
        if (mountedRef.current) {
          setApplyingJobId(null);
        }
      }
    },
    [isStudent, applyingJobId]
  );

  const handleApply = useCallback(
    (jobId) => {
      if (!isStudent || !jobId || applyingJobId) return;
      const targetJob = (jobsPage?.content ?? []).find((j) => String(j?.id) === String(jobId));
      const isPractice = Boolean(targetJob?.demoData || targetJob?.company?.demoData);
      if (isPractice) {
        setPracticeConfirmJob(targetJob);
        return;
      }
      submitApplication(jobId);
    },
    [isStudent, applyingJobId, jobsPage, submitApplication]
  );

  const jobs = jobsPage?.content ?? [];
  const totalPages = jobsPage?.totalPages ?? 0;
  const totalElements = jobsPage?.totalElements ?? 0;

  const activeFilterCount = useMemo(() => {
    let count = 0;
    if (title.trim()) count += 1;
    if (location.trim()) count += 1;
    for (const val of Object.values(filters)) {
      if (String(val ?? '').trim()) count += 1;
    }
    return count;
  }, [title, location, filters]);

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 md:flex-row md:items-center md:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Briefcase className="h-4 w-4" aria-hidden="true" />
            </span>
            {!loading && !error ? (
              <Badge variant="information">{totalElements} Open Roles</Badge>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Browse Campus Jobs
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Explore active opportunities, filter by role or skills, and apply directly.
          </p>
        </div>

        <div className="flex shrink-0 flex-wrap items-center gap-2.5">
          <Button
            type="button"
            variant="outline"
            onClick={() => setMobileFiltersOpen((prev) => !prev)}
            aria-expanded={mobileFiltersOpen}
            className="min-h-[40px] lg:hidden"
          >
            <SlidersHorizontal className="h-4 w-4" aria-hidden="true" />
            <span>Filters</span>
            {activeFilterCount > 0 ? (
              <Badge variant="information">{activeFilterCount}</Badge>
            ) : null}
          </Button>

          <Button
            type="button"
            variant="outline"
            loading={loading}
            disabled={loading}
            onClick={() => {
              setPage(0);
              fetchJobs();
            }}
            className="min-h-[40px]"
          >
            {!loading ? <RefreshCw className="h-4 w-4" aria-hidden="true" /> : null}
            <span>{loading ? 'Loading...' : 'Refresh'}</span>
          </Button>
        </div>
      </header>

      {/* Main Content + Sidebar Grid */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Sidebar Filters */}
        <aside
          className={`min-w-0 lg:order-2 lg:col-span-4 ${
            mobileFiltersOpen ? 'block' : 'hidden lg:block'
          }`}
        >
          <div className="lg:sticky lg:top-24">
            <FilterSidebar
              filters={filters}
              companies={companies}
              loading={loading}
              onFilterChange={(key, value) => {
                const nextFilters = { ...filters, [key]: value };
                setPage(0);
                setFilters(nextFilters);
                if (key === 'employmentType' || key === 'workMode' || key === 'companyId') {
                  setAppliedCriteria((prev) => ({ ...prev, [key]: value }));
                }
              }}
              onApplyFilters={() => {
                commitCriteriaNow();
                setMobileFiltersOpen(false);
              }}
              onResetFilters={() => {
                resetFilters();
              }}
            />
          </div>
        </aside>

        {/* Search, Sort, Results */}
        <div className="min-w-0 space-y-6 lg:order-1 lg:col-span-8">
          {isStudent && profileNeedsResume ? (
            <Alert variant="info" title="Complete your student profile & resume">
              Upload your PDF resume and complete your academic details in{' '}
              <Link to="/profile/resume" className="font-semibold underline">
                Upload Resume
              </Link>{' '}
              or{' '}
              <Link to="/profile" className="font-semibold underline">
                My Profile
              </Link>{' '}
              before submitting applications.
            </Alert>
          ) : null}

          <Card className="p-5">
            <SearchBar
              title={title}
              location={location}
              loading={loading}
              onTitleChange={(v) => {
                setPage(0);
                setTitle(v ?? '');
              }}
              onLocationChange={(v) => {
                setPage(0);
                setLocation(v ?? '');
              }}
              onSearch={() => commitCriteriaNow()}
              onReset={resetSearch}
            />

            {/* Sorting Controls */}
            <div className="mt-4 grid grid-cols-1 gap-3 border-t border-[#E2E8F0] pt-4 sm:grid-cols-2">
              <Select
                id="jobs-sort-by"
                label="Sort By"
                value={sortBy}
                onChange={(e) => {
                  setPage(0);
                  setSortBy(e?.target?.value ?? 'createdAt');
                }}
                aria-label="Sort by"
                disabled={loading}
              >
                <option value="createdAt">Posting Date</option>
                <option value="deadline">Application Deadline</option>
                <option value="salaryMin">Minimum Salary</option>
                <option value="salaryMax">Maximum Salary</option>
                <option value="title">Job Title</option>
              </Select>

              <Select
                id="jobs-sort-direction"
                label="Sort Direction"
                value={direction}
                onChange={(e) => {
                  setPage(0);
                  setDirection(e?.target?.value ?? 'desc');
                }}
                aria-label="Sort direction"
                disabled={loading}
              >
                <option value="desc">Descending</option>
                <option value="asc">Ascending</option>
              </Select>
            </div>
          </Card>

          {error ? (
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
          ) : loading ? (
            <div
              className="grid grid-cols-1 gap-4 md:grid-cols-2"
              role="status"
              aria-label="Loading jobs"
            >
              {[1, 2, 3, 4].map((idx) => (
                <Skeleton key={idx} className="h-64 w-full rounded-[12px]" />
              ))}
            </div>
          ) : jobs.length === 0 ? (
            <EmptyState
              icon={Briefcase}
              title="No jobs found"
              description="Try adjusting your search keywords or clearing active filters."
              actionLabel={activeFilterCount > 0 ? 'Clear Filters' : undefined}
              onAction={activeFilterCount > 0 ? clearAll : undefined}
            />
          ) : (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <p className="text-sm text-[#64748B]">
                  Showing <span className="font-semibold text-[#0F172A]">{jobs.length}</span> of{' '}
                  <span className="font-semibold text-[#0F172A]">{totalElements}</span> jobs
                </p>

                {activeFilterCount > 0 ? (
                  <button
                    type="button"
                    onClick={clearAll}
                    className="text-xs font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
                  >
                    Clear all filters ({activeFilterCount})
                  </button>
                ) : null}
              </div>

              <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                {jobs.map((job) => {
                  const jid = job?.id;
                  const isApplied = jid != null && appliedJobIds.has(String(jid));
                  const isApplyingThis =
                    applyingJobId != null && String(applyingJobId) === String(jid);

                  return (
                    <JobCard
                      key={jid ?? job?.title}
                      job={job}
                      loading={loading}
                      applying={isApplyingThis}
                      isStudent={isStudent}
                      isApplied={isApplied}
                      onViewDetails={handleViewDetails}
                      onApply={handleApply}
                    />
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
            </div>
          )}
        </div>
      </div>

      {practiceConfirmJob ? (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="practice-apply-title"
        >
          <Card className="w-full max-w-md p-6 shadow-xl">
            <h2 id="practice-apply-title" className="text-lg font-semibold text-[#0F172A]">
              Submit Practice Application?
            </h2>
            <p className="mt-2 rounded-[8px] border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-semibold text-amber-900">
              Practice listing — not an actual vacancy
            </p>
            <p className="mt-3 text-sm leading-6 text-[#64748B]">
              You are applying to{' '}
              <span className="font-semibold text-[#0F172A]">{practiceConfirmJob.title}</span> at{' '}
              <span className="font-semibold text-[#0F172A]">
                {practiceConfirmJob?.company?.name ?? 'Fictional Employer'}
              </span>
              . This is a fictional demonstration listing for practice tracking in My Applications; no real company or recruiter will be contacted.
            </p>
            <div className="mt-6 flex flex-col-reverse gap-2.5 sm:flex-row sm:justify-end">
              <Button
                type="button"
                variant="outline"
                onClick={() => setPracticeConfirmJob(null)}
                disabled={Boolean(applyingJobId)}
              >
                Cancel
              </Button>
              <Button
                type="button"
                variant="primary"
                loading={Boolean(applyingJobId)}
                disabled={Boolean(applyingJobId)}
                onClick={() => submitApplication(practiceConfirmJob.id)}
              >
                {applyingJobId ? 'Submitting...' : 'Submit Practice Application'}
              </Button>
            </div>
          </Card>
        </div>
      ) : null}
    </div>
  );
};

export default React.memo(JobList);
