import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  Award,
  Briefcase,
  Calendar,
  FileCheck2,
  Send,
  Sparkles,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import jobService from '../../services/jobService';
import applicationService from '../../services/applicationService';
import studentProfileService from '../../services/studentProfileService';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import Skeleton from '../../components/ui/Skeleton';
import StatCard from '../../components/ui/StatCard';
import ApplicationProgressCard from '../../components/dashboard/ApplicationProgressCard';
import LatestOpportunitiesCard from '../../components/dashboard/LatestOpportunitiesCard';
import RecentApplicationsCard from '../../components/dashboard/RecentApplicationsCard';
import QuickActionsCard from '../../components/dashboard/QuickActionsCard';
import ProfileCompletionCard from '../../components/profile/ProfileCompletionCard';
import {
  computeApplicationMetrics,
  computeProfileCompletion,
  extractSectionError,
  formatDisplayDate,
  getGreetingByHour,
} from '../../utils/studentDashboardUtils';

const LATEST_JOBS_PARAMS = {
  page: 0,
  size: 5,
  sortBy: 'createdAt',
  direction: 'desc',
};

const StudentDashboard = () => {
  const navigate = useNavigate();
  const { user } = useAuth();

  // Section states tracked independently so one section failure doesn't blank out others.
  const [jobsState, setJobsState] = useState({
    loading: true,
    error: '',
    jobs: [],
    totalElements: null,
  });
  const [appsState, setAppsState] = useState({
    loading: true,
    error: '',
    applications: [],
  });
  const [profileState, setProfileState] = useState({
    loading: true,
    error: '',
    profile: null,
  });
  const [applyingJobId, setApplyingJobId] = useState(null);

  const mountedRef = useRef(true);
  const requestSeqRef = useRef({ jobs: 0, apps: 0, profile: 0 });

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const fetchJobsSection = useCallback(async () => {
    const seq = ++requestSeqRef.current.jobs;
    setJobsState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const pageData = await jobService.getJobs(LATEST_JOBS_PARAMS);
      if (!mountedRef.current || requestSeqRef.current.jobs !== seq) return;
      const content = Array.isArray(pageData?.content) ? pageData.content : [];
      const totalElements =
        typeof pageData?.totalElements === 'number' ? pageData.totalElements : content.length;
      setJobsState({
        loading: false,
        error: '',
        jobs: content,
        totalElements,
      });
    } catch (err) {
      if (!mountedRef.current || requestSeqRef.current.jobs !== seq || err?.status === 401) return;
      setJobsState({
        loading: false,
        error: extractSectionError(err, 'Failed to load latest job opportunities.'),
        jobs: [],
        totalElements: null,
      });
    }
  }, []);

  const fetchApplicationsSection = useCallback(async () => {
    const seq = ++requestSeqRef.current.apps;
    setAppsState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const data = await applicationService.getMyApplications();
      if (!mountedRef.current || requestSeqRef.current.apps !== seq) return;
      const list = Array.isArray(data) ? data : data?.content ?? data?.items ?? [];
      setAppsState({
        loading: false,
        error: '',
        applications: list,
      });
    } catch (err) {
      if (!mountedRef.current || requestSeqRef.current.apps !== seq || err?.status === 401) return;
      setAppsState({
        loading: false,
        error: extractSectionError(err, 'Failed to load your applications.'),
        applications: [],
      });
    }
  }, []);

  const fetchProfileSection = useCallback(async () => {
    const seq = ++requestSeqRef.current.profile;
    setProfileState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const profile = await studentProfileService.getStudentProfile();
      if (!mountedRef.current || requestSeqRef.current.profile !== seq) return;
      setProfileState({
        loading: false,
        error: '',
        profile: profile ?? {},
      });
    } catch (err) {
      if (!mountedRef.current || requestSeqRef.current.profile !== seq || err?.status === 401) return;
      setProfileState({
        loading: false,
        error: extractSectionError(err, 'Failed to load student profile.'),
        profile: null,
      });
    }
  }, []);

  useEffect(() => {
    Promise.allSettled([
      fetchJobsSection(),
      fetchApplicationsSection(),
      fetchProfileSection(),
    ]);
  }, [fetchJobsSection, fetchApplicationsSection, fetchProfileSection]);

  const handleApplyToJob = useCallback(
    async (jobId) => {
      if (!jobId || applyingJobId) return;
      setApplyingJobId(jobId);
      try {
        await applicationService.applyToJob(jobId);
        toast.success('Application submitted successfully!');
        await fetchApplicationsSection();
      } catch (err) {
        if (err?.status !== 401) {
          toast.error(extractSectionError(err, 'Could not submit application. Please try again.'));
        }
      } finally {
        if (mountedRef.current) {
          setApplyingJobId(null);
        }
      }
    },
    [applyingJobId, fetchApplicationsSection]
  );

  const appMetrics = useMemo(
    () => computeApplicationMetrics(appsState.applications),
    [appsState.applications]
  );

  const profileCompletion = useMemo(
    () => computeProfileCompletion(profileState.profile),
    [profileState.profile]
  );

  const studentName = useMemo(() => {
    const fromProfile = String(profileState.profile?.fullName ?? '').trim();
    if (fromProfile) return fromProfile;
    const fromUser = String(user?.fullName ?? '').trim();
    if (fromUser) return fromUser;
    const emailPrefix = String(profileState.profile?.email ?? user?.email ?? '')
      .split('@')[0]
      .trim();
    return emailPrefix || 'Student';
  }, [profileState.profile, user]);

  const greeting = useMemo(() => getGreetingByHour(), []);
  const formattedToday = useMemo(() => formatDisplayDate(), []);

  const kpiCards = [
    {
      title: 'Available Jobs',
      value: jobsState.error ? '—' : jobsState.totalElements ?? 0,
      hint: jobsState.error ? 'Unavailable' : 'Active campus openings',
      icon: <Briefcase className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'text-[#2563EB] bg-[#EFF6FF] border-blue-100',
      loading: jobsState.loading,
      to: '/jobs',
    },
    {
      title: 'Applied Jobs',
      value: appsState.error ? '—' : appMetrics.total,
      hint: appsState.error ? 'Unavailable' : 'Total applications submitted',
      icon: <Send className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'text-[#172554] bg-slate-100 border-slate-200',
      loading: appsState.loading,
      to: '/applications',
    },
    {
      title: 'Shortlisted',
      value: appsState.error ? '—' : appMetrics.shortlisted,
      hint: appsState.error ? 'Unavailable' : 'Advanced to screening',
      icon: <Sparkles className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'text-[#2563EB] bg-[#EFF6FF] border-blue-100',
      loading: appsState.loading,
      to: '/applications?status=SHORTLISTED',
    },
    {
      title: 'Selected',
      value: appsState.error ? '—' : appMetrics.selected,
      hint: appsState.error ? 'Unavailable' : 'Offers & final selections',
      icon: <Award className="h-5 w-5" aria-hidden="true" />,
      iconClass: 'text-[#16A34A] bg-green-50 border-green-200',
      loading: appsState.loading,
      to: '/applications?status=SELECTED',
    },
  ];

  return (
    <div className="space-y-6">
      {/* Section A: Dashboard Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 lg:flex-row lg:items-center lg:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2.5 text-xs text-[#64748B]">
            <span className="inline-flex items-center gap-1.5">
              <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{formattedToday}</span>
            </span>
            {!profileState.loading && !profileState.error ? (
              <Link
                to="/profile"
                aria-label={`Profile ${profileCompletion.percentage}% complete, open profile settings`}
                className="inline-flex min-h-[44px] items-center rounded-full transition-opacity hover:opacity-85 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] focus-visible:ring-offset-1"
              >
                <Badge variant={profileCompletion.percentage >= 100 ? 'success' : 'information'}>
                  <FileCheck2 className="h-3 w-3" aria-hidden="true" />
                  <span>Profile {profileCompletion.percentage}% complete</span>
                </Badge>
              </Link>
            ) : null}
          </div>

          <h1 className="mt-2 break-words text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            {greeting}, {studentName}
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Here is an overview of your career journey and applications.
          </p>
        </div>

        <div className="flex shrink-0 flex-wrap items-center gap-3">
          <Button
            type="button"
            variant="primary"
            onClick={() => navigate('/jobs')}
            className="min-h-[42px] w-full sm:w-auto"
          >
            <Briefcase className="h-4 w-4" aria-hidden="true" />
            <span>Explore Jobs</span>
          </Button>
        </div>
      </header>

      {/* Section B: Overview Statistics */}
      <section aria-label="Overview statistics" className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {kpiCards.map((card) =>
          card.loading ? (
            <div
              key={card.title}
              className="rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)]"
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex-1 space-y-2">
                  <Skeleton className="h-4 w-24" />
                  <Skeleton className="h-8 w-16" />
                  <Skeleton className="h-3 w-32" />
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
        {/* Left / Primary Column */}
        <div className="min-w-0 space-y-6 lg:col-span-8">
          {/* Section C: Application Progress */}
          <ApplicationProgressCard
            metrics={appMetrics}
            loading={appsState.loading}
            error={appsState.error}
            onRetry={fetchApplicationsSection}
            onBrowseJobs={() => navigate('/jobs')}
            onSelectStatus={(status) => navigate(`/applications?status=${status}`)}
          />

          {/* Section D: Latest Job Opportunities */}
          <LatestOpportunitiesCard
            jobs={jobsState.jobs}
            appliedJobIds={appMetrics.appliedJobIds}
            applyingJobId={applyingJobId}
            loading={jobsState.loading}
            error={jobsState.error}
            onRetry={fetchJobsSection}
            onViewJob={(jobId) => navigate(`/jobs/${jobId}`)}
            onApplyJob={handleApplyToJob}
          />

          {/* Section E: My Recent Applications */}
          <RecentApplicationsCard
            applications={appsState.applications}
            loading={appsState.loading}
            error={appsState.error}
            onRetry={fetchApplicationsSection}
            onViewJob={(jobId) => navigate(`/jobs/${jobId}`)}
            onBrowseJobs={() => navigate('/jobs')}
          />
        </div>

        {/* Right / Secondary Column */}
        <aside className="min-w-0 space-y-6 lg:col-span-4">
          {/* Section F: Student Profile Completion */}
          <ProfileCompletionCard
            profile={profileState.profile}
            loading={profileState.loading}
            error={profileState.error}
            onRetry={fetchProfileSection}
            onEditProfile={() => navigate('/profile')}
            onUploadResume={() => navigate('/profile/resume')}
          />

          {/* Section G: Quick Actions */}
          <QuickActionsCard />
        </aside>
      </div>
    </div>
  );
};

export default React.memo(StudentDashboard);
