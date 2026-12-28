import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Briefcase, Building2, ExternalLink, Globe, MapPin, UserCheck } from 'lucide-react';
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
  getJobStatusMeta,
  getSafeExternalUrl,
} from '../../utils/adminDashboardUtils';

const AdminCompanyDetails = () => {
  const { companyId } = useParams();
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [company, setCompany] = useState(null);

  const mountedRef = useRef(true);
  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadCompany = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await adminService.getAdminCompanyDetail(companyId);
      if (mountedRef.current) setCompany(data);
    } catch (e) {
      if (mountedRef.current && e?.status !== 401) {
        setError(extractSectionError(e, 'Failed to load company profile'));
      }
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  }, [companyId]);

  useEffect(() => {
    loadCompany();
  }, [loadCompany]);

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading company profile">
        <h1 className="sr-only">Company Details</h1>
        <Skeleton className="h-36 w-full rounded-[12px]" />
        <Skeleton className="h-64 w-full rounded-[12px]" />
      </div>
    );
  }

  if (error || !company) {
    return (
      <div className="mx-auto max-w-3xl space-y-4">
        <h1 className="sr-only">Company Details</h1>
        <Link
          to="/admin/companies"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Manage Companies</span>
        </Link>
        <Alert
          variant="danger"
          title="Unable to load company profile"
          action={<Button variant="outline" size="sm" onClick={loadCompany}>Retry</Button>}
        >
          {error || 'Company not found'}
        </Alert>
      </div>
    );
  }

  const safeWebsite = getSafeExternalUrl(company.website);

  return (
    <div className="space-y-6">
      <Link
        to="/admin/companies"
        className="inline-flex items-center gap-1.5 text-sm font-medium text-[#2563EB] hover:underline"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        <span>Back to Manage Companies</span>
      </Link>

      <Card className="min-w-0 p-5 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex h-9 w-9 items-center justify-center rounded-[10px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
                <Building2 className="h-4 w-4" aria-hidden="true" />
              </span>
              {company.industry ? (
                <Badge
                  variant="neutral"
                  className="min-w-0 max-w-full break-words [overflow-wrap:anywhere]"
                >
                  {company.industry}
                </Badge>
              ) : null}
              {company.companySize ? (
                <Badge
                  variant="neutral"
                  className="min-w-0 max-w-full break-words [overflow-wrap:anywhere]"
                >
                  {company.companySize}
                </Badge>
              ) : null}
            </div>
            <h1 className="max-w-full break-words text-2xl font-bold tracking-tight text-[#0F172A] [overflow-wrap:anywhere]">
              {company.name}
            </h1>
            <div className="flex flex-wrap items-center gap-4 text-xs text-[#64748B]">
              <span className="inline-flex min-w-0 max-w-full items-center gap-1">
                <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="break-words [overflow-wrap:anywhere]">{company.location || '—'}</span>
              </span>
              {safeWebsite ? (
                <a
                  href={safeWebsite}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex min-w-0 max-w-full items-center gap-1 font-medium text-[#2563EB] hover:underline"
                >
                  <Globe className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span className="min-w-0 break-words [overflow-wrap:anywhere]">{company.website}</span>
                  <ExternalLink className="h-3 w-3 shrink-0" aria-hidden="true" />
                </a>
              ) : null}
              {company.recruiterId ? (
                <button
                  type="button"
                  onClick={() => navigate(`/admin/users/${company.recruiterId}`)}
                  className="inline-flex min-w-0 max-w-full items-center gap-1 text-left font-medium text-[#2563EB] hover:underline"
                >
                  <UserCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span className="min-w-0 break-words [overflow-wrap:anywhere]">
                    Recruiter: {company.recruiterEmail}
                  </span>
                </button>
              ) : null}
            </div>
            {company.description ? (
              <p className="max-w-full break-words pt-2 text-sm leading-6 text-[#475569] [overflow-wrap:anywhere]">
                {company.description}
              </p>
            ) : null}
          </div>

          <div className="flex shrink-0 gap-3">
            <button
              type="button"
              onClick={() => navigate(`/admin/jobs?companyId=${company.id}`)}
              className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-4 py-2.5 text-left transition-colors hover:bg-white"
            >
              <p className="text-xs text-[#64748B]">Posted Jobs</p>
              <p className="text-xl font-bold tabular-nums text-[#0F172A]">{company.totalJobs ?? 0}</p>
            </button>
            <button
              type="button"
              onClick={() => navigate(`/admin/applications?companyId=${company.id}`)}
              className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-4 py-2.5 text-left transition-colors hover:bg-white"
            >
              <p className="text-xs text-[#64748B]">Applications</p>
              <p className="text-xl font-bold tabular-nums text-[#0F172A]">{company.totalApplications ?? 0}</p>
            </button>
          </div>
        </div>
      </Card>

      <Card className="overflow-hidden">
        <div className="flex items-center justify-between border-b border-[#E2E8F0] px-5 py-4 sm:px-6">
          <h2 className="flex items-center gap-2 text-base font-semibold text-[#0F172A]">
            <Briefcase className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
            <span>Company Job Postings</span>
          </h2>
          <Badge variant="information">{company.jobs?.length ?? 0}</Badge>
        </div>

        {!company.jobs?.length ? (
          <p className="p-6 text-sm text-[#64748B]">No jobs posted for this company yet.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                  <th className="px-6 py-3">Role</th>
                  <th className="px-4 py-3">Location</th>
                  <th className="px-4 py-3">Salary</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Applications</th>
                  <th className="px-6 py-3 text-right">Deadline</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0] bg-white">
                {company.jobs.map((job) => {
                  const statusMeta = getJobStatusMeta(job.status);
                  return (
                    <tr
                      key={job.id}
                      onClick={() => navigate(`/admin/jobs/${job.id}`)}
                      className="cursor-pointer transition-colors hover:bg-[#F8FAFC]"
                    >
                      <td className="max-w-0 break-words px-6 py-3.5 font-semibold text-[#0F172A] [overflow-wrap:anywhere]">
                        {job.title}
                      </td>
                      <td className="max-w-0 break-words px-4 py-3.5 text-xs text-[#64748B] [overflow-wrap:anywhere]">
                        {job.location || '—'}
                      </td>
                      <td className="px-4 py-3.5 text-xs text-[#64748B]">
                        {formatSalaryRange(job.salaryMin, job.salaryMax)}
                      </td>
                      <td className="px-4 py-3.5">
                        <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                      </td>
                      <td className="px-4 py-3.5 text-right font-semibold tabular-nums text-[#0F172A]">
                        {job.applicationCount ?? 0}
                      </td>
                      <td className="whitespace-nowrap px-6 py-3.5 text-right text-xs text-[#64748B]">
                        {formatShortDate(job.deadline)}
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

export default AdminCompanyDetails;
