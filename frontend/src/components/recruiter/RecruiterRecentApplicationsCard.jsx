import React from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CheckCircle2,
  ClipboardList,
  Clock,
  Sparkles,
  UserCheck,
  XCircle,
} from 'lucide-react';
import Alert from '../ui/Alert';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import { Card } from '../ui/Card';
import EmptyState from '../ui/EmptyState';
import Skeleton from '../ui/Skeleton';
import {
  formatShortDate,
  getApplicationStatusMeta,
} from '../../utils/recruiterDashboardUtils';

const STATUS_ICONS = {
  PENDING: Clock,
  SHORTLISTED: Sparkles,
  SELECTED: CheckCircle2,
  REJECTED: XCircle,
};

const RecruiterStatusBadge = ({ status }) => {
  const meta = getApplicationStatusMeta(status);
  const key = String(status ?? '').trim().toUpperCase();
  const Icon = STATUS_ICONS[key] || Clock;
  return (
    <Badge variant={meta.variant}>
      <Icon className="h-3 w-3" aria-hidden="true" />
      <span>{meta.label}</span>
    </Badge>
  );
};

const RecruiterRecentApplicationsCard = ({
  applications = [],
  loading = false,
  error = '',
  onRetry,
  onReviewCandidate,
}) => {
  const recentList = Array.isArray(applications) ? applications.slice(0, 5) : [];

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-[#0F172A]">Recent Applications</h2>
          <p className="mt-1 text-xs text-[#64748B]">
            Latest student submissions awaiting screening or hiring updates.
          </p>
        </div>
        <Link
          to="/recruiter/applications"
          className="inline-flex min-h-[44px] shrink-0 items-center gap-1 rounded-[8px] px-2.5 py-2 text-xs font-semibold text-[#2563EB] transition-colors hover:bg-[#EFF6FF] hover:text-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
        >
          <span>View All</span>
          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
        </Link>
      </div>

      {loading ? (
        <div className="mt-5 space-y-3">
          {[1, 2, 3].map((row) => (
            <Skeleton key={row} className="h-16 w-full" />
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
            description="Your posted jobs haven't received any applications yet."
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
                  <th className="py-2.5 pr-4">Candidate</th>
                  <th className="px-4 py-2.5">Role</th>
                  <th className="px-4 py-2.5">Applied</th>
                  <th className="px-4 py-2.5">Status</th>
                  <th className="py-2.5 pl-4 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0]">
                {recentList.map((app, idx) => {
                  const studentName = app?.studentName || app?.studentEmail || 'Candidate';
                  const subMeta = [app?.studentBranch, app?.studentCgpa ? `CGPA ${app.studentCgpa}` : null]
                    .filter(Boolean)
                    .join(' · ');

                  const canReview = Boolean(app?.studentId && onReviewCandidate);

                  return (
                    <tr
                      key={app?.id ?? `${app?.studentId}-${app?.jobId}-${idx}`}
                      onClick={canReview ? () => onReviewCandidate(app.studentId) : undefined}
                      className={canReview ? 'cursor-pointer transition-colors hover:bg-[#F8FAFC]' : 'hover:bg-[#F8FAFC]'}
                    >
                      <td className="py-3.5 pr-4">
                        {canReview ? (
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              onReviewCandidate(app.studentId);
                            }}
                            className="font-medium text-[#0F172A] hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] rounded"
                          >
                            {studentName}
                          </button>
                        ) : (
                          <p className="font-medium text-[#0F172A]">{studentName}</p>
                        )}
                        {subMeta ? <p className="mt-0.5 text-xs text-[#64748B]">{subMeta}</p> : null}
                      </td>
                      <td className="px-4 py-3.5 text-xs font-medium text-[#0F172A]">
                        {app?.jobTitle ?? '—'}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-xs text-[#64748B]">
                        {formatShortDate(app?.appliedAt)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <RecruiterStatusBadge status={app?.status} />
                      </td>
                      <td className="whitespace-nowrap py-3.5 pl-4 text-right">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          disabled={!app?.studentId}
                          onClick={(e) => {
                            e.stopPropagation();
                            onReviewCandidate?.(app.studentId);
                          }}
                          aria-label="Review candidate"
                        >
                          <UserCheck className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Review</span>
                        </Button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {/* Mobile Stacked Application Cards */}
          <div className="mt-4 space-y-3 md:hidden">
            {recentList.map((app, idx) => {
              const studentName = app?.studentName || app?.studentEmail || 'Candidate';
              const canReview = Boolean(app?.studentId && onReviewCandidate);
              return (
                <div
                  key={app?.id ?? `${app?.studentId}-${app?.jobId}-${idx}`}
                  onClick={canReview ? () => onReviewCandidate(app.studentId) : undefined}
                  className={`rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5 ${
                    canReview ? 'cursor-pointer transition-colors hover:border-slate-300 hover:bg-white' : ''
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      {canReview ? (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            onReviewCandidate(app.studentId);
                          }}
                          className="truncate text-left text-sm font-semibold text-[#0F172A] hover:text-[#2563EB] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] rounded"
                        >
                          {studentName}
                        </button>
                      ) : (
                        <p className="truncate text-sm font-semibold text-[#0F172A]">{studentName}</p>
                      )}
                      <p className="mt-0.5 truncate text-xs text-[#64748B]">
                        {app?.jobTitle ?? '—'}
                      </p>
                    </div>
                    <RecruiterStatusBadge status={app?.status} />
                  </div>
                  <div className="mt-3 flex items-center justify-between gap-3 border-t border-[#E2E8F0] pt-2.5">
                    <span className="text-xs text-[#64748B]">
                      Applied {formatShortDate(app?.appliedAt)}
                    </span>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={!app?.studentId}
                      onClick={(e) => {
                        e.stopPropagation();
                        onReviewCandidate?.(app.studentId);
                      }}
                    >
                      Review
                    </Button>
                  </div>
                </div>
              );
            })}
          </div>
        </>
      )}
    </Card>
  );
};

export default React.memo(RecruiterRecentApplicationsCard);
