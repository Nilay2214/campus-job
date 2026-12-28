import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Briefcase,
  Building2,
  Calendar,
  FileText,
  PlusCircle,
  Sparkles,
  Users,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import recruiterJobService from '../../services/recruiterJobService';
import recruiterApplicationService from '../../services/recruiterApplicationService';
import companyService from '../../services/companyService';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import Skeleton from '../../components/ui/Skeleton';
import StatCard from '../../components/ui/StatCard';
import RecruiterPipelineCard from '../../components/recruiter/RecruiterPipelineCard';
import RecruiterRecentJobsCard from '../../components/recruiter/RecruiterRecentJobsCard';
import RecruiterRecentApplicationsCard from '../../components/recruiter/RecruiterRecentApplicationsCard';
import {
  CompanyOverviewCard,
  RecruiterQuickActionsCard,
} from '../../components/recruiter/CompanyOverviewCard';
import {
  extractSectionError,
  formatDisplayDate,
  getGreetingByHour,
} from '../../utils/recruiterDashboardUtils';

const RecruiterDashboard = () => {
  const navigate = useNavigate();
  const { user } = useAuth();

  const [jobsState, setJobsState] = useState({
    loading: true,
    error: '',
    jobs: [],
    totalJobs: 0,
    activeJobs: 0,
  });

  const [appsState, setAppsState] = useState({
    loading: true,
    error: '',
    applications: [],
    totalApplications: 0,
    pipeline: { pending: 0, shortlisted: 0, selected: 0, rejected: 0 },
  });

  const [companyState, setCompanyState] = useState({
    loading: true,
    error: '',
    company: null,
  });

  const mountedRef = useRef(true);
  const seqRef = useRef({ jobs: 0, apps: 0, company: 0 });

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const fetchJobsSection = useCallback(async () => {
    const seq = ++seqRef.current.jobs;
    setJobsState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const [recentPage, activePage] = await Promise.all([
        recruiterJobService.getRecruiterJobs({
          page: 0,
          size: 5,
          sortBy: 'createdAt',
          direction: 'desc',
        }),
        recruiterJobService.getRecruiterJobs({
          page: 0,
          size: 1,
          status: 'ACTIVE',
        }),
      ]);

      if (!mountedRef.current || seqRef.current.jobs !== seq) return;
      const content = Array.isArray(recentPage?.content) ? recentPage.content : [];
      const totalJobs =
        typeof recentPage?.totalElements === 'number' ? recentPage.totalElements : content.length;
      const activeJobs =
        typeof activePage?.totalElements === 'number' ? activePage.totalElements : 0;

      setJobsState({
        loading: false,
        error: '',
        jobs: content,
        totalJobs,
        activeJobs,
      });
    } catch (err) {
      if (!mountedRef.current || seqRef.current.jobs !== seq || err?.status === 401) return;
      setJobsState({
        loading: false,
        error: extractSectionError(err, 'Failed to load recruiter jobs.'),
        jobs: [],
        totalJobs: 0,
        activeJobs: 0,
      });
    }
  }, []);

  const fetchApplicationsSection = useCallback(async () => {
    const seq = ++seqRef.current.apps;
    setAppsState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const [recentPage, pendingPage, shortlistedPage, selectedPage, rejectedPage] =
        await Promise.all([
          recruiterApplicationService.getRecruiterApplications({
            page: 0,
            size: 5,
            sortBy: 'appliedAt',
            direction: 'desc',
          }),
          recruiterApplicationService.getRecruiterApplications({
            page: 0,
            size: 1,
            status: 'PENDING',
          }),
          recruiterApplicationService.getRecruiterApplications({
            page: 0,
            size: 1,
            status: 'SHORTLISTED',
          }),
          recruiterApplicationService.getRecruiterApplications({
            page: 0,
            size: 1,
            status: 'SELECTED',
          }),
          recruiterApplicationService.getRecruiterApplications({
            page: 0,
            size: 1,
            status: 'REJECTED',
          }),
        ]);

      if (!mountedRef.current || seqRef.current.apps !== seq) return;
      const content = Array.isArray(recentPage?.content) ? recentPage.content : [];
      const totalApplications =
        typeof recentPage?.totalElements === 'number'
          ? recentPage.totalElements
          : content.length;

      setAppsState({
        loading: false,
        error: '',
        applications: content,
        totalApplications,
        pipeline: {
          pending: pendingPage?.totalElements ?? 0,
          shortlisted: shortlistedPage?.totalElements ?? 0,
          selected: selectedPage?.totalElements ?? 0,
          rejected: rejectedPage?.totalElements ?? 0,
        },
      });
    } catch (err) {
      if (!mountedRef.current || seqRef.current.apps !== seq || err?.status === 401) return;
      setAppsState({
        loading: false,
        error: extractSectionError(err, 'Failed to load recruiter applications.'),
        applications: [],
        totalApplications: 0,
        pipeline: { pending: 0, shortlisted: 0, selected: 0, rejected: 0 },
      });
    }
  }, []);

  const fetchCompanySection = useCallback(async () => {
    const seq = ++seqRef.current.company;
    setCompanyState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const data = await companyService.getMyCompanies();
      if (!mountedRef.current || seqRef.current.company !== seq) return;
      const list = Array.isArray(data) ? data : [];
      setCompanyState({
        loading: false,
        error: '',
        company: list[0] ?? null,
      });
    } catch (err) {
      if (!mountedRef.current || seqRef.current.company !== seq || err?.status === 401) return;
      setCompanyState({
        loading: false,
        error: extractSectionError(err, 'Failed to load company profile.'),
        company: null,
      });
    }
  }, []);

  useEffect(() => {
    Promise.allSettled([
      fetchJobsSection(),
      fetchApplicationsSection(),
      fetchCompanySection(),
    ]);
  }, [fetchJobsSection, fetchApplicationsSection, fetchCompanySection]);

  const greeting = useMemo(() => getGreetingByHour(), []);
  const formattedToday = useMemo(() => formatDisplayDate(), []);

  const displayName = useMemo(() => {
    const companyName = String(companyState.company?.name ?? '').trim();
    if (companyName) return companyName;
    const userName = String(user?.fullName ?? '').trim();
    if (userName) return userName;
    const prefix = String(user?.email ?? '').split('@')[0].trim();
    return prefix || 'Recruiter';
  }, [companyState.company, user]);

  const kpiCards = [
    {
      title: 'Total Jobs Posted',
      value: jobsState.error ? '—' : jobsState.totalJobs,
      hint: jobsState.error ? 'Unavailable' : 'All job listings created',
      icon: <Briefcase className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
      loading: jobsState.loading,
      to: '/recruiter/jobs',
    },
    {
      title: 'Active Jobs',
      value: jobsState.error ? '—' : jobsState.activeJobs,
      hint: jobsState.error ? 'Unavailable' : 'Currently accepting applicants',
      icon: <FileText className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-green-200 bg-green-50 text-[#16A34A]',
      loading: jobsState.loading,
      to: '/recruiter/jobs?status=ACTIVE',
    },
    {
      title: 'Total Applications',
      value: appsState.error ? '—' : appsState.totalApplications,
      hint: appsState.error ? 'Unavailable' : 'Submissions across your roles',
      icon: <Users className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-slate-200 bg-slate-100 text-[#172554]',
      loading: appsState.loading,
      to: '/recruiter/applications',
    },
    {
      title: 'Shortlisted',
      value: appsState.error ? '—' : appsState.pipeline.shortlisted,
      hint: appsState.error ? 'Unavailable' : 'Candidates moved forward',
      icon: <Sparkles className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
      loading: appsState.loading,
      to: '/recruiter/applications?status=SHORTLISTED',
    },
  ];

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
            {!companyState.loading && !companyState.error ? (
              <Link
                to="/recruiter/profile"
                aria-label="Open company profile settings"
                className="inline-flex min-h-[44px] items-center rounded-full transition-opacity hover:opacity-85 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] focus-visible:ring-offset-1"
              >
                <Badge variant={companyState.company ? 'success' : 'warning'}>
                  <Building2 className="h-3 w-3" aria-hidden="true" />
                  <span>
                    {companyState.company
                      ? companyState.company.name || 'Company Active'
                      : 'Company Setup Needed'}
                  </span>
                </Badge>
              </Link>
            ) : null}
          </div>

          <h1 className="mt-2 break-words text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            {greeting}, {displayName}
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Manage your campus job openings, review incoming applicants, and track hiring stages.
          </p>
        </div>

        <div className="flex shrink-0 flex-wrap items-center gap-3">
          <Button
            type="button"
            variant="primary"
            onClick={() => navigate('/recruiter/jobs/new')}
            className="min-h-[42px] w-full sm:w-auto"
          >
            <PlusCircle className="h-4 w-4" aria-hidden="true" />
            <span>Post New Job</span>
          </Button>
        </div>
      </header>

      {/* KPI Cards */}
      <section
        aria-label="Recruiter overview statistics"
        className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4"
      >
        {kpiCards.map((card) =>
          card.loading ? (
            <div
              key={card.title}
              className="rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)]"
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex-1 space-y-2">
                  <Skeleton className="h-4 w-28" />
                  <Skeleton className="h-8 w-16" />
                  <Skeleton className="h-3 w-36" />
                </div>
                <Skeleton className="h-10 w-10 rounded-[10px]" />
              </div>
            </div>
          ) : (
            <StatCard
              key={card.title}
              title={card.title}
              value={card.value}
              hint={card.hint}
              icon={card.icon}
              iconClass={card.iconClass}
              to={card.to}
            />
          )
        )}
      </section>

      {/* Main Content Grid */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <div className="min-w-0 space-y-6 lg:col-span-8">
          <RecruiterPipelineCard
            pipeline={appsState.pipeline}
            totalApplications={appsState.totalApplications}
            loading={appsState.loading}
            error={appsState.error}
            onRetry={fetchApplicationsSection}
            onViewApplications={() => navigate('/recruiter/applications')}
            onSelectStage={(stage) => navigate(`/recruiter/applications?status=${stage}`)}
          />

          <RecruiterRecentJobsCard
            jobs={jobsState.jobs}
            loading={jobsState.loading}
            error={jobsState.error}
            onRetry={fetchJobsSection}
            onEditJob={(jobId) => navigate(`/recruiter/jobs/${jobId}/edit`)}
            onViewApplicants={(jobId) => navigate(`/recruiter/jobs/${jobId}/applications`)}
            onPostJob={() => navigate('/recruiter/jobs/new')}
          />

          <RecruiterRecentApplicationsCard
            applications={appsState.applications}
            loading={appsState.loading}
            error={appsState.error}
            onRetry={fetchApplicationsSection}
            onReviewCandidate={(studentId) => navigate(`/recruiter/candidates/${studentId}`)}
          />
        </div>

        <aside className="min-w-0 space-y-6 lg:col-span-4">
          <CompanyOverviewCard
            company={companyState.company}
            loading={companyState.loading}
            error={companyState.error}
            onRetry={fetchCompanySection}
            onManageCompany={() => navigate('/recruiter/profile')}
          />

          <RecruiterQuickActionsCard />
        </aside>
      </div>
    </div>
  );
};

export default React.memo(RecruiterDashboard);
