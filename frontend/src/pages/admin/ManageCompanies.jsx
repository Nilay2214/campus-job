import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  Briefcase,
  Building2,
  ClipboardCheck,
  Download,
  ExternalLink,
  Globe,
  MapPin,
  Search,
  UserCheck,
} from 'lucide-react';
import adminService from '../../services/adminService';
import Pagination from '../../components/jobs/Pagination';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import {
  extractSectionError,
  formatShortDate,
  getSafeExternalUrl,
  triggerBlobDownload,
} from '../../utils/adminDashboardUtils';
import {
  getApplicationsListRoute,
  getCompanyDetailRoute,
  getJobsListRoute,
  getUserDetailRoute,
} from '../../utils/adminNavigation';

const ManageCompanies = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const urlSearch = searchParams.get('search') ?? '';

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [companiesPage, setCompaniesPage] = useState({ content: [], totalElements: 0, totalPages: 1 });
  const [exporting, setExporting] = useState(false);

  const [searchInput, setSearchInput] = useState(urlSearch);
  const [appliedSearch, setAppliedSearch] = useState(urlSearch);
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDirection, setSortDirection] = useState('desc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  useEffect(() => {
    setSearchInput(urlSearch);
    setAppliedSearch(urlSearch);
    setPage(0);
  }, [urlSearch]);

  useEffect(() => {
    const timer = setTimeout(() => {
      setAppliedSearch(searchInput.trim());
      setPage(0);
    }, 250);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const load = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const params = {
        pageNumber: page,
        pageSize,
        sortBy,
        sortDirection,
      };
      if (appliedSearch) params.search = appliedSearch;

      const data = await adminService.getAdminCompaniesPaged(params);
      if (!mountedRef.current || seqRef.current !== seq) return;
      setCompaniesPage({
        content: Array.isArray(data?.content) ? data.content : [],
        totalElements: Number(data?.totalElements) || 0,
        totalPages: Math.max(1, Number(data?.totalPages) || 1),
      });
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load companies'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [page, pageSize, sortBy, sortDirection, appliedSearch]);

  useEffect(() => {
    load();
  }, [load]);

  const handleExportCsv = async () => {
    if (exporting) return;
    setExporting(true);
    try {
      const params = { sortBy, sortDirection };
      if (appliedSearch) params.search = appliedSearch;
      const blob = await adminService.exportCompaniesCsv(params);
      triggerBlobDownload(blob, `campusjobs-companies-${new Date().toISOString().slice(0, 10)}.csv`);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to export companies CSV'));
      }
    } finally {
      if (mountedRef.current) setExporting(false);
    }
  };

  const clearSearch = () => {
    setSearchInput('');
    setAppliedSearch('');
    setPage(0);
    if (searchParams.has('search')) {
      const next = new URLSearchParams(searchParams);
      next.delete('search');
      setSearchParams(next, { replace: true });
    }
  };

  if (loading && companiesPage.content.length === 0 && !error) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading companies">
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <Skeleton className="h-20 w-full rounded-[12px]" />
        <div className="space-y-3">
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-16 rounded-[12px]" />
          ))}
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Building2 className="h-4 w-4" aria-hidden="true" />
            </span>
            <Link
              to="/admin/companies"
              onClick={clearSearch}
              className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <Badge variant="neutral">{companiesPage.totalElements} Registered</Badge>
            </Link>
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Manage Companies
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            All recruiting organizations with active postings and received applications. Click any company or metric badge to drill down.
          </p>
        </div>

        <Button
          variant="primary"
          size="sm"
          loading={exporting}
          disabled={exporting || companiesPage.totalElements === 0}
          onClick={handleExportCsv}
        >
          <Download className="h-4 w-4" aria-hidden="true" />
          <span>Export CSV</span>
        </Button>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Error loading companies"
          action={<Button variant="outline" size="sm" onClick={load}>Retry</Button>}
        >
          {error}
        </Alert>
      ) : null}

      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-12 sm:items-end">
          <div className="sm:col-span-8">
            <Input
              id="admin-company-search"
              label="Search Companies"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search by name, industry, location, or recruiter..."
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="sm:col-span-4">
            <Select
              id="admin-company-sort"
              label="Sort By"
              value={`${sortBy}:${sortDirection}`}
              onChange={(e) => {
                const [field, dir] = e.target.value.split(':');
                setSortBy(field);
                setSortDirection(dir);
                setPage(0);
              }}
              className="min-h-[44px]"
            >
              <option value="createdAt:desc">Newest Registered</option>
              <option value="jobCount:desc">Most Jobs Posted</option>
              <option value="activeJobCount:desc">Most Active Jobs</option>
              <option value="applicationCount:desc">Most Applications</option>
              <option value="name:asc">Company Name (A–Z)</option>
            </Select>
          </div>
        </div>
      </Card>

      {companiesPage.content.length === 0 ? (
        <EmptyState
          icon={Building2}
          title="No companies found"
          description="No registered companies match your current search filter."
          actionLabel={appliedSearch ? 'Clear Search' : undefined}
          onAction={clearSearch}
        />
      ) : (
        <>
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">Company</th>
                    <th className="px-4 py-3.5">Industry &amp; Location</th>
                    <th className="px-4 py-3.5">Recruiter</th>
                    <th className="px-4 py-3.5">Jobs Posted</th>
                    <th className="px-4 py-3.5">Active Jobs</th>
                    <th className="px-4 py-3.5">Applications</th>
                    <th className="px-5 py-3.5 text-right">Registered</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {companiesPage.content.map((c) => {
                    const safeWebsite = getSafeExternalUrl(c.website);
                    const detailUrl = getCompanyDetailRoute(c.id);
                    return (
                      <tr
                        key={c.id}
                        tabIndex={0}
                        onClick={() => navigate(detailUrl)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            navigate(detailUrl);
                          }
                        }}
                        className="cursor-pointer transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2563EB]"
                      >
                        <td className="px-5 py-4">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(detailUrl);
                            }}
                            aria-label={`View profile for ${c.name}`}
                            className="rounded text-left font-semibold text-[#0F172A] hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                          >
                            {c.name}
                          </button>
                          <div className="mt-0.5 flex flex-wrap items-center gap-2 text-xs text-[#64748B]">
                            {c.companySize ? <span>{c.companySize}</span> : null}
                            {safeWebsite ? (
                              <a
                                href={safeWebsite}
                                target="_blank"
                                rel="noopener noreferrer"
                                onClick={(e) => e.stopPropagation()}
                                className="inline-flex items-center gap-1 font-medium text-[#2563EB] hover:underline"
                              >
                                <span>Website</span>
                                <ExternalLink className="h-3 w-3" aria-hidden="true" />
                              </a>
                            ) : null}
                          </div>
                        </td>
                        <td className="px-4 py-4 text-xs">
                          <p className="font-medium text-[#0F172A]">{c.industry || '—'}</p>
                          <p className="text-[#64748B]">{c.location || '—'}</p>
                        </td>
                        <td className="px-4 py-4 text-xs">
                          {c.recruiterId ? (
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                navigate(getUserDetailRoute(c.recruiterId));
                              }}
                              className="inline-flex items-center gap-1 font-medium text-[#2563EB] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                            >
                              <UserCheck className="h-3.5 w-3.5" aria-hidden="true" />
                              <span>{c.recruiterName || c.recruiterEmail}</span>
                            </button>
                          ) : (
                            c.recruiterEmail || '—'
                          )}
                        </td>
                        <td className="px-4 py-4">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(getJobsListRoute({ companyId: c.id }));
                            }}
                            aria-label={`View ${c.jobCount ?? 0} posted jobs for ${c.name}`}
                            className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-blue-200 bg-[#EFF6FF] px-2.5 py-0.5 text-xs font-semibold text-[#2563EB] hover:bg-blue-100"
                          >
                            <Briefcase className="h-3 w-3" aria-hidden="true" />
                            <span>{c.jobCount ?? 0}</span>
                          </button>
                        </td>
                        <td className="px-4 py-4">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(getJobsListRoute({ companyId: c.id, status: 'ACTIVE' }));
                            }}
                            aria-label={`View ${c.activeJobCount ?? 0} active jobs for ${c.name}`}
                            className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-xs font-semibold text-[#16A34A] hover:bg-green-100"
                          >
                            <span>{c.activeJobCount ?? 0}</span>
                          </button>
                        </td>
                        <td className="px-4 py-4">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              navigate(getApplicationsListRoute({ companyId: c.id }));
                            }}
                            aria-label={`View ${c.applicationCount ?? 0} applications for ${c.name}`}
                            className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-slate-200 bg-[#F8FAFC] px-2.5 py-0.5 text-xs font-semibold text-[#0F172A] hover:bg-slate-100"
                          >
                            <ClipboardCheck className="h-3 w-3" aria-hidden="true" />
                            <span>{c.applicationCount ?? 0}</span>
                          </button>
                        </td>
                        <td className="whitespace-nowrap px-5 py-4 text-right text-xs text-[#64748B]">
                          {formatShortDate(c.createdAt)}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:hidden">
            {companiesPage.content.map((c) => {
              const safeWebsite = getSafeExternalUrl(c.website);
              const detailUrl = getCompanyDetailRoute(c.id);
              return (
                <Card
                  key={c.id}
                  onClick={() => navigate(detailUrl)}
                  className="cursor-pointer p-4 transition-colors hover:border-slate-300"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <h2 className="truncate text-base font-semibold text-[#0F172A]">{c.name}</h2>
                      <p className="mt-0.5 truncate text-xs text-[#64748B]">
                        {c.industry || 'Industry not specified'}
                      </p>
                    </div>
                    <Badge variant="information" className="shrink-0">
                      {c.jobCount} Jobs ({c.activeJobCount ?? 0} Active)
                    </Badge>
                  </div>

                  <div className="mt-3 space-y-1.5 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3 text-xs text-[#64748B]">
                    <p className="flex items-center gap-1.5 text-[#0F172A]">
                      <MapPin className="h-3.5 w-3.5 shrink-0 text-[#64748B]" aria-hidden="true" />
                      <span className="truncate">{c.location || '—'}</span>
                    </p>
                    <p className="truncate">Recruiter: {c.recruiterEmail || '—'}</p>
                    <p className="flex items-center gap-1.5">
                      <Globe className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      {safeWebsite ? (
                        <a
                          href={safeWebsite}
                          target="_blank"
                          rel="noopener noreferrer"
                          onClick={(e) => e.stopPropagation()}
                          className="inline-flex items-center gap-1 font-medium text-[#2563EB]"
                        >
                          <span>Visit website</span>
                          <ExternalLink className="h-3 w-3" aria-hidden="true" />
                        </a>
                      ) : (
                        <span>{c.website ? 'Invalid URL' : '—'}</span>
                      )}
                    </p>
                  </div>

                  <p className="mt-3 text-xs text-[#64748B]">
                    {c.applicationCount ?? 0} applications · Registered {formatShortDate(c.createdAt)}
                  </p>
                </Card>
              );
            })}
          </div>

          <Pagination
            variant="light"
            currentPage={page}
            totalPages={companiesPage.totalPages}
            pageSize={pageSize}
            totalElements={companiesPage.totalElements}
            loading={loading}
            onPageChange={(nextPage) => setPage(nextPage)}
            onPageSizeChange={(nextSize) => {
              setPage(0);
              setPageSize(nextSize);
            }}
          />
        </>
      )}
    </div>
  );
};

export default React.memo(ManageCompanies);
