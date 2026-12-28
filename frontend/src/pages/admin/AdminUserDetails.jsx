import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Briefcase, Building2, Download, Mail, ShieldCheck, User } from 'lucide-react';
import { toast } from 'react-toastify';
import adminService from '../../services/adminService';
import { getResumeBlobUrl } from '../../services/resumeService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatShortDate,
  getApplicationStatusMeta,
  getJobStatusMeta,
  getRoleBadgeVariant,
} from '../../utils/adminDashboardUtils';

const AdminUserDetails = () => {
  const { userId } = useParams();
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [detail, setDetail] = useState(null);
  const [toggling, setToggling] = useState(false);

  const mountedRef = useRef(true);
  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadDetail = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await adminService.getAdminUserDetail(userId);
      if (mountedRef.current) setDetail(data);
    } catch (e) {
      if (mountedRef.current && e?.status !== 401) {
        setError(extractSectionError(e, 'Failed to load user details'));
      }
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadDetail();
  }, [loadDetail]);

  const handleToggleStatus = async () => {
    if (!detail || toggling || detail.demoData) return;
    setToggling(true);
    try {
      const nextEnabled = !detail.enabled;
      await adminService.updateUserStatus(detail.id, nextEnabled);
      if (!mountedRef.current) return;
      toast.success(`${detail.email} ${nextEnabled ? 'enabled' : 'disabled'}`);
      setDetail((prev) => ({ ...prev, enabled: nextEnabled }));
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to update account status'));
      }
    } finally {
      if (mountedRef.current) setToggling(false);
    }
  };

  const handleDownloadResume = async () => {
    if (!detail?.studentProfile?.profileId) return;
    try {
      const { blobUrl, filename } = await getResumeBlobUrl(detail.studentProfile.profileId);
      const link = document.createElement('a');
      link.href = blobUrl;
      link.download = filename || `resume-${detail.studentProfile.profileId}.pdf`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
    } catch (e) {
      toast.error(extractSectionError(e, 'Unable to download resume'));
    }
  };

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading user details">
        <h1 className="sr-only">User Details</h1>
        <Skeleton className="h-32 w-full rounded-[12px]" />
        <Skeleton className="h-64 w-full rounded-[12px]" />
      </div>
    );
  }

  if (error || !detail) {
    return (
      <div className="mx-auto max-w-3xl space-y-4">
        <h1 className="sr-only">User Details</h1>
        <Link
          to="/admin/users"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Manage Users</span>
        </Link>
        <Alert
          variant="danger"
          title="Unable to load user details"
          action={<Button variant="outline" size="sm" onClick={loadDetail}>Retry</Button>}
        >
          {error || 'User not found'}
        </Alert>
      </div>
    );
  }

  const isProtectedAdmin = String(detail.role).toUpperCase() === 'ADMIN' && Boolean(detail.enabled);
  const sp = detail.studentProfile;

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between gap-3">
        <Link
          to="/admin/users"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Manage Users</span>
        </Link>
      </div>

      <Card className="min-w-0 p-5 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex h-9 w-9 items-center justify-center rounded-[10px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
                <User className="h-4 w-4" aria-hidden="true" />
              </span>
              <Badge variant={getRoleBadgeVariant(detail.role)}>{detail.role}</Badge>
              <Badge variant={detail.enabled ? 'success' : 'neutral'}>
                {detail.enabled ? 'Active' : 'Disabled'}
              </Badge>
              {detail.emailVerified ? <Badge variant="information">Email Verified</Badge> : null}
              {detail.phoneVerified ? <Badge variant="information">Phone Verified</Badge> : null}
            </div>
            <h1 className="max-w-full break-words text-2xl font-bold tracking-tight text-[#0F172A] [overflow-wrap:anywhere]">
              {detail.fullName || detail.email}
            </h1>
            <p className="flex flex-wrap items-center gap-4 text-sm text-[#64748B]">
              <span className="inline-flex min-w-0 max-w-full items-center gap-1.5">
                <Mail className="h-4 w-4" aria-hidden="true" />
                <span className="min-w-0 break-words [overflow-wrap:anywhere]">{detail.email}</span>
              </span>
              <span className="max-w-full break-words [overflow-wrap:anywhere]">User ID #{detail.id}</span>
              <span className="max-w-full break-words [overflow-wrap:anywhere]">
                Joined {formatShortDate(detail.createdAt)}
              </span>
            </p>
          </div>

          <Button
            variant={detail.enabled ? 'danger' : 'primary'}
            size="sm"
            loading={toggling}
            disabled={isProtectedAdmin || Boolean(detail.demoData) || toggling}
            onClick={handleToggleStatus}
            title={
              detail.demoData
                ? 'Protected non-authentication account'
                : isProtectedAdmin
                ? 'Cannot disable the active ADMIN account'
                : undefined
            }
          >
            <ShieldCheck className="h-4 w-4" aria-hidden="true" />
            <span>{detail.demoData ? 'Protected Account' : detail.enabled ? 'Disable Account' : 'Enable Account'}</span>
          </Button>
        </div>
      </Card>

      {detail.role === 'STUDENT' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <Card className="min-w-0 p-5 sm:p-6 lg:col-span-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-[#0F172A]">Student Profile</h2>
              {sp?.hasResume ? (
                <Button variant="outline" size="sm" onClick={handleDownloadResume}>
                  <Download className="h-4 w-4" aria-hidden="true" />
                  <span>Resume</span>
                </Button>
              ) : null}
            </div>
            {sp ? (
              <dl className="grid min-w-0 grid-cols-2 gap-3 text-xs">
                <div className="min-w-0"><dt className="text-[#64748B]">College</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.collegeName || '—'}</dd></div>
                <div className="min-w-0"><dt className="text-[#64748B]">Branch</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.branch || '—'}</dd></div>
                <div className="min-w-0"><dt className="text-[#64748B]">CGPA</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.cgpa || '—'}</dd></div>
                <div className="min-w-0"><dt className="text-[#64748B]">Graduation</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.graduationYear || '—'}</dd></div>
                <div className="col-span-2 min-w-0"><dt className="text-[#64748B]">Preferred Role</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.preferredRole || '—'}</dd></div>
                <div className="col-span-2 min-w-0"><dt className="text-[#64748B]">Skills</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.skills || '—'}</dd></div>
                <div className="col-span-2 min-w-0"><dt className="text-[#64748B]">Location</dt><dd className="mt-0.5 break-words font-medium text-[#0F172A] [overflow-wrap:anywhere]">{sp.address || '—'}</dd></div>
              </dl>
            ) : (
              <p className="text-sm text-[#64748B]">No academic profile created yet.</p>
            )}
          </Card>

          <Card className="min-w-0 overflow-hidden lg:col-span-7">
            <div className="flex items-center justify-between border-b border-[#E2E8F0] px-5 py-4">
              <h2 className="text-base font-semibold text-[#0F172A]">Applications</h2>
              <Badge variant="neutral">{detail.applications?.length ?? 0}</Badge>
            </div>
            {!detail.applications?.length ? (
              <p className="p-5 text-sm text-[#64748B]">No applications submitted by this student.</p>
            ) : (
              <div className="divide-y divide-[#E2E8F0]">
                {detail.applications.map((app) => {
                  const meta = getApplicationStatusMeta(app.status);
                  return (
                    <button
                      key={app.id}
                      type="button"
                      onClick={() => navigate(`/admin/applications/${app.id}`)}
                      className="flex w-full cursor-pointer items-center justify-between gap-3 px-5 py-3.5 text-left transition-colors hover:bg-[#F8FAFC]"
                    >
                      <div className="min-w-0 flex-1">
                        <p className="break-words text-sm font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.jobTitle || 'Untitled job'}</p>
                        <p className="break-words text-xs text-[#64748B] [overflow-wrap:anywhere]">
                          {app.companyName || '—'} · Applied {formatShortDate(app.appliedAt)}
                        </p>
                      </div>
                      <Badge variant={meta.variant}>{meta.label}</Badge>
                    </button>
                  );
                })}
              </div>
            )}
          </Card>
        </div>
      )}

      {detail.role === 'RECRUITER' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <Card className="min-w-0 overflow-hidden lg:col-span-5">
            <div className="flex items-center justify-between border-b border-[#E2E8F0] px-5 py-4">
              <h2 className="flex items-center gap-2 text-base font-semibold text-[#0F172A]">
                <Building2 className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
                <span>Companies</span>
              </h2>
              <Badge variant="neutral">{detail.companies?.length ?? 0}</Badge>
            </div>
            {!detail.companies?.length ? (
              <p className="p-5 text-sm text-[#64748B]">No companies owned by this recruiter.</p>
            ) : (
              <div className="divide-y divide-[#E2E8F0]">
                {detail.companies.map((c) => (
                  <button
                    key={c.id}
                    type="button"
                    onClick={() => navigate(`/admin/companies/${c.id}`)}
                    className="flex w-full cursor-pointer items-center justify-between gap-3 px-5 py-3.5 text-left transition-colors hover:bg-[#F8FAFC]"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="break-words text-sm font-semibold text-[#0F172A] [overflow-wrap:anywhere]">{c.name}</p>
                      <p className="break-words text-xs text-[#64748B] [overflow-wrap:anywhere]">
                        {c.industry || '—'} · {c.location || '—'}
                      </p>
                    </div>
                    <Badge variant="information">{c.jobCount ?? 0} jobs</Badge>
                  </button>
                ))}
              </div>
            )}
          </Card>

          <Card className="min-w-0 overflow-hidden lg:col-span-7">
            <div className="flex items-center justify-between border-b border-[#E2E8F0] px-5 py-4">
              <h2 className="flex items-center gap-2 text-base font-semibold text-[#0F172A]">
                <Briefcase className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
                <span>Posted Jobs</span>
              </h2>
              <Badge variant="neutral">{detail.jobs?.length ?? 0}</Badge>
            </div>
            {!detail.jobs?.length ? (
              <p className="p-5 text-sm text-[#64748B]">No jobs posted by this recruiter.</p>
            ) : (
              <div className="divide-y divide-[#E2E8F0]">
                {detail.jobs.map((job) => {
                  const meta = getJobStatusMeta(job.status);
                  return (
                    <button
                      key={job.id}
                      type="button"
                      onClick={() => navigate(`/admin/jobs/${job.id}`)}
                      className="flex w-full cursor-pointer items-center justify-between gap-3 px-5 py-3.5 text-left transition-colors hover:bg-[#F8FAFC]"
                    >
                      <div className="min-w-0 flex-1">
                        <p className="break-words text-sm font-medium text-[#0F172A] [overflow-wrap:anywhere]">{job.title}</p>
                        <p className="break-words text-xs text-[#64748B] [overflow-wrap:anywhere]">
                          {job.location || '—'} · {job.applicationCount ?? 0} applications
                        </p>
                      </div>
                      <Badge variant={meta.variant}>{meta.label}</Badge>
                    </button>
                  );
                })}
              </div>
            )}
          </Card>
        </div>
      )}
    </div>
  );
};

export default AdminUserDetails;
