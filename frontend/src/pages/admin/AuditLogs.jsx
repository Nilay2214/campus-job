import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowDownUp,
  Clock,
  RefreshCw,
  ScrollText,
  Search,
  User,
} from 'lucide-react';
import adminService from '../../services/adminService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import EmptyState from '../../components/ui/EmptyState';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import Pagination from '../../components/jobs/Pagination';
import {
  extractSectionError,
  formatDateTime,
  getAuditActionVariant,
} from '../../utils/adminDashboardUtils';
import { getAuditTargetRoute } from '../../utils/adminNavigation';

const ACTION_FILTERS = [
  { value: 'ALL', label: 'All Events' },
  { value: 'CREATE', label: 'Create / Register' },
  { value: 'UPDATE', label: 'Updates / Status' },
  { value: 'DELETE', label: 'Disable / Delete' },
  { value: 'LOGIN', label: 'Auth / Login' },
];

const DEFAULT_PAGE_SIZE = 15;

const matchesActionCategory = (action, filter) => {
  if (filter === 'ALL') return true;
  const a = String(action ?? '').toUpperCase();
  if (filter === 'CREATE') return a.includes('CREATE') || a.includes('ENABLE') || a.includes('REGISTER') || a.includes('POST');
  if (filter === 'UPDATE') return a.includes('UPDATE') || a.includes('STATUS') || a.includes('EDIT');
  if (filter === 'DELETE') return a.includes('DELETE') || a.includes('DISABLE') || a.includes('FAIL');
  if (filter === 'LOGIN') return a.includes('LOGIN') || a.includes('AUTH') || a.includes('PASSWORD');
  return true;
};

const AuditLogs = () => {
  const navigate = useNavigate();
  const [logs, setLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');

  const [search, setSearch] = useState('');
  const [actionFilter, setActionFilter] = useState('ALL');
  const [sortOrder, setSortOrder] = useState('newest');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadLogs = useCallback(async ({ isRefresh = false } = {}) => {
    const seq = ++seqRef.current;
    if (isRefresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }
    setError('');
    try {
      const data = await adminService.getAdminAuditLogs();
      if (!mountedRef.current || seqRef.current !== seq) return;
      setLogs(Array.isArray(data) ? data : []);
    } catch (err) {
      if (!mountedRef.current || seqRef.current !== seq) return;
      if (err?.status === 401) return;
      setError(extractSectionError(err, 'Failed to load audit logs'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  }, []);

  useEffect(() => {
    loadLogs();
  }, [loadLogs]);

  const filteredLogs = useMemo(() => {
    const q = search.trim().toLowerCase();
    const list = logs.filter((log) => {
      if (!matchesActionCategory(log?.action, actionFilter)) return false;
      if (!q) return true;
      const haystack = `${log?.action || ''} ${log?.actor || ''} ${log?.subject || ''} ${log?.details || ''}`.toLowerCase();
      return haystack.includes(q);
    });

    return [...list].sort((a, b) => {
      const tA = new Date(a?.timestamp || 0).getTime();
      const tB = new Date(b?.timestamp || 0).getTime();
      return sortOrder === 'oldest' ? tA - tB : tB - tA;
    });
  }, [logs, search, actionFilter, sortOrder]);

  useEffect(() => {
    setPage(0);
  }, [search, actionFilter, sortOrder, pageSize]);

  const totalPages = Math.max(1, Math.ceil(filteredLogs.length / pageSize));
  const safePage = Math.min(page, totalPages - 1);
  const paginatedLogs = useMemo(
    () => filteredLogs.slice(safePage * pageSize, (safePage + 1) * pageSize),
    [filteredLogs, safePage, pageSize]
  );

  const resetFilters = () => {
    setSearch('');
    setActionFilter('ALL');
    setSortOrder('newest');
    setPage(0);
  };

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading audit logs">
        <h1 className="sr-only">Audit Logs</h1>
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <Skeleton className="h-20 w-full rounded-[12px]" />
        <div className="space-y-3">
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-24 rounded-[12px]" />
          ))}
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:flex-row sm:items-center sm:justify-between sm:p-6">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-xs font-medium text-[#2563EB]">
            <ScrollText className="h-4 w-4" aria-hidden="true" />
            <span>Security &amp; Compliance</span>
          </div>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-[#0F172A]">Audit Logs</h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Platform activity stream across registrations, job postings, and application updates.
          </p>
        </div>

        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={resetFilters}
            className="rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
          >
            <Badge variant="neutral">{logs.length} total events</Badge>
          </button>
          <Button
            variant="outline"
            size="sm"
            loading={refreshing}
            onClick={() => loadLogs({ isRefresh: true })}
          >
            <RefreshCw className="h-4 w-4" aria-hidden="true" />
            <span>Refresh</span>
          </Button>
        </div>
      </header>

      {error ? (
        <Alert
          variant="danger"
          title="Unable to load audit logs"
          action={
            <Button variant="outline" size="sm" onClick={() => loadLogs()}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      ) : null}

      {/* Filter bar */}
      <Card className="p-4 sm:p-5">
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-12 lg:items-end">
          <div className="lg:col-span-6">
            <Input
              label="Search audit events"
              placeholder="Filter by actor, action, subject, or details..."
              leftIcon={<Search className="h-4 w-4" aria-hidden="true" />}
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <div className="lg:col-span-3">
            <Select
              label="Sort order"
              value={sortOrder}
              onChange={(e) => setSortOrder(e.target.value)}
            >
              <option value="newest">Newest first</option>
              <option value="oldest">Oldest first</option>
            </Select>
          </div>
          <div className="flex items-center justify-between gap-2 lg:col-span-3 lg:justify-end">
            <span className="inline-flex items-center gap-1.5 text-xs text-[#64748B]">
              <ArrowDownUp className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Showing {filteredLogs.length} matching</span>
            </span>
            {search || actionFilter !== 'ALL' || sortOrder !== 'newest' ? (
              <Button variant="ghost" size="sm" onClick={resetFilters}>
                Clear
              </Button>
            ) : null}
          </div>
        </div>

        <div className="mt-4 flex flex-wrap gap-2" role="group" aria-label="Filter by event category">
          {ACTION_FILTERS.map((f) => {
            const active = actionFilter === f.value;
            return (
              <button
                key={f.value}
                type="button"
                onClick={() => setActionFilter(f.value)}
                aria-pressed={active}
                className={`rounded-full border px-3 py-1.5 text-xs font-medium transition-colors ${
                  active
                    ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                    : 'border-[#E2E8F0] bg-white text-[#64748B] hover:border-[#CBD5E1] hover:text-[#0F172A]'
                }`}
              >
                {f.label}
              </button>
            );
          })}
        </div>
      </Card>

      {/* Log entries */}
      {filteredLogs.length === 0 ? (
        <Card className="p-6">
          <EmptyState
            icon={ScrollText}
            title={logs.length === 0 ? 'No audit events recorded' : 'No matching audit events'}
            description={
              logs.length === 0
                ? 'Audit log activity will appear as users interact with the platform.'
                : 'Try clearing your search term or selecting a broader event category.'
            }
            actionLabel={logs.length > 0 ? 'Reset Filters' : undefined}
            onAction={logs.length > 0 ? resetFilters : undefined}
          />
        </Card>
      ) : (
        <div className="space-y-3">
          {paginatedLogs.map((log, index) => {
            const targetUrl = getAuditTargetRoute(log);
            const hasTarget = Boolean(log?.targetId && targetUrl !== '/admin/audit-logs');
            return (
              <Card
                key={`${log?.timestamp || 'ts'}-${log?.action || 'act'}-${index}`}
                onClick={hasTarget ? () => navigate(targetUrl) : undefined}
                tabIndex={hasTarget ? 0 : undefined}
                onKeyDown={
                  hasTarget
                    ? (e) => {
                        if (e.key === 'Enter' || e.key === ' ') {
                          e.preventDefault();
                          navigate(targetUrl);
                        }
                      }
                    : undefined
                }
                className={`p-4 sm:p-5 ${
                  hasTarget
                    ? 'cursor-pointer transition-colors hover:border-slate-300 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]'
                    : ''
                }`}
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge variant={getAuditActionVariant(log?.action)}>
                        {log?.action || 'EVENT'}
                      </Badge>
                      <span className="inline-flex items-center gap-1.5 text-xs text-[#64748B]">
                        <User className="h-3.5 w-3.5" aria-hidden="true" />
                        <span className="break-all font-medium text-[#0F172A]">
                          {log?.actor || 'System'}
                        </span>
                      </span>
                    </div>

                    <p className="break-words text-sm font-semibold text-[#0F172A]">
                      {log?.subject || 'Platform event'}
                    </p>
                    {log?.details ? (
                      <p className="break-words text-sm text-[#64748B]">{log.details}</p>
                    ) : null}
                  </div>

                  <div className="flex shrink-0 items-center gap-1.5 text-xs text-[#64748B]">
                    <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>{formatDateTime(log?.timestamp)}</span>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      {filteredLogs.length > 0 ? (
        <Pagination
          variant="light"
          currentPage={safePage}
          totalPages={totalPages}
          pageSize={pageSize}
          totalElements={filteredLogs.length}
          loading={loading}
          onPageChange={setPage}
          onPageSizeChange={(nextSize) => setPageSize(nextSize)}
        />
      ) : null}
    </div>
  );
};

export default AuditLogs;
