import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  ArrowLeft,
  Briefcase,
  Building2,
  Calendar,
  CheckCircle2,
  ExternalLink,
  Globe,
  MapPin,
  Send,
} from 'lucide-react';
import jobService from '../../services/jobService';
import applicationService, { applyToJob } from '../../services/applicationService';
import studentProfileService from '../../services/studentProfileService';
import { useAuth } from '../../context/AuthContext';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatSalaryRange,
  formatShortDate,
  parseSkillsList,
} from '../../utils/studentDashboardUtils';

const isSafeExternalUrl = (value) => {
  if (!value) return false;
  try {
    const parsed = new URL(String(value).trim());
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
};

const getCompanyInitials = (name) => {
  const safe = String(name ?? '').trim();
  if (!safe) return 'CO';
  return safe
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0])
    .join('')
    .toUpperCase();
};

const JobDetails = () => {
  const navigate = useNavigate();
  const { jobId } = useParams();
  const { role: currentRole } = useAuth();
  const isStudent = currentRole === 'STUDENT';

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [job, setJob] = useState(null);
  const [applying, setApplying] = useState(false);
  const [applied, setApplied] = useState(false);
  const [profileNeedsResume, setProfileNeedsResume] = useState(false);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const fetchJob = useCallback(async () => {
    if (!jobId) return;
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');

    try {
      const [jobResult, appsResult, profileResult] = await Promise.allSettled([
        jobService.getJobById(jobId),
        isStudent ? applicationService.getMyApplications() : Promise.resolve([]),
        isStudent ? studentProfileService.getStudentProfile() : Promise.resolve(null),
      ]);

      if (!mountedRef.current || seqRef.current !== seq) return;

      if (jobResult.status === 'rejected') {
        const err = jobResult.reason;
        if (err?.status === 401) return;
        setError(extractSectionError(err, 'Failed to load job details'));
        setJob(null);
        return;
      }

      const loadedJob = jobResult.value ?? null;
      setJob(loadedJob);

      if (appsResult.status === 'fulfilled' && loadedJob?.id != null) {
        const list = Array.isArray(appsResult.value)
          ? appsResult.value
          : appsResult.value?.content ?? appsResult.value?.items ?? [];
        const hasApplied = list.some(
          (app) => String(app?.jobId ?? app?.job?.id ?? '') === String(loadedJob.id)
        );
        setApplied(hasApplied);
      }

      if (profileResult.status === 'fulfilled' && profileResult.value) {
        setProfileNeedsResume(!String(profileResult.value?.resumeUrl ?? '').trim());
      }
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [jobId, isStudent]);

  useEffect(() => {
    fetchJob();
  }, [fetchJob]);

  const status = String(job?.status ?? '').trim().toUpperCase() || 'ACTIVE';
  const isActive = status === 'ACTIVE';
  const isPractice = Boolean(job?.demoData || job?.company?.demoData);
  const requiredSkills = useMemo(() => parseSkillsList(job?.requiredSkills), [job?.requiredSkills]);
  const salaryText = formatSalaryRange(job?.salaryMin, job?.salaryMax) || 'Not disclosed';
  const companyName = job?.company?.name ?? 'Company';
  const safeWebsite = isSafeExternalUrl(job?.company?.website) ? job.company.website.trim() : null;

  const canApply = isStudent;
  const applyDisabled = !isActive || loading || applying || applied || !canApply;

  const applyButtonText = useMemo(() => {
    if (!isActive) return 'Applications Closed';
    if (applied) return 'Applied Successfully';
    if (applying) return 'Applying...';
    return 'Apply Now';
  }, [isActive, applied, applying]);

  const onApply = async () => {
    if (applyDisabled || !job?.id) return;
    setApplying(true);
    try {
      const created = await applyToJob(job.id);
      if (!mountedRef.current) return;
      toast.success(
        created?.practiceApplication || isPractice
          ? 'Practice application recorded in My Applications'
          : 'Applied successfully'
      );
      setApplied(true);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to apply for this job'));
      }
    } finally {
      if (mountedRef.current) {
        setApplying(false);
      }
    }
  };

  return (
    <div className="space-y-6">
      {/* Top Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => (window.history.length > 1 ? navigate(-1) : navigate('/jobs'))}
          aria-label="Back"
          className="min-h-[38px]"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back</span>
        </Button>

        <Link
          to="/jobs"
          className="text-sm font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
        >
          Browse All Jobs
        </Link>
      </div>

      {loading ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12" role="status" aria-label="Loading job details">
          <h1 className="sr-only">Job Details</h1>
          <div className="lg:col-span-8 space-y-6">
            <Skeleton className="h-80 w-full rounded-[12px]" />
          </div>
          <div className="lg:col-span-4">
            <Skeleton className="h-48 w-full rounded-[12px]" />
          </div>
        </div>
      ) : error ? (
        <>
          <h1 className="sr-only">Job Details</h1>
          <Alert
            variant="danger"
            title="Error loading job"
            action={
              <Button variant="outline" size="sm" onClick={fetchJob}>
                Retry
              </Button>
            }
          >
            {error}
          </Alert>
        </>
      ) : job ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          {/* Main Job Details */}
          <div className="min-w-0 space-y-6 lg:col-span-8">
            <Card className="p-5 sm:p-6">
              <div className="flex items-start gap-4">
                <div className="grid h-14 w-14 shrink-0 place-items-center rounded-[12px] border border-blue-100 bg-[#EFF6FF] text-sm font-bold text-[#2563EB]">
                  {getCompanyInitials(companyName)}
                </div>

                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2 text-sm font-medium text-[#64748B]">
                    <Building2 className="h-4 w-4 shrink-0" aria-hidden="true" />
                    <span className="truncate">{companyName}</span>
                  </div>
                  <h1 className="mt-1 break-words text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
                    {job?.title ?? '—'}
                  </h1>

                  <div className="mt-3 flex flex-wrap gap-2">
                    {isPractice ? (
                      <Badge variant="warning">Practice listing — not an actual vacancy</Badge>
                    ) : null}
                    {job?.employmentType ? (
                      <Badge variant="information">{job.employmentType}</Badge>
                    ) : null}
                    {job?.workMode ? <Badge variant="neutral">{job.workMode}</Badge> : null}
                    {job?.experience ? (
                      <Badge variant="neutral">Exp: {job.experience}</Badge>
                    ) : null}
                  </div>
                </div>
              </div>

              {/* Key Metadata Grid */}
              <div className="mt-6 grid grid-cols-1 gap-4 rounded-[12px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 sm:grid-cols-2">
                <div>
                  <p className="text-xs font-medium text-[#64748B]">Salary Range</p>
                  <p className="mt-1 text-sm font-semibold text-[#172554]">{salaryText}</p>
                </div>
                <div>
                  <p className="text-xs font-medium text-[#64748B]">Location</p>
                  <p className="mt-1 flex items-center gap-1.5 text-sm font-semibold text-[#0F172A]">
                    <MapPin className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                    <span>{job?.location ?? '—'}</span>
                  </p>
                </div>
                <div>
                  <p className="text-xs font-medium text-[#64748B]">Application Deadline</p>
                  <p className="mt-1 flex items-center gap-1.5 text-sm font-semibold text-[#0F172A]">
                    <Calendar className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                    <span>{formatShortDate(job?.deadline)}</span>
                  </p>
                </div>
                <div>
                  <p className="text-xs font-medium text-[#64748B]">Job Status</p>
                  <div className="mt-1">
                    <Badge variant={isActive ? 'success' : 'neutral'}>{status}</Badge>
                  </div>
                </div>
              </div>

              {/* Required Skills */}
              <div className="mt-6">
                <h2 className="text-sm font-semibold text-[#0F172A]">Required Skills</h2>
                <div className="mt-3 flex flex-wrap gap-2">
                  {requiredSkills.length > 0 ? (
                    requiredSkills.map((skill, idx) => (
                      <span
                        key={`${skill}-${idx}`}
                        className="inline-flex items-center rounded-full border border-[#E2E8F0] bg-[#F8FAFC] px-3 py-1 text-xs font-medium text-[#0F172A]"
                      >
                        {skill}
                      </span>
                    ))
                  ) : (
                    <span className="text-sm text-[#64748B]">—</span>
                  )}
                </div>
              </div>

              {/* Description */}
              <div className="mt-6 border-t border-[#E2E8F0] pt-6">
                <h2 className="text-base font-semibold text-[#0F172A]">Job Description</h2>
                <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-[#64748B]">
                  {job?.description ?? '—'}
                </p>
              </div>

              {/* Eligibility */}
              <div className="mt-6 border-t border-[#E2E8F0] pt-6">
                <h2 className="text-base font-semibold text-[#0F172A]">Eligibility</h2>
                <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-[#64748B]">
                  {job?.eligibility ?? '—'}
                </p>
              </div>
            </Card>

            {/* Company Profile Section */}
            {job?.company ? (
              <Card className="p-5 sm:p-6">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-base font-semibold text-[#0F172A]">About {companyName}</h2>
                      {job.company.demoData ? (
                        <Badge variant="neutral">Fictional practice employer</Badge>
                      ) : null}
                    </div>
                    <div className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-[#64748B]">
                      {job.company.industry ? <span>{job.company.industry}</span> : null}
                      {job.company.companySize ? <span>{job.company.companySize}</span> : null}
                      {job.company.location ? (
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{job.company.location}</span>
                        </span>
                      ) : null}
                    </div>
                  </div>

                  {safeWebsite ? (
                    <a
                      href={safeWebsite}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-flex items-center gap-1.5 rounded-[8px] border border-[#E2E8F0] bg-[#F8FAFC] px-3 py-1.5 text-xs font-medium text-[#2563EB] transition-colors hover:bg-[#EFF6FF]"
                    >
                      <Globe className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Company Website</span>
                      <ExternalLink className="h-3 w-3" aria-hidden="true" />
                    </a>
                  ) : null}
                </div>

                {job.company.description ? (
                  <p className="mt-3 text-sm leading-6 text-[#64748B]">{job.company.description}</p>
                ) : null}
              </Card>
            ) : null}
          </div>

          {/* Application Sidebar */}
          <aside className="min-w-0 lg:col-span-4">
            <Card className="p-5 sm:p-6 lg:sticky lg:top-24">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-base font-semibold text-[#0F172A]">Application</h2>
                <Badge variant={isActive ? 'success' : 'neutral'}>
                  {isActive ? 'Open' : 'Closed'}
                </Badge>
              </div>

              <div className="mt-4 space-y-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5 text-xs text-[#64748B]">
                <div className="flex items-center justify-between gap-2">
                  <span>Deadline</span>
                  <span className="font-semibold text-[#0F172A]">
                    {formatShortDate(job?.deadline)}
                  </span>
                </div>
                {job?.createdAt ? (
                  <div className="flex items-center justify-between gap-2">
                    <span>Posted On</span>
                    <span className="font-semibold text-[#0F172A]">
                      {formatShortDate(job.createdAt)}
                    </span>
                  </div>
                ) : null}
              </div>

              {canApply ? (
                <div className="mt-5 space-y-3">
                  {profileNeedsResume && !applied ? (
                    <Alert variant="info">
                      Upload a PDF resume in{' '}
                      <Link to="/profile/resume" className="font-semibold underline">
                        Upload Resume
                      </Link>{' '}
                      or update{' '}
                      <Link to="/profile" className="font-semibold underline">
                        My Profile
                      </Link>{' '}
                      to strengthen your application.
                    </Alert>
                  ) : null}

                  {isPractice && !applied ? (
                    <div className="rounded-[10px] border border-amber-200 bg-amber-50 p-3 text-xs leading-5 text-amber-900">
                      <p className="font-semibold">Practice listing — not an actual vacancy</p>
                      <p className="mt-0.5">
                        Submitting saves a simulated practice application in My Applications and will not notify an external employer.
                      </p>
                    </div>
                  ) : null}

                  {applied ? (
                    <Alert variant="success">
                      {isPractice
                        ? 'Your practice application is saved cleanly in '
                        : 'You have applied to this role. Track updates in '}
                      <Link to="/applications" className="font-semibold underline">
                        My Applications
                      </Link>
                      .
                    </Alert>
                  ) : null}

                  <Button
                    type="button"
                    variant={applied ? 'outline' : 'primary'}
                    loading={applying}
                    disabled={applyDisabled}
                    onClick={onApply}
                    aria-label={applyButtonText}
                    className="w-full min-h-[44px]"
                  >
                    {applied ? (
                      <CheckCircle2 className="h-4 w-4 text-[#16A34A]" aria-hidden="true" />
                    ) : !applying ? (
                      <Send className="h-4 w-4" aria-hidden="true" />
                    ) : null}
                    <span>{applyButtonText}</span>
                  </Button>
                </div>
              ) : (
                <div className="mt-5">
                  <Alert variant="neutral">
                    <span className="flex items-center gap-1.5">
                      <Briefcase className="h-4 w-4 shrink-0" aria-hidden="true" />
                      <span>Read-only preview. Student accounts can apply to active openings.</span>
                    </span>
                  </Alert>
                </div>
              )}
            </Card>
          </aside>
        </div>
      ) : (
        <>
          <h1 className="sr-only">Job Details</h1>
          <Alert
            variant="warning"
            title="Job not found"
            action={
              <Button variant="outline" size="sm" onClick={() => navigate('/jobs')}>
                Browse Jobs
              </Button>
            }
          >
            The requested job does not exist or is no longer available.
          </Alert>
        </>
      )}
    </div>
  );
};

export default React.memo(JobDetails);
