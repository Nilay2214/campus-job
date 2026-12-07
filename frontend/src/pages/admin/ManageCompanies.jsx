import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Building2, ExternalLink, Globe, MapPin, Search } from 'lucide-react';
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
} from '../../utils/adminDashboardUtils';

const VALID_ORIGINS = ['GENUINE', 'DEMO'];
const ORIGIN_OPTIONS = [
  { value: '', label: 'All Origins' },
  { value: 'GENUINE', label: 'Genuine Companies' },
  { value: 'DEMO', label: 'Demo Companies' },
];

const ManageCompanies = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const urlSearch = searchParams.get('search') ?? '';

  const originFilter = useMemo(() => {
    const raw = String(searchParams.get('origin') ?? '').trim().toUpperCase();
    return VALID_ORIGINS.includes(raw) ? raw : '';
  }, [searchParams]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [companies, setCompanies] = useState([]);
  const [search, setSearch] = useState(urlSearch);
  const [sortBy, setSortBy] = useState('createdDesc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  useEffect(() => {
    setSearch(urlSearch);
    setPage(0);
  }, [urlSearch]);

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
      const data = await adminService.getAdminCompanies();
      if (!mountedRef.current || seqRef.current !== seq) return;
      setCompanies(Array.isArray(data) ? data : []);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load companies'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const updateOriginFilter = useCallback(
    (nextOrigin) => {
      const normalized = String(nextOrigin ?? '').trim().toUpperCase();
      const next = new URLSearchParams(searchParams);
      if (VALID_ORIGINS.includes(normalized)) {
        next.set('origin', normalized);
      } else {
        next.delete('origin');
      }
      setSearchParams(next, { replace: true });
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const filteredAndSorted = useMemo(() => {
    const q = search.trim().toLowerCase();
    const list = companies.filter((c) => {
      const matchesOrigin =
        !originFilter ||
        (originFilter === 'DEMO' && Boolean(c.demoData)) ||
        (originFilter === 'GENUINE' && !c.demoData);
      if (!matchesOrigin) return false;
      if (!q) return true;
      return (
        String(c.name ?? '').toLowerCase().includes(q) ||
        String(c.industry ?? '').toLowerCase().includes(q) ||
        String(c.location ?? '').toLowerCase().includes(q) ||
        String(c.recruiterEmail ?? '').toLowerCase().includes(q)
      );
    });

    const sorted = [...list];
    sorted.sort((a, b) => {
      if (sortBy === 'jobsDesc') return Number(b.jobCount ?? 0) - Number(a.jobCount ?? 0);
      if (sortBy === 'nameAsc') return String(a.name ?? '').localeCompare(String(b.name ?? ''));
      const ta = a.createdAt ? new Date(a.createdAt).getTime() : 0;
      const tb = b.createdAt ? new Date(b.createdAt).getTime() : 0;
      return tb - ta;
    });
    return sorted;
  }, [companies, search, sortBy, originFilter]);

  const totalElements = filteredAndSorted.length;
  const totalPages = Math.max(1, Math.ceil(totalElements / pageSize));
  const safePage = Math.min(page, totalPages - 1);
  const paginatedCompanies = useMemo(
    () => filteredAndSorted.slice(safePage * pageSize, (safePage + 1) * pageSize),
    [filteredAndSorted, safePage, pageSize]
  );

  if (loading) {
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

  if (error) {
    return (
      <div className="mx-auto max-w-3xl">
        <Alert
          variant="danger"
          title="Error loading companies"
          action={
            <Button variant="outline" size="sm" onClick={load}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Building2 className="h-4 w-4" aria-hidden="true" />
            </span>
            <Badge variant="neutral">{companies.length} Registered</Badge>
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Manage Companies
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Review all registered recruiting organizations, websites, owners, and job counts.
          </p>
        </div>
      </header>

      {/* Search & Sort */}
      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-12 sm:items-end">
          <div className="sm:col-span-8">
            <Input
              id="admin-company-search"
              label="Search Companies"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
              placeholder="Search by name, industry, location, or recruiter email..."
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="sm:col-span-4">
            <Select
              id="admin-company-sort"
              label="Sort By"
              value={sortBy}
              onChange={(e) => {
                setSortBy(e.target.value);
                setPage(0);
              }}
              className="min-h-[44px]"
            >
              <option value="createdDesc">Newest Registered</option>
              <option value="jobsDesc">Most Jobs Posted</option>
              <option value="nameAsc">Company Name (A–Z)</option>
            </Select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-2 border-t border-[#E2E8F0] pt-4">
          <span className="text-xs font-medium text-[#64748B]">Origin:</span>
          {ORIGIN_OPTIONS.map((o) => {
            const active = originFilter === o.value;
            return (
              <button
                key={o.value || 'ALL_COMPANY_ORIGINS'}
                type="button"
                aria-pressed={active}
                onClick={() => updateOriginFilter(o.value)}
                className={`rounded-[8px] border px-3 py-1.5 text-xs font-semibold transition-colors ${
                  active
                    ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                    : 'border-[#E2E8F0] bg-white text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A]'
                }`}
              >
                {o.label}
              </button>
            );
          })}
        </div>
      </Card>

      {/* Companies Table / Cards */}
      {totalElements === 0 ? (
        <EmptyState
          icon={Building2}
          title="No companies found"
          description="No registered companies match your current search filter."
          actionLabel={search ? 'Clear Search' : undefined}
          onAction={() => {
            setSearch('');
            setPage(0);
            if (searchParams.has('search')) {
              const next = new URLSearchParams(searchParams);
              next.delete('search');
              setSearchParams(next, { replace: true });
            }
          }}
        />
      ) : (
        <>
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">Company</th>
                    <th className="px-4 py-3.5">Industry</th>
                    <th className="px-4 py-3.5">Location</th>
                    <th className="px-4 py-3.5">Website</th>
                    <th className="px-4 py-3.5">Recruiter</th>
                    <th className="px-4 py-3.5">Jobs</th>
                    <th className="px-5 py-3.5 text-right">Registered</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {paginatedCompanies.map((c) => {
                    const safeWebsite = getSafeExternalUrl(c.website);
                    return (
                      <tr key={c.id} className="hover:bg-[#F8FAFC]">
                        <td className="px-5 py-4">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-semibold text-[#0F172A]">{c.name}</span>
                            {c.demoData ? <Badge variant="neutral">Demo</Badge> : null}
                          </div>
                          {c.companySize ? (
                            <p className="mt-0.5 text-xs text-[#64748B]">{c.companySize}</p>
                          ) : null}
                        </td>
                        <td className="px-4 py-4 text-xs text-[#64748B]">{c.industry || '—'}</td>
                        <td className="px-4 py-4 text-xs text-[#0F172A]">{c.location || '—'}</td>
                        <td className="px-4 py-4 text-xs">
                          {safeWebsite ? (
                            <a
                              href={safeWebsite}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="inline-flex items-center gap-1 font-medium text-[#2563EB] hover:text-[#1D4ED8]"
                            >
                              <span>Visit</span>
                              <ExternalLink className="h-3 w-3" aria-hidden="true" />
                            </a>
                          ) : (
                            <span className="text-[#64748B]">
                              {c.website ? 'Invalid URL' : '—'}
                            </span>
                          )}
                        </td>
                        <td className="px-4 py-4 text-xs text-[#64748B]">
                          {c.recruiterEmail || '—'}
                        </td>
                        <td className="px-4 py-4">
                          <Badge variant="information">{c.jobCount}</Badge>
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
            {paginatedCompanies.map((c) => {
              const safeWebsite = getSafeExternalUrl(c.website);
              return (
                <Card key={c.id} className="p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <h2 className="truncate text-base font-semibold text-[#0F172A]">{c.name}</h2>
                        {c.demoData ? <Badge variant="neutral">Demo</Badge> : null}
                      </div>
                      <p className="mt-0.5 truncate text-xs text-[#64748B]">
                        {c.industry || 'Industry not specified'}
                      </p>
                    </div>
                    <Badge variant="information" className="shrink-0">
                      {c.jobCount} Jobs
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
                    Registered {formatShortDate(c.createdAt)}
                  </p>
                </Card>
              );
            })}
          </div>

          <Pagination
            variant="light"
            currentPage={safePage}
            totalPages={totalPages}
            pageSize={pageSize}
            totalElements={totalElements}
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
