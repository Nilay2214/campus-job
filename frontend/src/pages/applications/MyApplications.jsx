import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  Briefcase,
  Building2,
  Calendar,
  CheckCircle2,
  ClipboardList,
  Clock,
  MapPin,
  Sparkles,
  XCircle,
} from 'lucide-react';
import applicationService from '../../services/applicationService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Skeleton from '../../components/ui/Skeleton';
import {
  computeApplicationMetrics,
  extractSectionError,
  formatSalaryRange,
  formatShortDate,
  getApplicationStatusMeta,
  normalizeApplicationRecord,
} from '../../utils/studentDashboardUtils';

const STATUS_ICONS = {
  PENDING: Clock,
  SHORTLISTED: Sparkles,
  SELECTED: CheckCircle2,
  REJECTED: XCircle,
};

const FILTER_TABS = [
  { key: 'ALL', label: 'All' },
  { key: 'PENDING', label: 'Pending' },
  { key: 'SHORTLISTED', label: 'Shortlisted' },
  { key: 'SELECTED', label: 'Selected' },
  { key: 'REJECTED', label: 'Rejected' },
];

const VALID_STATUS_FILTERS = ['PENDING', 'SHORTLISTED', 'SELECTED', 'REJECTED'];

const MyApplications = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [applications, setApplications] = useState([]);
  const [withdrawingId, setWithdrawingId] = useState(null);
  const [withdrawTarget, setWithdrawTarget] = useState(null);

  const activeFilter = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_STATUS_FILTERS.includes(raw) ? raw : 'ALL';
  }, [searchParams]);

  const handleFilterChange = useCallback(
    (nextStatus) => {
      const normalized = String(nextStatus ?? '').trim().toUpperCase();
      const next = new URLSearchParams(searchParams);
      if (!normalized || normalized === 'ALL' || !VALID_STATUS_FILTERS.includes(normalized)) {
        next.delete('status');
      } else {
        next.set('status', normalized);
      }
      setSearchParams(next);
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

  useEffect(() => {
    if (!withdrawTarget || withdrawingId) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        setWithdrawTarget(null);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [withdrawTarget, withdrawingId]);

  const fetchApplications = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');

    try {
      const data = await applicationService.getMyApplications();
      if (!mountedRef.current || seqRef.current !== seq) return;
      const list = Array.isArray(data) ? data : data?.content ?? data?.items ?? [];
      setApplications(list);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load applications'));
      setApplications([]);
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    fetchApplications();
  }, [fetchApplications]);

  const withdrawSupported = useMemo(
    () => typeof applicationService?.withdrawApplication === 'function',
    []
  );

  const onConfirmWithdraw = async () => {
    const applicationId = withdrawTarget?.id;
    if (!applicationId || withdrawingId) return;
    setWithdrawingId(applicationId);
    try {
      await applicationService.withdrawApplication(applicationId);
      if (!mountedRef.current) return;
      setWithdrawTarget(null);
      toast.success('Application withdrawn');
      await fetchApplications();
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to withdraw application'));
      }
    } finally {
      if (mountedRef.current) {
        setWithdrawingId(null);
      }
    }
  };

  const normalizedApps = useMemo(() => {
    const list = (Array.isArray(applications) ? applications : [])
      .map(normalizeApplicationRecord)
      .filter(Boolean);

    list.sort((a, b) => {
      const ta = a.appliedAt ? new Date(a.appliedAt).getTime() : 0;
      const tb = b.appliedAt ? new Date(b.appliedAt).getTime() : 0;
      return (Number.isFinite(tb) ? tb : 0) - (Number.isFinite(ta) ? ta : 0);
    });
    return list;
  }, [applications]);

  const metrics = useMemo(() => computeApplicationMetrics(applications), [applications]);

  const filteredApps = useMemo(() => {
    if (activeFilter === 'ALL') return normalizedApps;
    return normalizedApps.filter((app) => app.status === activeFilter);
  }, [normalizedApps, activeFilter]);

  const countForTab = (key) => {
    if (key === 'ALL') return metrics.total;
    if (key === 'PENDING') return metrics.pending;
    if (key === 'SHORTLISTED') return metrics.shortlisted;
    if (key === 'SELECTED') return metrics.selected;
    if (key === 'REJECTED') return metrics.rejected;
    return 0;
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 md:flex-row md:items-center md:justify-between">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <ClipboardList className="h-4 w-4" aria-hidden="true" />
            </span>
            {!loading && !error ? (
              <Badge variant="neutral">{metrics.total} Total</Badge>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            My Applications
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Track your job applications and review current recruiter decisions.
          </p>
        </div>

        <Button
          type="button"
          variant="primary"
          onClick={() => navigate('/jobs')}
          className="min-h-[42px] w-full shrink-0 md:w-auto"
        >
          <Briefcase className="h-4 w-4" aria-hidden="true" />
          <span>Explore Jobs</span>
        </Button>
      </header>

      {loading ? (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2" role="status" aria-label="Loading applications">
          {[1, 2, 3, 4].map((idx) => (
            <Skeleton key={idx} className="h-48 w-full rounded-[12px]" />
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
      ) : normalizedApps.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title="No Applications Yet"
          description="You haven't applied for any jobs yet. Browse active campus openings to get started."
          actionLabel="Explore Jobs"
          onAction={() => navigate('/jobs')}
        />
      ) : (
        <>
          {/* Filter Tabs */}
          <div
            role="tablist"
            aria-label="Filter applications by status"
            className="flex flex-wrap gap-2"
          >
            {FILTER_TABS.map((tab) => {
              const isSelected = activeFilter === tab.key;
              const count = countForTab(tab.key);
              return (
                <button
                  key={tab.key}
                  type="button"
                  role="tab"
                  aria-selected={isSelected}
                  onClick={() => handleFilterChange(tab.key)}
                  className={`inline-flex min-h-[38px] items-center gap-2 rounded-[10px] border px-3.5 py-1.5 text-xs font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30 ${
                    isSelected
                      ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                      : 'border-[#E2E8F0] bg-white text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A]'
                  }`}
                >
                  <span>{tab.label}</span>
                  <span
                    className={`rounded-full px-1.5 py-0.5 text-[11px] ${
                      isSelected ? 'bg-white text-[#2563EB]' : 'bg-[#F8FAFC] text-[#64748B]'
                    }`}
                  >
                    {count}
                  </span>
                </button>
              );
            })}
          </div>

          {filteredApps.length === 0 ? (
            <EmptyState
              icon={ClipboardList}
              title={`No ${activeFilter.toLowerCase()} applications`}
              description="There are no applications matching the selected status filter."
              actionLabel="Show All Applications"
              onAction={() => handleFilterChange('ALL')}
            />
          ) : (
            <section aria-label="Applications list">
              <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                {filteredApps.map((app, idx) => {
                  const statusMeta = getApplicationStatusMeta(app.status);
                  const StatusIcon = STATUS_ICONS[app.status] || Clock;
                  const salaryText = formatSalaryRange(app.salaryMin, app.salaryMax);
                  const isPending = app.status === 'PENDING';
                  const isWithdrawing =
                    withdrawingId != null && String(withdrawingId) === String(app.id);

                  return (
                    <Card
                      key={app.id ?? `${app.jobId}-${idx}`}
                      variant="interactive"
                      className="flex h-full flex-col justify-between p-5"
                      aria-label={`Application: ${app.title}`}
                    >
                      <div>
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <div className="flex items-center gap-1.5 text-xs font-medium text-[#64748B]">
                              <Building2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                              <span className="truncate">{app.companyName}</span>
                            </div>
                            <h2 className="mt-1 truncate text-base font-semibold text-[#0F172A] sm:text-lg">
                              {app.title}
                            </h2>
                          </div>

                          <Badge variant={statusMeta.variant} className="shrink-0">
                            <StatusIcon className="h-3 w-3" aria-hidden="true" />
                            <span>{statusMeta.label}</span>
                          </Badge>
                        </div>

                        {app.isPractice ? (
                          <div className="mt-2.5 flex flex-wrap items-center gap-2 rounded-[8px] border border-amber-200 bg-amber-50/70 px-2.5 py-1.5 text-[11px] font-medium text-amber-900">
                            <span>Practice application — not an actual recruitment process</span>
                          </div>
                        ) : null}

                        <div className="mt-4 grid grid-cols-1 gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3 text-xs text-[#64748B] sm:grid-cols-2">
                          <div className="flex items-center gap-1.5 min-w-0">
                            <MapPin className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                            <span className="truncate text-[#0F172A]">{app.location || '—'}</span>
                          </div>
                          <div className="flex items-center gap-1.5 min-w-0">
                            <Calendar className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                            <span className="truncate">Applied {formatShortDate(app.appliedAt)}</span>
                          </div>
                          <div>
                            <span>Salary: </span>
                            <span className="font-medium text-[#0F172A]">
                              {salaryText || 'Not disclosed'}
                            </span>
                          </div>
                          <div>
                            <span>Experience: </span>
                            <span className="font-medium text-[#0F172A]">
                              {app.experience || '—'}
                            </span>
                          </div>
                        </div>
                      </div>

                      <div className="mt-4 flex flex-col gap-2 border-t border-[#E2E8F0] pt-4 sm:flex-row sm:items-center">
                        <Button
                          type="button"
                          variant="primary"
                          size="sm"
                          disabled={!app.jobId}
                          onClick={() => app.jobId && navigate(`/jobs/${app.jobId}`)}
                          className="min-h-[38px] flex-1"
                          aria-label="View Job"
                        >
                          View Job
                        </Button>

                        {withdrawSupported && isPending ? (
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            loading={isWithdrawing}
                            disabled={Boolean(withdrawingId)}
                            onClick={() =>
                              setWithdrawTarget({
                                id: app.id,
                                title: app.title,
                                companyName: app.companyName,
                              })
                            }
                            className="min-h-[38px]"
                            aria-label="Withdraw"
                          >
                            {isWithdrawing ? 'Withdrawing...' : 'Withdraw'}
                          </Button>
                        ) : null}
                      </div>
                    </Card>
                  );
                })}
              </div>
            </section>
          )}
        </>
      )}

      {withdrawTarget ? (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="withdraw-modal-title"
          aria-describedby="withdraw-modal-description"
        >
          <div className="w-full max-w-md rounded-[12px] border border-[#E2E8F0] bg-white p-6 shadow-xl">
            <h2 id="withdraw-modal-title" className="text-lg font-semibold text-[#0F172A]">
              Withdraw Application?
            </h2>
            <p
              id="withdraw-modal-description"
              className="mt-2 text-sm leading-6 text-[#64748B]"
            >
              Are you sure you want to withdraw your application for{' '}
              <span className="font-semibold text-[#0F172A]">{withdrawTarget.title}</span>
              {withdrawTarget.companyName ? (
                <>
                  {' '}
                  at <span className="font-semibold text-[#0F172A]">{withdrawTarget.companyName}</span>
                </>
              ) : null}
              ? This action cannot simply be undone and removes your submission from the recruiter&apos;s
              queue.
            </p>
            <div className="mt-6 flex flex-col-reverse gap-2.5 sm:flex-row sm:justify-end">
              <Button
                type="button"
                variant="outline"
                onClick={() => setWithdrawTarget(null)}
                disabled={Boolean(withdrawingId)}
              >
                Keep Application
              </Button>
              <Button
                type="button"
                variant="danger"
                loading={Boolean(withdrawingId)}
                disabled={Boolean(withdrawingId)}
                onClick={onConfirmWithdraw}
              >
                {withdrawingId ? 'Withdrawing...' : 'Confirm Withdrawal'}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
};

export default React.memo(MyApplications);
