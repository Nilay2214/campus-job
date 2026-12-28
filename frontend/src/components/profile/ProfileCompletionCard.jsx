import React, { useMemo } from 'react';
import { CheckCircle2, Circle, FileUp, UserCheck } from 'lucide-react';
import { Card } from '../ui/Card';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import Skeleton from '../ui/Skeleton';
import Alert from '../ui/Alert';
import { computeProfileCompletion } from '../../utils/studentDashboardUtils';

const ProfileCompletionCard = ({
  profile,
  loading = false,
  error = '',
  onRetry,
  onEditProfile,
  onUploadResume,
  title = 'Profile Completion',
  ariaLabel = 'Profile completion widget',
}) => {
  const completion = useMemo(() => computeProfileCompletion(profile), [profile]);
  const { completedCount, totalCount, percentage, hasResume, items, summaryText } = completion;

  const badgeVariant =
    percentage >= 100 ? 'success' : percentage >= 60 ? 'information' : 'warning';
  const progressBarClass =
    percentage >= 100
      ? 'bg-[#16A34A]'
      : percentage >= 60
      ? 'bg-[#2563EB]'
      : 'bg-[#D97706]';

  if (loading) {
    return (
      <Card className="p-5 sm:p-6" aria-label={ariaLabel}>
        <div className="space-y-4">
          <div className="flex items-center justify-between gap-3">
            <Skeleton className="h-5 w-36" />
            <Skeleton className="h-6 w-14 rounded-full" />
          </div>
          <Skeleton className="h-4 w-full" />
          <Skeleton className="h-2.5 w-full rounded-full" />
          <div className="space-y-2.5 pt-2">
            {[1, 2, 3, 4].map((row) => (
              <Skeleton key={row} className="h-5 w-full" />
            ))}
          </div>
          <Skeleton className="h-10 w-full" />
        </div>
      </Card>
    );
  }

  return (
    <Card className="p-5 sm:p-6" aria-label={ariaLabel}>
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-[#0F172A]">{title}</h2>
          <p className="mt-1 text-xs leading-5 text-[#64748B]">
            {error ? 'Profile details could not be loaded.' : summaryText}
          </p>
        </div>
        {!error ? (
          <Badge variant={badgeVariant} className="shrink-0">
            {percentage}%
          </Badge>
        ) : null}
      </div>

      {error ? (
        <div className="mt-4 space-y-3">
          <Alert variant="danger">{error}</Alert>
          {onRetry ? (
            <Button variant="outline" size="sm" onClick={onRetry} className="w-full">
              Retry Profile Load
            </Button>
          ) : null}
        </div>
      ) : (
        <>
          <div className="mt-4">
            <div className="flex items-center justify-between text-xs font-medium text-[#64748B]">
              <span>
                {completedCount} of {totalCount} fields completed
              </span>
              <span className="text-[#0F172A]">{percentage}%</span>
            </div>
            <div
              className="mt-2 h-2 w-full overflow-hidden rounded-full bg-[#E2E8F0]"
              role="progressbar"
              aria-valuenow={percentage}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-label="Profile completion percentage"
            >
              <div
                className={`h-2 rounded-full transition-all duration-300 ${progressBarClass}`}
                style={{ width: `${percentage}%` }}
              />
            </div>
          </div>

          <ul className="mt-5 space-y-1.5 border-t border-[#E2E8F0] pt-4" aria-label="Profile checklist">
            {items.map((item) => {
              const isResumeItem = item.key === 'resumeUrl';
              const handleItemClick = isResumeItem ? onUploadResume : onEditProfile;
              const rowContent = (
                <>
                  <span className="flex min-w-0 items-center gap-2 text-[#0F172A]">
                    {item.ok ? (
                      <CheckCircle2 className="h-4 w-4 shrink-0 text-[#16A34A]" aria-hidden="true" />
                    ) : (
                      <Circle className="h-4 w-4 shrink-0 text-[#94A3B8]" aria-hidden="true" />
                    )}
                    <span className="truncate">{item.label}</span>
                  </span>
                  <span
                    className={`shrink-0 text-xs font-medium ${
                      item.ok ? 'text-[#16A34A]' : 'text-[#2563EB]'
                    }`}
                  >
                    {item.ok ? 'Complete' : isResumeItem ? 'Upload' : 'Complete now'}
                  </span>
                </>
              );

              return (
                <li key={item.key}>
                  {handleItemClick ? (
                    <button
                      type="button"
                      onClick={handleItemClick}
                      aria-label={`${item.label}: ${item.ok ? 'Complete' : 'Missing'}. ${
                        isResumeItem ? 'Go to resume upload' : 'Go to profile settings'
                      }`}
                      className="flex min-h-[44px] w-full cursor-pointer items-center justify-between gap-2 rounded-[8px] px-2 py-2 text-left text-sm transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                    >
                      {rowContent}
                    </button>
                  ) : (
                    <div className="flex items-center justify-between gap-2 px-2 py-1.5 text-sm">
                      {rowContent}
                    </div>
                  )}
                </li>
              );
            })}
          </ul>

          {!hasResume ? (
            <div className="mt-4 rounded-[10px] border border-amber-200 bg-amber-50/70 p-3 text-xs text-amber-900">
              No resume uploaded yet. Add your PDF resume so recruiters can review your profile.
            </div>
          ) : null}

          <div className="mt-5 space-y-2.5">
            <Button
              type="button"
              variant="primary"
              onClick={() => onEditProfile?.()}
              className="w-full min-h-[42px]"
            >
              <UserCheck className="h-4 w-4" aria-hidden="true" />
              <span>Complete Your Profile</span>
            </Button>

            {!hasResume && onUploadResume ? (
              <Button
                type="button"
                variant="outline"
                onClick={() => onUploadResume()}
                className="w-full min-h-[42px]"
              >
                <FileUp className="h-4 w-4" aria-hidden="true" />
                <span>Upload Resume</span>
              </Button>
            ) : null}
          </div>
        </>
      )}
    </Card>
  );
};

export default React.memo(ProfileCompletionCard);
