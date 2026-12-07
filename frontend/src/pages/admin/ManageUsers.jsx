import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import { Search, ShieldAlert, UserX, Users as UsersIcon } from 'lucide-react';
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
  getRoleBadgeVariant,
} from '../../utils/adminDashboardUtils';

const ROLE_OPTIONS = ['', 'STUDENT', 'RECRUITER', 'ADMIN'];
const VALID_ROLES = ['STUDENT', 'RECRUITER', 'ADMIN'];
const VALID_STATUSES = ['ACTIVE', 'DISABLED'];
const ORIGIN_OPTIONS = [
  { value: '', label: 'All Origins' },
  { value: 'GENUINE', label: 'Genuine Users' },
  { value: 'DEMO', label: 'Demo Accounts' },
];
const VALID_ORIGINS = ['GENUINE', 'DEMO'];

const ManageUsers = () => {
  const [searchParams, setSearchParams] = useSearchParams();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [users, setUsers] = useState([]);

  const [search, setSearch] = useState('');
  const [sortBy, setSortBy] = useState('idDesc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  const roleFilter = useMemo(() => {
    const raw = String(searchParams.get('role') ?? '').trim().toUpperCase();
    return VALID_ROLES.includes(raw) ? raw : '';
  }, [searchParams]);

  const statusFilter = useMemo(() => {
    const raw = String(searchParams.get('status') ?? '').trim().toUpperCase();
    return VALID_STATUSES.includes(raw) ? raw : '';
  }, [searchParams]);

  const originFilter = useMemo(() => {
    const raw = String(searchParams.get('origin') ?? '').trim().toUpperCase();
    return VALID_ORIGINS.includes(raw) ? raw : '';
  }, [searchParams]);

  useEffect(() => {
    setPage(0);
  }, [roleFilter, statusFilter, originFilter]);

  const updateUserFilters = useCallback(
    ({ role, status, origin }) => {
      const next = new URLSearchParams(searchParams);
      if (role !== undefined) {
        const normalizedRole = String(role ?? '').trim().toUpperCase();
        if (VALID_ROLES.includes(normalizedRole)) {
          next.set('role', normalizedRole);
        } else {
          next.delete('role');
        }
      }
      if (status !== undefined) {
        const normalizedStatus = String(status ?? '').trim().toUpperCase();
        if (VALID_STATUSES.includes(normalizedStatus)) {
          next.set('status', normalizedStatus);
        } else {
          next.delete('status');
        }
      }
      if (origin !== undefined) {
        const normalizedOrigin = String(origin ?? '').trim().toUpperCase();
        if (VALID_ORIGINS.includes(normalizedOrigin)) {
          next.set('origin', normalizedOrigin);
        } else {
          next.delete('origin');
        }
      }
      setSearchParams(next);
      setPage(0);
    },
    [searchParams, setSearchParams]
  );

  const [confirmTarget, setConfirmTarget] = useState(null);
  const [toggling, setToggling] = useState(false);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    if (!confirmTarget || toggling) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') setConfirmTarget(null);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [confirmTarget, toggling]);

  const load = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const data = await adminService.getAdminUsers();
      if (!mountedRef.current || seqRef.current !== seq) return;
      setUsers(Array.isArray(data) ? data : []);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load users'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const filteredAndSorted = useMemo(() => {
    const q = search.trim().toLowerCase();
    const list = users.filter((u) => {
      const matchesRole = !roleFilter || String(u.role).toUpperCase() === roleFilter;
      const matchesStatus =
        !statusFilter ||
        (statusFilter === 'ACTIVE' && Boolean(u.enabled)) ||
        (statusFilter === 'DISABLED' && !u.enabled);
      const matchesOrigin =
        !originFilter ||
        (originFilter === 'DEMO' && Boolean(u.demoData)) ||
        (originFilter === 'GENUINE' && !u.demoData);
      const matchesSearch =
        !q ||
        String(u.email ?? '').toLowerCase().includes(q) ||
        String(u.fullName ?? '').toLowerCase().includes(q) ||
        String(u.id ?? '').includes(q);
      return matchesRole && matchesStatus && matchesOrigin && matchesSearch;
    });

    const sorted = [...list];
    sorted.sort((a, b) => {
      if (sortBy === 'emailAsc') {
        return String(a.email ?? '').localeCompare(String(b.email ?? ''));
      }
      if (sortBy === 'createdDesc') {
        const ta = a.createdAt ? new Date(a.createdAt).getTime() : 0;
        const tb = b.createdAt ? new Date(b.createdAt).getTime() : 0;
        return tb - ta;
      }
      if (sortBy === 'idAsc') return Number(a.id ?? 0) - Number(b.id ?? 0);
      return Number(b.id ?? 0) - Number(a.id ?? 0);
    });
    return sorted;
  }, [users, search, roleFilter, statusFilter, originFilter, sortBy]);

  const totalElements = filteredAndSorted.length;
  const totalPages = Math.max(1, Math.ceil(totalElements / pageSize));
  const safePage = Math.min(page, totalPages - 1);
  const paginatedUsers = useMemo(
    () => filteredAndSorted.slice(safePage * pageSize, (safePage + 1) * pageSize),
    [filteredAndSorted, safePage, pageSize]
  );

  const confirmToggle = (u, enabled) => {
    setConfirmTarget({ user: u, enabled });
  };

  const applyToggle = async () => {
    if (!confirmTarget || toggling) return;
    const { user, enabled } = confirmTarget;
    setToggling(true);
    try {
      await adminService.updateUserStatus(user.id, enabled);
      if (!mountedRef.current) return;
      toast.success(`${user.email} ${enabled ? 'enabled' : 'disabled'}`);
      setUsers((prev) => prev.map((u) => (u.id === user.id ? { ...u, enabled } : u)));
      setConfirmTarget(null);
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to update user status'));
      }
    } finally {
      if (mountedRef.current) {
        setToggling(false);
      }
    }
  };

  if (loading) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading users">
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
          title="Error loading users"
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
              <UsersIcon className="h-4 w-4" aria-hidden="true" />
            </span>
            <Badge variant="neutral">{users.length} Registered</Badge>
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Manage Users
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Inspect user accounts, filter by role or status, and enable or disable access.
          </p>
        </div>
      </header>

      {/* Search & Filters */}
      <Card className="p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-12 md:items-end">
          <div className="md:col-span-5">
            <Input
              id="admin-user-search"
              label="Search Users"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
              placeholder="Search by email or ID..."
              leftIcon={<Search className="h-4 w-4" />}
            />
          </div>

          <div className="md:col-span-3">
            <Select
              id="admin-user-status"
              label="Account Status"
              value={statusFilter}
              onChange={(e) => updateUserFilters({ status: e.target.value })}
              className="min-h-[44px]"
            >
              <option value="">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="DISABLED">Disabled</option>
            </Select>
          </div>

          <div className="md:col-span-4">
            <Select
              id="admin-user-sort"
              label="Sort By"
              value={sortBy}
              onChange={(e) => {
                setSortBy(e.target.value);
                setPage(0);
              }}
              className="min-h-[44px]"
            >
              <option value="idDesc">ID (Newest First)</option>
              <option value="idAsc">ID (Oldest First)</option>
              <option value="createdDesc">Registration Date</option>
              <option value="emailAsc">Email (A–Z)</option>
            </Select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-[#E2E8F0] pt-4">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-[#64748B]">Role:</span>
            {ROLE_OPTIONS.map((r) => {
              const active = roleFilter === r;
              return (
                <button
                  key={r || 'ALL'}
                  type="button"
                  aria-pressed={active}
                  onClick={() => updateUserFilters({ role: r })}
                  className={`rounded-[8px] border px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'border-[#2563EB] bg-[#EFF6FF] text-[#2563EB]'
                      : 'border-[#E2E8F0] bg-white text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A]'
                  }`}
                >
                  {r || 'ALL'}
                </button>
              );
            })}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-[#64748B]">Origin:</span>
            {ORIGIN_OPTIONS.map((o) => {
              const active = originFilter === o.value;
              return (
                <button
                  key={o.value || 'ALL_ORIGINS'}
                  type="button"
                  aria-pressed={active}
                  onClick={() => updateUserFilters({ origin: o.value })}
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
        </div>
      </Card>

      {/* Users List */}
      {totalElements === 0 ? (
        <EmptyState
          icon={UserX}
          title="No users found"
          description="No registered users match your current search or filter selection."
          actionLabel={search || roleFilter || statusFilter || originFilter ? 'Clear Filters' : undefined}
          onAction={() => {
            setSearch('');
            updateUserFilters({ role: '', status: '', origin: '' });
          }}
        />
      ) : (
        <>
          {/* Desktop Table */}
          <Card className="hidden overflow-hidden lg:block">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] bg-[#F8FAFC] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                    <th className="px-5 py-3.5">ID</th>
                    <th className="px-4 py-3.5">Email</th>
                    <th className="px-4 py-3.5">Role</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5">Registered</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {paginatedUsers.map((u) => {
                    const isProtectedAdmin =
                      String(u.role).toUpperCase() === 'ADMIN' && Boolean(u.enabled);
                    return (
                      <tr key={u.id} className="hover:bg-[#F8FAFC]">
                        <td className="px-5 py-4 text-xs font-medium text-[#64748B]">#{u.id}</td>
                        <td className="px-4 py-4">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-medium text-[#0F172A]">{u.email}</span>
                            {u.demoData ? <Badge variant="neutral">Demo</Badge> : null}
                          </div>
                          {u.fullName ? (
                            <p className="mt-0.5 text-xs text-[#64748B]">{u.fullName}</p>
                          ) : null}
                        </td>
                        <td className="px-4 py-4">
                          <Badge variant={getRoleBadgeVariant(u.role)}>{u.role}</Badge>
                        </td>
                        <td className="px-4 py-4">
                          <Badge variant={u.demoData ? 'neutral' : u.enabled ? 'success' : 'danger'}>
                            {u.demoData ? 'Demo (Locked)' : u.enabled ? 'Active' : 'Disabled'}
                          </Badge>
                        </td>
                        <td className="whitespace-nowrap px-4 py-4 text-xs text-[#64748B]">
                          {formatShortDate(u.createdAt)}
                        </td>
                        <td className="px-5 py-4 text-right">
                          <Button
                            variant={u.enabled ? 'danger' : 'primary'}
                            size="sm"
                            onClick={() => confirmToggle(u, !u.enabled)}
                            disabled={isProtectedAdmin || Boolean(u.demoData)}
                            title={
                              u.demoData
                                ? 'Demo accounts cannot authenticate'
                                : isProtectedAdmin
                                ? 'Cannot disable the last/active ADMIN account'
                                : u.enabled
                                ? 'Disable this user'
                                : 'Enable this user'
                            }
                          >
                            {u.demoData ? 'Locked' : u.enabled ? 'Disable' : 'Enable'}
                          </Button>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Mobile & Tablet Cards */}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:hidden">
            {paginatedUsers.map((u) => {
              const isProtectedAdmin =
                String(u.role).toUpperCase() === 'ADMIN' && Boolean(u.enabled);
              return (
                <Card key={u.id} className="p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <p className="text-xs font-medium text-[#64748B]">ID #{u.id}</p>
                        {u.demoData ? <Badge variant="neutral">Demo</Badge> : null}
                      </div>
                      <p className="mt-0.5 truncate text-sm font-semibold text-[#0F172A]">
                        {u.email}
                      </p>
                      {u.fullName ? (
                        <p className="truncate text-xs text-[#64748B]">{u.fullName}</p>
                      ) : null}
                    </div>
                    <Badge variant={u.demoData ? 'neutral' : u.enabled ? 'success' : 'danger'} className="shrink-0">
                      {u.demoData ? 'Demo (Locked)' : u.enabled ? 'Active' : 'Disabled'}
                    </Badge>
                  </div>

                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-3">
                    <div className="flex items-center gap-2">
                      <Badge variant={getRoleBadgeVariant(u.role)}>{u.role}</Badge>
                      <span className="text-xs text-[#64748B]">{formatShortDate(u.createdAt)}</span>
                    </div>

                    <Button
                      variant={u.enabled ? 'danger' : 'primary'}
                      size="sm"
                      onClick={() => confirmToggle(u, !u.enabled)}
                      disabled={isProtectedAdmin || Boolean(u.demoData)}
                    >
                      {u.demoData ? 'Locked' : u.enabled ? 'Disable' : 'Enable'}
                    </Button>
                  </div>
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

      {/* Confirmation Dialog */}
      {confirmTarget ? (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-[#0F172A]/45 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="confirm-title"
        >
          <Card className="w-full max-w-md p-6 shadow-xl">
            <div className="flex items-center gap-3">
              <span
                className={`inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-[10px] border ${
                  confirmTarget.enabled
                    ? 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]'
                    : 'border-amber-200 bg-amber-50 text-[#D97706]'
                }`}
              >
                <ShieldAlert className="h-5 w-5" aria-hidden="true" />
              </span>
              <h2 id="confirm-title" className="text-lg font-semibold text-[#0F172A]">
                {confirmTarget.enabled ? 'Enable User Account' : 'Disable User Account'}
              </h2>
            </div>

            <p className="mt-3 text-sm leading-6 text-[#64748B]">
              Are you sure you want to{' '}
              <strong className="text-[#0F172A]">
                {confirmTarget.enabled ? 'enable' : 'disable'}
              </strong>{' '}
              <span className="font-medium text-[#0F172A]">{confirmTarget.user.email}</span>?
            </p>

            {!confirmTarget.enabled ? (
              <Alert variant="warning" className="mt-3">
                A disabled user cannot sign in and active tokens are invalidated. Existing jobs and
                records remain preserved.
              </Alert>
            ) : null}

            <div className="mt-6 flex flex-col-reverse gap-2.5 sm:flex-row sm:justify-end">
              <Button
                variant="outline"
                onClick={() => setConfirmTarget(null)}
                disabled={toggling}
              >
                Cancel
              </Button>
              <Button
                variant={confirmTarget.enabled ? 'primary' : 'danger'}
                loading={toggling}
                disabled={toggling}
                onClick={applyToggle}
              >
                {toggling ? 'Saving...' : confirmTarget.enabled ? 'Enable' : 'Disable'}
              </Button>
            </div>
          </Card>
        </div>
      ) : null}
    </div>
  );
};

export default React.memo(ManageUsers);
