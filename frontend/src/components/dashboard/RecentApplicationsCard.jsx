import React from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CheckCircle2,
  ClipboardList,
  Clock,
  Sparkles,
  XCircle,
} from 'lucide-react';
import { Card } from '../ui/Card';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import Alert from '../ui/Alert';
import EmptyState from '../ui/EmptyState';
import Skeleton from '../ui/Skeleton';
import {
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

const ApplicationStatusBadge = ({ status }) => {
  const meta = getApplicationStatusMeta(status);
  const Icon = STATUS_ICONS[String(status ?? '').trim().toUpperCase()] || Clock;
  return (
    <Badge variant={meta.variant}>
      <Icon className="h-3 w-3" aria-hidden="true" />
      <span>{meta.label}</span>
    </Badge>
  );
};

const RecentApplicationsCard = ({
  applications = [],
  loading = false,
  error = '',
  onRetry,
  onViewJob,
  onBrowseJobs,
}) => {
  const recentList = React.useMemo(() => {
    const normalized = (Array.isArray(applications) ? applications : [])
      .map(normalizeApplicationRecord)
      .filter(Boolean);

    normalized.sort((a, b) => {
      const ta = a.appliedAt ? new Date(a.appliedAt).getTime() : 0;
      const tb = b.appliedAt ? new Date(b.appliedAt).getTime() : 0;
      return (Number.isFinite(tb) ? tb : 0) - (Number.isFinite(ta) ? ta : 0);
    });

    return normalized.slice(0, 5);
  }, [applications]);

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-[#0F172A]">My Recent Applications</h2>
          <p className="mt-1 text-xs text-[#64748B]">
            Your latest submitted applications and current hiring decisions.
          </p>
        </div>
        <Link
          to="/applications"
          className="inline-flex min-h-[44px] shrink-0 items-center gap-1 rounded-[8px] px-2.5 py-2 text-xs font-semibold text-[#2563EB] transition-colors hover:bg-[#EFF6FF] hover:text-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
        >
          <span>View All Applications</span>
          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
        </Link>
      </div>

      {loading ? (
        <div className="mt-5 space-y-3">
          {[1, 2, 3].map((row) => (
            <Skeleton key={row} className="h-14 w-full" />
          ))}
        </div>
      ) : error ? (
        <div className="mt-4 space-y-3">
          <Alert variant="danger">{error}</Alert>
          {onRetry ? (
            <Button variant="outline" size="sm" onClick={onRetry}>
              Retry
            </Button>
          ) : null}
        </div>
      ) : recentList.length === 0 ? (
        <div className="mt-4">
          <EmptyState
            icon={ClipboardList}
            title="No applications yet"
            description="You have not applied to any campus jobs yet. Browse openings to submit your first application."
            actionLabel={onBrowseJobs ? 'Explore Jobs' : undefined}
            onAction={onBrowseJobs}
            className="py-8"
          />
        </div>
      ) : (
        <>
          {/* Desktop / Tablet Table */}
          <div className="mt-5 hidden overflow-x-auto md:block">
            <table className="w-full border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-[#E2E8F0] text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                  <th className="py-2.5 pr-4">Role &amp; Company</th>
                  <th className="px-4 py-2.5">Applied Date</th>
                  <th className="px-4 py-2.5">Status</th>
                  <th className="py-2.5 pl-4 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0]">
                {recentList.map((app) => (
                  <tr key={app.id ?? `${app.jobId}-${app.title}`} className="hover:bg-[#F8FAFC]">
                    <td className="py-3.5 pr-4">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <p className="font-medium text-[#0F172A]">{app.title}</p>
                        {app.isPractice ? <Badge variant="neutral">Practice</Badge> : null}
                      </div>
                      <p className="mt-0.5 text-xs text-[#64748B]">{app.companyName}</p>
                    </td>
                    <td className="whitespace-nowrap px-4 py-3.5 text-xs text-[#64748B]">
                      {formatShortDate(app.appliedAt)}
                    </td>
                    <td className="whitespace-nowrap px-4 py-3.5">
                      <ApplicationStatusBadge status={app.status} />
                    </td>
                    <td className="whitespace-nowrap py-3.5 pl-4 text-right">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={!app.jobId}
                        onClick={() => onViewJob?.(app.jobId)}
                      >
                        View Details
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Mobile Stacked Application Cards */}
          <div className="mt-4 space-y-3 md:hidden">
            {recentList.map((app) => (
              <div
                key={app.id ?? `${app.jobId}-${app.title}`}
                className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <p className="truncate text-sm font-semibold text-[#0F172A]">{app.title}</p>
                      {app.isPractice ? <Badge variant="neutral">Practice</Badge> : null}
                    </div>
                    <p className="mt-0.5 truncate text-xs text-[#64748B]">{app.companyName}</p>
                  </div>
                  <ApplicationStatusBadge status={app.status} />
                </div>
                <div className="mt-3 flex items-center justify-between gap-3 border-t border-[#E2E8F0] pt-2.5">
                  <span className="text-xs text-[#64748B]">
                    Applied {formatShortDate(app.appliedAt)}
                  </span>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={!app.jobId}
                    onClick={() => onViewJob?.(app.jobId)}
                  >
                    View Details
                  </Button>
                </div>
              </div>
            ))}
          </div>
        </>
      )}
    </Card>
  );
};

export default React.memo(RecentApplicationsCard);
