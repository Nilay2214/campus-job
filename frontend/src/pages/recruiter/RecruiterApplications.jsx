import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  ArrowLeft,
  CheckCircle2,
  ClipboardList,
  Clock,
  Download,
  RefreshCw,
  Sparkles,
  UserCheck,
  XCircle,
} from 'lucide-react';
import recruiterApplicationService from '../../services/recruiterApplicationService';
import { getResumeBlobUrl } from '../../services/resumeService';
import Pagination from '../../components/jobs/Pagination';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatShortDate,
  getApplicationStatusMeta,
} from '../../utils/recruiterDashboardUtils';

const STATUS_OPTIONS = [
  { value: '', label: 'All Statuses' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'SHORTLISTED', label: 'Shortlisted' },
  { value: 'SELECTED', label: 'Selected' },
  { value: 'REJECTED', label: 'Rejected' },
];

const STATUS_ICONS = {
  PENDING: Clock,
  SHORTLISTED: Sparkles,
  SELECTED: CheckCircle2,
  REJECTED: XCircle,
};

const ApplicationStatusBadge = ({ status }) => {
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

const VALID_STATUS_VALUES = ['PENDING', 'SHORTLISTED', 'SELECTED', 'REJECTED'];

const RecruiterApplications = () => {
  const navigate = useNavigate();
  const { jobId } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [applicationsPage, setApplicationsPage] = useState(null);

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [updatingId, setUpdatingId] = useState(null);
  const [resumeLoadingId, setResumeLoadingId] = useState(null);

  const status = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_STATUS_VALUES.includes(raw) ? raw : '';
  }, [searchParams]);

  useEffect(() => {
    setPage(0);
  }, [status]);

  const handleStatusChange = useCallback(
    (nextStatus) => {
      const normalized = String(nextStatus ?? '').trim().toUpperCase();
      const next = new URLSearchParams(searchParams);
      if (VALID_STATUS_VALUES.includes(normalized)) {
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

  const applications = applicationsPage?.content ?? [];
  const totalPages = applicationsPage?.totalPages ?? 0;
  const totalElements = applicationsPage?.totalElements ?? 0;

  const fetchApplications = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const params = { page, size, sortBy: 'appliedAt', direction: 'desc' };
      if (jobId) params.jobId = jobId;
      if (status) params.status = status;

      const data = await recruiterApplicationService.getRecruiterApplications(params);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setApplicationsPage(data ?? null);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      const msg = extractSectionError(e, 'Failed to load applications');
      setError(msg);
      setApplicationsPage(null);
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [page, size, jobId, status]);

  useEffect(() => {
    fetchApplications();
  }, [fetchApplications]);

  const filteredApplications = useMemo(() => {
    const list = Array.isArray(applications) ? applications : [];
    if (!status) return list;
    return list.filter((a) => String(a?.status ?? '').trim().toUpperCase() === status);
  }, [applications, status]);

  const onDownloadResume = async (studentId) => {
    if (!studentId || resumeLoadingId) return;
    setResumeLoadingId(studentId);
    try {
      const blobUrl = await getResumeBlobUrl(studentId);
      if (!blobUrl) {
        toast.error('Resume is not available or you do not have permission to view it.');
        return;
      }
      window.open(blobUrl, '_blank', 'noreferrer');
      setTimeout(() => URL.revokeObjectURL(blobUrl), 30000);
    } catch {
      toast.error('Failed to load resume.');
    } finally {
      if (mountedRef.current) {
        setResumeLoadingId(null);
      }
    }
  };

  const onUpdateStatus = async (applicationId, nextStatus) => {
    if (!applicationId || updatingId) return;
    const ok = window.confirm(`Change status to ${nextStatus}?`);
    if (!ok) return;

    setUpdatingId(applicationId);
    setError('');
    try {
      await recruiterApplicationService.updateApplicationStatus(applicationId, nextStatus);
      if (!mountedRef.current) return;
      toast.success(`Status updated to ${nextStatus}`);
      await fetchApplications();
    } catch (e) {
      if (e?.status !== 401) {
        const msg = extractSectionError(e, 'Failed to update status');
        toast.error(msg);
      }
    } finally {
      if (mountedRef.current) {
        setUpdatingId(null);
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
              <ClipboardList className="h-4 w-4" aria-hidden="true" />
            </span>
            {!loading && !error ? (
              <Badge variant="neutral">{totalElements} Applications</Badge>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Recruiter Applications
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            {jobId
              ? `Reviewing applicants for Job #${jobId}`
              : 'Screen candidates, download resumes, and update hiring decisions.'}
          </p>
        </div>

        <div className="flex shrink-0 flex-wrap items-center gap-2.5">
          {jobId ? (
            <Link
              to="/recruiter/applications"
              className="inline-flex min-h-[40px] items-center gap-1.5 rounded-[10px] border border-[#E2E8F0] bg-white px-3.5 py-2 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC]"
            >
              <ArrowLeft className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
              <span>All Applications</span>
            </Link>
          ) : null}

          <Button
            type="button"
            variant="outline"
            loading={loading}
            disabled={loading}
            onClick={() => {
              setPage(0);
              fetchApplications();
            }}
            aria-label="Refresh"
            className="min-h-[40px]"
          >
            {!loading ? <RefreshCw className="h-4 w-4" aria-hidden="true" /> : null}
            <span>Refresh</span>
          </Button>
        </div>
      </header>

      {/* Filter Bar */}
      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 md:grid-cols-3 md:items-end">
          <Select
            id="status"
            label="Filter by Status"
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
      </Card>

      {/* Main Content */}
      {loading ? (
        <div className="space-y-3" role="status" aria-label="Loading applications">
          {[1, 2, 3, 4].map((idx) => (
            <Skeleton key={idx} className="h-24 w-full rounded-[12px]" />
          ))}
        </div>
      ) : error ? (
        <Alert
          variant="danger"
          title="Error loading applications"
          action={
            <Button variant="outline" size="sm" onClick={fetchApplications}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      ) : filteredApplications.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title="No Applications"
          description="No student applications match the selected filter criteria yet."
          actionLabel="Back to Jobs"
          onAction={() => navigate('/recruiter/jobs')}
        />
      ) : (
        <>
          {/* Desktop Table */}
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">Candidate</th>
                    <th className="px-4 py-3.5">Role</th>
                    <th className="px-4 py-3.5">Academics &amp; Skills</th>
                    <th className="px-4 py-3.5">Applied</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {filteredApplications.map((app) => {
                    const studentId = app?.studentId;
                    const applicationId = app?.id;
                    const applicationStatus = String(app?.status ?? 'PENDING')
                      .trim()
                      .toUpperCase();
                    const isUpdating = updatingId === applicationId;
                    const skillsText = Array.isArray(app?.studentSkills)
                      ? app.studentSkills.join(', ')
                      : String(app?.studentSkills ?? '').trim();

                    return (
                      <tr
                        key={applicationId ?? `${studentId}-${app?.jobTitle}-${app?.appliedAt}`}
                        className="hover:bg-[#F8FAFC]"
                      >
                        <td className="px-5 py-4">
                          <p className="font-semibold text-[#0F172A]">
                            {app?.studentName || app?.studentEmail || 'Candidate'}
                          </p>
                          <p className="mt-0.5 text-xs text-[#64748B]">{app?.studentEmail ?? '—'}</p>
                          {app?.studentPhone ? (
                            <p className="mt-0.5 text-xs text-[#64748B]">
                              Phone: {app.studentPhone}
                            </p>
                          ) : null}
                        </td>

                        <td className="px-4 py-4 text-xs font-medium text-[#0F172A]">
                          {app?.jobTitle ?? '—'}
                        </td>

                        <td className="max-w-xs px-4 py-4 text-xs text-[#64748B]">
                          <p className="font-medium text-[#0F172A]">
                            {[app?.studentBranch, app?.studentCgpa ? `CGPA ${app.studentCgpa}` : null]
                              .filter(Boolean)
                              .join(' · ') || '—'}
                          </p>
                          <p className="mt-0.5 truncate">{skillsText || '—'}</p>
                        </td>

                        <td className="whitespace-nowrap px-4 py-4 text-xs text-[#64748B]">
                          {formatShortDate(app?.appliedAt)}
                        </td>

                        <td className="whitespace-nowrap px-4 py-4">
                          <ApplicationStatusBadge status={applicationStatus} />
                        </td>

                        <td className="px-5 py-4 text-right">
                          <div className="inline-flex flex-wrap justify-end gap-1.5">
                            <Button
                              type="button"
                              variant="primary"
                              size="sm"
                              disabled={!studentId}
                              onClick={() => studentId && navigate(`/recruiter/candidates/${studentId}`)}
                              aria-label="View Profile"
                            >
                              <UserCheck className="h-3.5 w-3.5" aria-hidden="true" />
                              <span>View Profile</span>
                            </Button>

                            {app?.studentResumeUrl ? (
                              <Button
                                type="button"
                                variant="outline"
                                size="sm"
                                loading={resumeLoadingId === studentId}
                                disabled={Boolean(resumeLoadingId)}
                                onClick={() => onDownloadResume(studentId)}
                                aria-label="Download Resume"
                              >
                                <Download className="h-3.5 w-3.5" aria-hidden="true" />
                                <span>Resume</span>
                              </Button>
                            ) : null}

                            {applicationStatus !== 'SHORTLISTED' ? (
                              <Button
                                type="button"
                                variant="secondary"
                                size="sm"
                                disabled={!applicationId || isUpdating}
                                onClick={() => onUpdateStatus(applicationId, 'SHORTLISTED')}
                                aria-label="Shortlist"
                              >
                                Shortlist
                              </Button>
                            ) : null}

                            {applicationStatus !== 'SELECTED' ? (
                              <Button
                                type="button"
                                variant="success"
                                size="sm"
                                disabled={!applicationId || isUpdating}
                                onClick={() => onUpdateStatus(applicationId, 'SELECTED')}
                                aria-label="Select"
                              >
                                Select
                              </Button>
                            ) : null}

                            {applicationStatus !== 'REJECTED' ? (
                              <Button
                                type="button"
                                variant="danger"
                                size="sm"
                                disabled={!applicationId || isUpdating}
                                onClick={() => onUpdateStatus(applicationId, 'REJECTED')}
                                aria-label="Reject"
                              >
                                Reject
                              </Button>
                            ) : null}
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
            {filteredApplications.map((app) => {
              const studentId = app?.studentId;
              const applicationId = app?.id;
              const applicationStatus = String(app?.status ?? 'PENDING').trim().toUpperCase();
              const isUpdating = updatingId === applicationId;
              const skillsText = Array.isArray(app?.studentSkills)
                ? app.studentSkills.join(', ')
                : String(app?.studentSkills ?? '').trim();

              return (
                <Card
                  key={applicationId ?? `${studentId}-${app?.jobTitle}-${app?.appliedAt}`}
                  className="flex flex-col justify-between p-5"
                >
                  <div>
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <h2 className="truncate text-base font-semibold text-[#0F172A]">
                          {app?.studentName || app?.studentEmail || 'Candidate'}
                        </h2>
                        <p className="mt-0.5 truncate text-xs text-[#64748B]">
                          {app?.jobTitle ?? '—'}
                        </p>
                      </div>
                      <ApplicationStatusBadge status={applicationStatus} />
                    </div>

                    <div className="mt-3 space-y-1.5 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3 text-xs text-[#64748B]">
                      <p className="truncate">
                        Email: <span className="text-[#0F172A]">{app?.studentEmail ?? '—'}</span>
                      </p>
                      <p>
                        Branch / CGPA:{' '}
                        <span className="font-medium text-[#0F172A]">
                          {[app?.studentBranch, app?.studentCgpa ? `CGPA ${app.studentCgpa}` : null]
                            .filter(Boolean)
                            .join(' · ') || '—'}
                        </span>
                      </p>
                      <p className="truncate">
                        Skills: <span className="text-[#0F172A]">{skillsText || '—'}</span>
                      </p>
                      <p>Applied: {formatShortDate(app?.appliedAt)}</p>
                    </div>
                  </div>

                  <div className="mt-4 space-y-2 border-t border-[#E2E8F0] pt-4">
                    <div className="flex gap-2">
                      <Button
                        type="button"
                        variant="primary"
                        size="sm"
                        disabled={!studentId}
                        onClick={() => studentId && navigate(`/recruiter/candidates/${studentId}`)}
                        className="flex-1"
                      >
                        View Profile
                      </Button>
                      {app?.studentResumeUrl ? (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          loading={resumeLoadingId === studentId}
                          disabled={Boolean(resumeLoadingId)}
                          onClick={() => onDownloadResume(studentId)}
                        >
                          Resume
                        </Button>
                      ) : null}
                    </div>

                    <div className="flex flex-wrap gap-2">
                      {applicationStatus !== 'SHORTLISTED' ? (
                        <Button
                          type="button"
                          variant="secondary"
                          size="sm"
                          disabled={!applicationId || isUpdating}
                          onClick={() => onUpdateStatus(applicationId, 'SHORTLISTED')}
                          className="flex-1"
                        >
                          Shortlist
                        </Button>
                      ) : null}
                      {applicationStatus !== 'SELECTED' ? (
                        <Button
                          type="button"
                          variant="success"
                          size="sm"
                          disabled={!applicationId || isUpdating}
                          onClick={() => onUpdateStatus(applicationId, 'SELECTED')}
                          className="flex-1"
                        >
                          Select
                        </Button>
                      ) : null}
                      {applicationStatus !== 'REJECTED' ? (
                        <Button
                          type="button"
                          variant="danger"
                          size="sm"
                          disabled={!applicationId || isUpdating}
                          onClick={() => onUpdateStatus(applicationId, 'REJECTED')}
                          className="flex-1"
                        >
                          Reject
                        </Button>
                      ) : null}
                    </div>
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

export default React.memo(RecruiterApplications);
