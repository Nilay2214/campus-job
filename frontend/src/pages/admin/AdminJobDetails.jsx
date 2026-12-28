import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Briefcase, Building2, Calendar, ClipboardCheck, MapPin, UserCheck } from 'lucide-react';
import adminService from '../../services/adminService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatSalaryRange,
  formatShortDate,
  getApplicationStatusMeta,
  getJobStatusMeta,
} from '../../utils/adminDashboardUtils';

const AdminJobDetails = () => {
  const { jobId } = useParams();
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [job, setJob] = useState(null);

  const mountedRef = useRef(true);
  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadJob = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await adminService.getAdminJobDetail(jobId);
      if (mountedRef.current) setJob(data);
    } catch (e) {
      if (mountedRef.current && e?.status !== 401) {
        setError(extractSectionError(e, 'Failed to load job details'));
      }
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  }, [jobId]);

  useEffect(() => {
    loadJob();
  }, [loadJob]);

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading job details">
        <h1 className="sr-only">Job Details</h1>
        <Skeleton className="h-40 w-full rounded-[12px]" />
        <Skeleton className="h-64 w-full rounded-[12px]" />
      </div>
    );
  }

  if (error || !job) {
    return (
      <div className="mx-auto max-w-3xl space-y-4">
        <h1 className="sr-only">Job Details</h1>
        <Link
          to="/admin/jobs"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Manage Jobs</span>
        </Link>
        <Alert
          variant="danger"
          title="Unable to load job details"
          action={<Button variant="outline" size="sm" onClick={loadJob}>Retry</Button>}
        >
          {error || 'Job not found'}
        </Alert>
      </div>
    );
  }

  const statusMeta = getJobStatusMeta(job.status);

  return (
    <div className="space-y-6">
      <Link
        to="/admin/jobs"
        className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        <span>Back to Manage Jobs</span>
      </Link>

      <Card className="min-w-0 p-5 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex h-9 w-9 items-center justify-center rounded-[10px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
                <Briefcase className="h-4 w-4" aria-hidden="true" />
              </span>
              <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
              {job.employmentType ? <Badge variant="neutral">{job.employmentType}</Badge> : null}
              {job.workMode ? <Badge variant="neutral">{job.workMode}</Badge> : null}
            </div>
            <h1 className="max-w-full break-words text-2xl font-bold tracking-tight text-[#0F172A] [overflow-wrap:anywhere]">
              {job.title}
            </h1>
            <div className="flex flex-wrap items-center gap-4 text-xs text-[#64748B]">
              {job.companyId ? (
                <button
                  type="button"
                  onClick={() => navigate(`/admin/companies/${job.companyId}`)}
                  className="inline-flex min-w-0 max-w-full items-center gap-1 font-medium text-[#2563EB] hover:underline"
                >
                  <Building2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span className="min-w-0 break-words [overflow-wrap:anywhere]">{job.companyName}</span>
                </button>
              ) : null}
              <span className="inline-flex min-w-0 max-w-full items-center gap-1">
                <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="break-words [overflow-wrap:anywhere]">{job.location || '—'}</span>
              </span>
              <span className="inline-flex min-w-0 max-w-full items-center gap-1">
                <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="break-words [overflow-wrap:anywhere]">Deadline: {formatShortDate(job.deadline)}</span>
              </span>
              {job.recruiterId ? (
                <button
                  type="button"
                  onClick={() => navigate(`/admin/users/${job.recruiterId}`)}
                  className="inline-flex min-w-0 max-w-full items-center gap-1 font-medium text-[#2563EB] hover:underline"
                >
                  <UserCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span className="min-w-0 break-words [overflow-wrap:anywhere]">{job.recruiterEmail}</span>
                </button>
              ) : null}
            </div>
          </div>

          <button
            type="button"
            onClick={() => navigate(`/admin/applications?jobId=${job.id}`)}
            className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-4 py-2.5 text-left transition-colors hover:bg-white"
          >
            <p className="text-xs text-[#64748B]">Total Applications</p>
            <p className="text-xl font-bold tabular-nums text-[#0F172A]">{job.applicationCount ?? 0}</p>
          </button>
        </div>

        <div className="mt-5 grid grid-cols-1 gap-4 border-t border-[#E2E8F0] pt-5 md:grid-cols-3 text-sm">
          <div className="min-w-0">
            <p className="text-xs font-medium text-[#64748B]">Compensation</p>
            <p className="mt-1 break-words font-semibold text-[#0F172A] [overflow-wrap:anywhere]">{formatSalaryRange(job.salaryMin, job.salaryMax)}</p>
          </div>
          <div className="min-w-0">
            <p className="text-xs font-medium text-[#64748B]">Experience</p>
            <p className="mt-1 break-words font-semibold text-[#0F172A] [overflow-wrap:anywhere]">{job.experience || '—'}</p>
          </div>
          <div className="min-w-0">
            <p className="text-xs font-medium text-[#64748B]">Required Skills</p>
            <p className="mt-1 break-words text-[#0F172A] [overflow-wrap:anywhere]">{job.requiredSkills || '—'}</p>
          </div>
        </div>

        <div className="mt-5 border-t border-[#E2E8F0] pt-5 space-y-3 text-sm text-[#475569]">
          <div>
            <h2 className="text-sm font-semibold text-[#0F172A]">Description</h2>
            <p className="mt-1 max-w-full whitespace-pre-line break-words [overflow-wrap:anywhere]">{job.description || '—'}</p>
          </div>
          {job.eligibility ? (
            <div>
              <h2 className="text-sm font-semibold text-[#0F172A]">Eligibility</h2>
              <p className="mt-1 max-w-full whitespace-pre-line break-words [overflow-wrap:anywhere]">{job.eligibility}</p>
            </div>
          ) : null}
        </div>
      </Card>

      <Card className="overflow-hidden">
        <div className="flex items-center justify-between border-b border-[#E2E8F0] px-5 py-4 sm:px-6">
          <h2 className="flex items-center gap-2 text-base font-semibold text-[#0F172A]">
            <ClipboardCheck className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
            <span>Applicants for this Role</span>
          </h2>
          <Badge variant="neutral">{job.applications?.length ?? 0}</Badge>
        </div>
        {!job.applications?.length ? (
          <p className="p-6 text-sm text-[#64748B]">No applications received yet.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                  <th className="px-6 py-3">Candidate</th>
                  <th className="px-4 py-3">Branch / CGPA</th>
                  <th className="px-4 py-3">Stage</th>
                  <th className="px-6 py-3 text-right">Applied</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0] bg-white">
                {job.applications.map((app) => {
                  const meta = getApplicationStatusMeta(app.status);
                  return (
                    <tr
                      key={app.id}
                      onClick={() => navigate(`/admin/applications/${app.id}`)}
                      className="cursor-pointer transition-colors hover:bg-[#F8FAFC]"
                    >
                      <td className="px-6 py-3.5">
                        <p className="break-words font-semibold text-[#0F172A] [overflow-wrap:anywhere]">{app.studentName || 'Unknown candidate'}</p>
                        <p className="break-words text-xs text-[#64748B] [overflow-wrap:anywhere]">{app.studentEmail || '—'}</p>
                      </td>
                      <td className="px-4 py-3.5 text-xs text-[#64748B]">
                        {app.branch || '—'}{app.cgpa ? ` · ${app.cgpa} CGPA` : ''}
                      </td>
                      <td className="px-4 py-3.5">
                        <Badge variant={meta.variant}>{meta.label}</Badge>
                      </td>
                      <td className="whitespace-nowrap px-6 py-3.5 text-right text-xs text-[#64748B]">
                        {formatShortDate(app.appliedAt)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
};

export default AdminJobDetails;
