import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  ArrowLeft,
  Briefcase,
  Calendar,
  CheckCircle2,
  Clock,
  Code2,
  Download,
  ExternalLink,
  FileText,
  Globe,
  GraduationCap,
  Mail,
  MapPin,
  Phone,
  Sparkles,
  UserCheck,
  XCircle,
} from 'lucide-react';
import recruiterApplicationService from '../../services/recruiterApplicationService';
import { getResumeBlobUrl } from '../../services/resumeService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatShortDate,
  getApplicationStatusMeta,
} from '../../utils/recruiterDashboardUtils';
import { parseSkillsList } from '../../utils/studentDashboardUtils';

const toSafeHttpUrl = (value) => {
  if (!value) return null;
  const trimmed = String(value).trim();
  if (!trimmed) return null;
  try {
    const parsed = new URL(trimmed);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:' ? parsed.toString() : null;
  } catch {
    return null;
  }
};

const STATUS_ICONS = {
  PENDING: Clock,
  SHORTLISTED: Sparkles,
  SELECTED: CheckCircle2,
  REJECTED: XCircle,
};

const CandidateStatusBadge = ({ status }) => {
  const meta = getApplicationStatusMeta(status);
  const key = String(status ?? '').trim().toUpperCase();
  const Icon = STATUS_ICONS[key] || Clock;
  return (
    <Badge variant={meta.variant}>
      <Icon className="h-3 w-3" aria-hidden="true" />
      <span>{meta.label}</span>
    </Badge>
  );
};

const CandidateDetails = () => {
  const navigate = useNavigate();
  const { studentId } = useParams();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [applications, setApplications] = useState([]);
  const [updatingId, setUpdatingId] = useState(null);
  const [resumeLoading, setResumeLoading] = useState(false);
  const [resumeError, setResumeError] = useState('');

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const fetchCandidate = useCallback(async () => {
    if (!studentId) return;
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const data = await recruiterApplicationService.getCandidateApplications(studentId);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setApplications(Array.isArray(data) ? data : []);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      const msg = extractSectionError(e, 'Failed to load candidate details');
      setError(msg);
      setApplications([]);
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [studentId]);

  useEffect(() => {
    fetchCandidate();
  }, [fetchCandidate]);

  const candidate = useMemo(() => {
    if (!applications.length) return null;
    const first = applications[0];
    return {
      fullName: first?.studentName,
      email: first?.studentEmail,
      phone: first?.studentPhone,
      branch: first?.studentBranch,
      cgpa: first?.studentCgpa,
      graduationYear: first?.studentGraduationYear,
      skills: first?.studentSkills,
      resumeUrl: first?.studentResumeUrl,
      linkedInUrl: first?.studentLinkedInUrl,
      githubUrl: first?.studentGithubUrl,
      portfolioUrl: first?.studentPortfolioUrl,
      address: first?.studentAddress,
      aboutMe: first?.studentAboutMe,
    };
  }, [applications]);

  const hasCandidate = Boolean(candidate);
  const candidateSkills = useMemo(() => parseSkillsList(candidate?.skills), [candidate]);
  const resumeUrl = candidate?.resumeUrl ?? '';

  const onDownloadResume = async () => {
    if (!studentId || resumeLoading) return;
    setResumeLoading(true);
    setResumeError('');
    try {
      const blobUrl = await getResumeBlobUrl(studentId);
      if (!blobUrl) {
        setResumeError('Resume is not available or you do not have permission to view it.');
        return;
      }
      window.open(blobUrl, '_blank', 'noreferrer');
      setTimeout(() => URL.revokeObjectURL(blobUrl), 30000);
    } catch {
      setResumeError('Failed to load resume.');
    } finally {
      if (mountedRef.current) {
        setResumeLoading(false);
      }
    }
  };

  const onUpdateApplicationStatus = async (applicationId, nextStatus) => {
    if (!applicationId || updatingId) return;
    const ok = window.confirm(`Change status to ${nextStatus}?`);
    if (!ok) return;

    setUpdatingId(applicationId);
    setError('');
    try {
      await recruiterApplicationService.updateApplicationStatus(applicationId, nextStatus);
      if (!mountedRef.current) return;
      toast.success(`Status updated to ${nextStatus}`);
      await fetchCandidate();
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to update status'));
      }
    } finally {
      if (mountedRef.current) {
        setUpdatingId(null);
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
          onClick={() =>
            window.history.length > 1 ? navigate(-1) : navigate('/recruiter/applications')
          }
          aria-label="Back"
          className="min-h-[38px]"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back</span>
        </Button>

        <Link
          to="/recruiter/applications"
          className="text-sm font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
        >
          All Applications
        </Link>
      </div>

      {loading ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12" role="status" aria-label="Loading candidate details">
          <h1 className="sr-only">Candidate Details</h1>
          <div className="space-y-6 lg:col-span-8">
            <Skeleton className="h-72 w-full rounded-[12px]" />
            <Skeleton className="h-48 w-full rounded-[12px]" />
          </div>
          <div className="lg:col-span-4">
            <Skeleton className="h-56 w-full rounded-[12px]" />
          </div>
        </div>
      ) : error ? (
        <>
          <h1 className="sr-only">Candidate Details</h1>
          <Alert
            variant="danger"
            title="Error loading candidate"
            action={
              <Button variant="outline" size="sm" onClick={fetchCandidate}>
                Retry
              </Button>
            }
          >
            {error}
          </Alert>
        </>
      ) : !hasCandidate ? (
        <>
          <h1 className="sr-only">Candidate Details</h1>
          <EmptyState
            icon={UserCheck}
            title="Candidate Not Found"
            description="The requested candidate does not exist or has not applied to any of your jobs."
            actionLabel="View Applications"
            onAction={() => navigate('/recruiter/applications')}
          />
        </>
      ) : (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          {/* Candidate Details Column */}
          <div className="min-w-0 space-y-6 lg:col-span-8">
            <Card className="p-5 sm:p-6" aria-label="Candidate profile">
              <div className="flex flex-wrap items-start justify-between gap-3 border-b border-[#E2E8F0] pb-5">
                <div className="min-w-0">
                  <span className="inline-flex items-center rounded-full border border-[#DBEAFE] bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-medium text-[#2563EB]">
                    Student ID #{studentId}
                  </span>
                  <h1 className="mt-2 break-words text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
                    {candidate?.fullName ?? 'Candidate'}
                  </h1>
                </div>

                {resumeUrl ? (
                  <Button
                    type="button"
                    variant="primary"
                    size="sm"
                    loading={resumeLoading}
                    disabled={resumeLoading}
                    onClick={onDownloadResume}
                    aria-label="Download resume"
                    className="min-h-[40px]"
                  >
                    {!resumeLoading ? <Download className="h-4 w-4" aria-hidden="true" /> : null}
                    <span>{resumeLoading ? 'Loading...' : 'Download Resume'}</span>
                  </Button>
                ) : (
                  <Badge variant="warning">
                    <FileText className="h-3 w-3" aria-hidden="true" />
                    <span>No Resume Uploaded</span>
                  </Badge>
                )}
              </div>

              {resumeError ? (
                <Alert variant="danger" className="mt-4">
                  {resumeError}
                </Alert>
              ) : null}

              <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-4">
                  <h2 className="text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    Contact Details
                  </h2>
                  <div className="mt-3 space-y-2 text-sm text-[#0F172A]">
                    <p className="flex items-center gap-2 truncate">
                      <Mail className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                      <span className="truncate">{candidate?.email ?? '—'}</span>
                    </p>
                    <p className="flex items-center gap-2">
                      <Phone className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                      <span>{candidate?.phone ?? '—'}</span>
                    </p>
                    <p className="flex items-start gap-2">
                      <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                      <span>{candidate?.address?.trim() ? candidate.address : '—'}</span>
                    </p>
                  </div>
                </div>

                <div className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-4">
                  <h2 className="text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    Academic Background
                  </h2>
                  <div className="mt-3 space-y-2 text-sm text-[#0F172A]">
                    <p className="flex items-center gap-2">
                      <GraduationCap className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                      <span>{candidate?.branch ?? '—'}</span>
                    </p>
                    <p>
                      <span className="text-[#64748B]">CGPA: </span>
                      <span className="font-semibold text-[#172554]">{candidate?.cgpa ?? '—'}</span>
                    </p>
                    <p className="flex items-center gap-2">
                      <Calendar className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                      <span>
                        <span className="text-[#64748B]">Graduation Year: </span>
                        <span className="font-medium text-[#0F172A]">
                          {candidate?.graduationYear ?? '—'}
                        </span>
                      </span>
                    </p>
                  </div>
                </div>
              </div>

              {/* Portfolio & External Profiles */}
              <div className="mt-5 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-4">
                <h2 className="text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                  Links &amp; Profiles
                </h2>
                <div className="mt-3 flex flex-wrap gap-2.5">
                  {[
                    { key: 'linkedIn', label: 'LinkedIn', raw: candidate?.linkedInUrl, Icon: Briefcase },
                    { key: 'github', label: 'GitHub', raw: candidate?.githubUrl, Icon: Code2 },
                    { key: 'portfolio', label: 'Portfolio', raw: candidate?.portfolioUrl, Icon: Globe },
                  ].map(({ key, label, raw, Icon }) => {
                    const safeUrl = toSafeHttpUrl(raw);
                    if (safeUrl) {
                      return (
                        <a
                          key={key}
                          href={safeUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="inline-flex items-center gap-1.5 rounded-[8px] border border-[#CBD5E1] bg-white px-3 py-1.5 text-xs font-medium text-[#2563EB] transition-colors hover:border-[#2563EB] hover:bg-[#EFF6FF]"
                        >
                          <Icon className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                          <span>{label}</span>
                          <ExternalLink className="h-3 w-3 shrink-0" aria-hidden="true" />
                        </a>
                      );
                    }
                    return (
                      <span
                        key={key}
                        className="inline-flex items-center gap-1.5 rounded-[8px] border border-[#E2E8F0] bg-white px-3 py-1.5 text-xs text-[#64748B]"
                      >
                        <Icon className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                        <span>{label}: —</span>
                      </span>
                    );
                  })}
                </div>
              </div>

              {/* About Me */}
              <div className="mt-5 border-t border-[#E2E8F0] pt-5">
                <h2 className="text-sm font-semibold text-[#0F172A]">About Me</h2>
                <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-[#334155]">
                  {candidate?.aboutMe?.trim() ? candidate.aboutMe : '—'}
                </p>
              </div>

              {/* Skills */}
              <div className="mt-6 border-t border-[#E2E8F0] pt-5">
                <h2 className="text-sm font-semibold text-[#0F172A]">Skills</h2>
                <div className="mt-3 flex flex-wrap gap-2" aria-label="Skills">
                  {candidateSkills.length > 0 ? (
                    candidateSkills.map((skill, idx) => (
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
            </Card>

            {/* Application History */}
            <Card className="p-5 sm:p-6" aria-label="Application history">
              <h2 className="text-base font-semibold text-[#0F172A]">Application History</h2>
              <p className="mt-1 text-xs text-[#64748B]">
                Applications submitted by this candidate to your organization&apos;s roles.
              </p>

              <div className="mt-4 hidden overflow-x-auto sm:block">
                <table className="w-full border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-[#E2E8F0] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                      <th className="py-2.5 pr-4">Applied Job</th>
                      <th className="px-4 py-2.5">Applied Date</th>
                      <th className="py-2.5 pl-4 text-right">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[#E2E8F0]">
                    {applications.map((app) => (
                      <tr key={app?.id} className="hover:bg-[#F8FAFC]">
                        <td className="py-3.5 pr-4 font-medium text-[#0F172A]">
                          {app?.jobTitle ?? '—'}
                        </td>
                        <td className="whitespace-nowrap px-4 py-3.5 text-xs text-[#64748B]">
                          {formatShortDate(app?.appliedAt)}
                        </td>
                        <td className="whitespace-nowrap py-3.5 pl-4 text-right">
                          <CandidateStatusBadge status={app?.status} />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 space-y-2.5 sm:hidden">
                {applications.map((app) => (
                  <div
                    key={app?.id}
                    className="flex items-center justify-between gap-3 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-[#0F172A]">
                        {app?.jobTitle ?? '—'}
                      </p>
                      <p className="text-xs text-[#64748B]">{formatShortDate(app?.appliedAt)}</p>
                    </div>
                    <CandidateStatusBadge status={app?.status} />
                  </div>
                ))}
              </div>
            </Card>
          </div>

          {/* Recruiter Actions Sidebar (visible across all viewports) */}
          <aside className="min-w-0 lg:col-span-4">
            <Card className="p-5 sm:p-6 lg:sticky lg:top-24">
              <h2 className="text-base font-semibold text-[#0F172A]">Recruiter Actions</h2>
              <p className="mt-1 text-xs text-[#64748B]">
                Update hiring status per applied position.
              </p>

              <div className="mt-4 space-y-3">
                {applications.map((app) => {
                  const currentStatus = String(app?.status ?? 'PENDING').trim().toUpperCase();
                  const isUpdating = updatingId === app?.id;

                  return (
                    <div
                      key={app?.id}
                      className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <p className="truncate text-xs font-semibold text-[#0F172A]">
                          {app?.jobTitle ?? 'Role'}
                        </p>
                        <CandidateStatusBadge status={currentStatus} />
                      </div>

                      <div className="mt-3 grid grid-cols-1 gap-2">
                        {currentStatus !== 'SHORTLISTED' ? (
                          <Button
                            type="button"
                            variant="secondary"
                            size="sm"
                            disabled={!app?.id || isUpdating}
                            onClick={() => onUpdateApplicationStatus(app?.id, 'SHORTLISTED')}
                            aria-label="Shortlist"
                            className="w-full"
                          >
                            Shortlist Candidate
                          </Button>
                        ) : null}

                        {currentStatus !== 'SELECTED' ? (
                          <Button
                            type="button"
                            variant="success"
                            size="sm"
                            disabled={!app?.id || isUpdating}
                            onClick={() => onUpdateApplicationStatus(app?.id, 'SELECTED')}
                            aria-label="Select"
                            className="w-full"
                          >
                            Select Candidate
                          </Button>
                        ) : null}

                        {currentStatus !== 'REJECTED' ? (
                          <Button
                            type="button"
                            variant="danger"
                            size="sm"
                            disabled={!app?.id || isUpdating}
                            onClick={() => onUpdateApplicationStatus(app?.id, 'REJECTED')}
                            aria-label="Reject"
                            className="w-full"
                          >
                            Reject Candidate
                          </Button>
                        ) : null}
                      </div>
                    </div>
                  );
                })}
              </div>
            </Card>
          </aside>
        </div>
      )}
    </div>
  );
};

export default React.memo(CandidateDetails);
