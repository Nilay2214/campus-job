import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Briefcase, Building2, Calendar, ClipboardCheck, Download, Mail, User } from 'lucide-react';
import { toast } from 'react-toastify';
import adminService from '../../services/adminService';
import { getResumeBlobUrl } from '../../services/resumeService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatShortDate,
  getApplicationStatusMeta,
} from '../../utils/adminDashboardUtils';

const PRACTICE_STATUSES = ['PENDING', 'SHORTLISTED', 'SELECTED', 'REJECTED'];

const AdminApplicationDetails = () => {
  const { applicationId } = useParams();
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [app, setApp] = useState(null);
  const [updatingStatus, setUpdatingStatus] = useState(false);

  const mountedRef = useRef(true);
  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadApplication = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await adminService.getAdminApplicationDetail(applicationId);
      if (mountedRef.current) setApp(data);
    } catch (e) {
      if (mountedRef.current && e?.status !== 401) {
        setError(extractSectionError(e, 'Failed to load application details'));
      }
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  }, [applicationId]);

  useEffect(() => {
    loadApplication();
  }, [loadApplication]);

  const handleDownloadResume = async () => {
    if (!app?.studentId) return;
    try {
      const { blobUrl, filename } = await getResumeBlobUrl(app.studentId);
      const link = document.createElement('a');
      link.href = blobUrl;
      link.download = filename || `resume-${app.studentId}.pdf`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
    } catch (e) {
      toast.error(extractSectionError(e, 'Unable to download candidate resume'));
    }
  };

  const handleSimulatedStatusChange = async (nextStatus) => {
    if (!app?.practiceApplication || updatingStatus) return;
    setUpdatingStatus(true);
    try {
      const updated = await adminService.updatePracticeApplicationStatus(app.id, nextStatus);
      if (!mountedRef.current) return;
      setApp((prev) => ({ ...prev, status: updated?.status ?? nextStatus }));
      toast.success(`Practice application stage updated to ${nextStatus}`);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to update practice status'));
      }
    } finally {
      if (mountedRef.current) setUpdatingStatus(false);
    }
  };

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading application details">
        <h1 className="sr-only">Application Details</h1>
        <Skeleton className="h-36 w-full rounded-[12px]" />
        <Skeleton className="h-48 w-full rounded-[12px]" />
      </div>
    );
  }

  if (error || !app) {
    return (
      <div className="mx-auto max-w-3xl space-y-4">
        <h1 className="sr-only">Application Details</h1>
        <Link
          to="/admin/applications"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Applications</span>
        </Link>
        <Alert
          variant="danger"
          title="Unable to load application"
          action={<Button variant="outline" size="sm" onClick={loadApplication}>Retry</Button>}
        >
          {error || 'Application not found'}
        </Alert>
      </div>
    );
  }

  const statusMeta = getApplicationStatusMeta(app.status);

  return (
    <div className="space-y-6">
      <Link
        to="/admin/applications"
        className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        <span>Back to Applications</span>
      </Link>

      <Card className="min-w-0 p-5 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex h-9 w-9 items-center justify-center rounded-[10px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
                <ClipboardCheck className="h-4 w-4" aria-hidden="true" />
              </span>
              <Badge variant="neutral">Application #{app.id}</Badge>
              <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
            </div>
            <h1 className="max-w-full break-words text-2xl font-bold tracking-tight text-[#0F172A] [overflow-wrap:anywhere]">
              {app.studentName || 'Unknown Candidate'}
            </h1>
            <p className="flex flex-wrap items-center gap-4 text-xs text-[#64748B]">
              <span className="inline-flex min-w-0 max-w-full items-center gap-1">
                <Mail className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="min-w-0 break-words [overflow-wrap:anywhere]">{app.studentEmail || '—'}</span>
              </span>
              <span className="inline-flex min-w-0 max-w-full items-center gap-1">
                <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="break-words [overflow-wrap:anywhere]">Applied {formatShortDate(app.appliedAt)}</span>
              </span>
            </p>
          </div>

          {app.hasResume ? (
            <Button variant="outline" size="sm" onClick={handleDownloadResume}>
              <Download className="h-4 w-4" aria-hidden="true" />
              <span>Download Resume</span>
            </Button>
          ) : null}
        </div>
      </Card>

      <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
        <Card className="min-w-0 p-5 sm:p-6 space-y-3">
          <h2 className="flex items-center gap-2 text-base font-semibold text-[#0F172A]">
            <User className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
            <span>Candidate Summary</span>
          </h2>
          <dl className="space-y-2 text-sm">
            <div className="flex min-w-0 justify-between gap-2">
              <dt className="shrink-0 text-[#64748B]">Name</dt>
              <dd className="min-w-0 max-w-full break-words text-right font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.studentName || '—'}</dd>
            </div>
            <div className="flex min-w-0 justify-between gap-2">
              <dt className="shrink-0 text-[#64748B]">Branch</dt>
              <dd className="min-w-0 max-w-full break-words text-right font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.branch || '—'}</dd>
            </div>
            <div className="flex min-w-0 justify-between gap-2">
              <dt className="shrink-0 text-[#64748B]">CGPA</dt>
              <dd className="min-w-0 max-w-full break-words text-right font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.cgpa || '—'}</dd>
            </div>
          </dl>
          {app.studentUserId ? (
            <Button
              variant="outline"
              size="sm"
              onClick={() => navigate(`/admin/users/${app.studentUserId}`)}
            >
              Open Full Student Account
            </Button>
          ) : null}
        </Card>

        <Card className="min-w-0 p-5 sm:p-6 space-y-3">
          <h2 className="flex items-center gap-2 text-base font-semibold text-[#0F172A]">
            <Briefcase className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
            <span>Opportunity Details</span>
          </h2>
          <dl className="space-y-2 text-sm">
            <div className="flex min-w-0 justify-between gap-2">
              <dt className="shrink-0 text-[#64748B]">Role</dt>
              <dd className="min-w-0 max-w-full break-words text-right font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.jobTitle || '—'}</dd>
            </div>
            <div className="flex min-w-0 justify-between gap-2">
              <dt className="shrink-0 text-[#64748B]">Company</dt>
              <dd className="min-w-0 max-w-full break-words text-right font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.companyName || '—'}</dd>
            </div>
            <div className="flex min-w-0 justify-between gap-2">
              <dt className="shrink-0 text-[#64748B]">Job Status</dt>
              <dd className="min-w-0 max-w-full break-words text-right font-medium text-[#0F172A] [overflow-wrap:anywhere]">{app.jobStatus || '—'}</dd>
            </div>
          </dl>
          <div className="flex flex-wrap gap-2">
            {app.jobId ? (
              <Button variant="outline" size="sm" onClick={() => navigate(`/admin/jobs/${app.jobId}`)}>
                <Briefcase className="h-3.5 w-3.5" aria-hidden="true" />
                <span>View Job</span>
              </Button>
            ) : null}
            {app.companyId ? (
              <Button variant="outline" size="sm" onClick={() => navigate(`/admin/companies/${app.companyId}`)}>
                <Building2 className="h-3.5 w-3.5" aria-hidden="true" />
                <span>View Company</span>
              </Button>
            ) : null}
          </div>
        </Card>
      </div>

      {app.practiceApplication ? (
        <Card className="p-5 sm:p-6">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-[#0F172A]">Simulation Stage Control</h2>
              <p className="mt-1 text-xs text-[#64748B]">
                Update simulated review status for this practice submission without sending email or SMS notifications.
              </p>
            </div>
            <div className="w-full sm:w-56">
              <Select
                id="practice-status-select"
                label="Review Stage"
                value={app.status || 'PENDING'}
                disabled={updatingStatus}
                onChange={(e) => handleSimulatedStatusChange(e.target.value)}
                className="min-h-[42px]"
              >
                {PRACTICE_STATUSES.map((st) => (
                  <option key={st} value={st}>{st}</option>
                ))}
              </Select>
            </div>
          </div>
        </Card>
      ) : null}
    </div>
  );
};

export default AdminApplicationDetails;
