import React, { useMemo } from 'react';
import { Link } from 'react-router-dom';
import {
  Briefcase,
  Building2,
  CheckCircle2,
  ChevronRight,
  Circle,
  ClipboardList,
  MapPin,
  PlusCircle,
} from 'lucide-react';
import Alert from '../ui/Alert';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import { Card } from '../ui/Card';
import Skeleton from '../ui/Skeleton';
import { computeCompanyOverview } from '../../utils/recruiterDashboardUtils';

export const CompanyOverviewCard = React.memo(
  ({ company, loading = false, error = '', onRetry, onManageCompany }) => {
    const overview = useMemo(() => computeCompanyOverview(company), [company]);

    if (loading) {
      return (
        <Card className="p-5 sm:p-6">
          <div className="space-y-4">
            <Skeleton className="h-5 w-36" />
            <Skeleton className="h-4 w-full" />
            <Skeleton className="h-2.5 w-full rounded-full" />
            <Skeleton className="h-20 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        </Card>
      );
    }

    return (
      <Card className="p-5 sm:p-6">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2 className="text-base font-semibold text-[#0F172A]">Company Profile</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              {overview.exists
                ? company?.name || 'Organization configured'
                : 'Set up your company profile before posting new jobs.'}
            </p>
          </div>
          {!error ? (
            <Badge variant={overview.exists ? 'success' : 'warning'} className="shrink-0">
              {overview.exists ? `${overview.percentage}%` : 'Setup Needed'}
            </Badge>
          ) : null}
        </div>

        {error ? (
          <div className="mt-4 space-y-3">
            <Alert variant="danger">{error}</Alert>
            {onRetry ? (
              <Button variant="outline" size="sm" onClick={onRetry} className="w-full">
                Retry
              </Button>
            ) : null}
          </div>
        ) : !overview.exists ? (
          <div className="mt-4 space-y-4">
            <Alert variant="warning">
              Create your company profile so campus students can see employer details and you can
              publish openings.
            </Alert>
            <Button
              type="button"
              variant="primary"
              onClick={onManageCompany}
              className="w-full min-h-[42px]"
            >
              <Building2 className="h-4 w-4" aria-hidden="true" />
              <span>Create Company Profile</span>
            </Button>
          </div>
        ) : (
          <>
            {(company?.industry || company?.location) ? (
              <div className="mt-4 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-[#64748B]">
                {company?.industry ? <span>{company.industry}</span> : null}
                {company?.location ? (
                  <span className="inline-flex items-center gap-1">
                    <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>{company.location}</span>
                  </span>
                ) : null}
              </div>
            ) : null}

            <div className="mt-4">
              <div className="flex items-center justify-between text-xs font-medium text-[#64748B]">
                <span>
                  {overview.completedCount} of {overview.totalCount} details filled
                </span>
                <span className="text-[#0F172A]">{overview.percentage}%</span>
              </div>
              <div
                className="mt-2 h-2 w-full overflow-hidden rounded-full bg-[#E2E8F0]"
                role="progressbar"
                aria-valuenow={overview.percentage}
                aria-valuemin={0}
                aria-valuemax={100}
                aria-label="Company profile completion"
              >
                <div
                  className={`h-2 rounded-full transition-all duration-300 ${
                    overview.percentage >= 100 ? 'bg-[#16A34A]' : 'bg-[#2563EB]'
                  }`}
                  style={{ width: `${overview.percentage}%` }}
                />
              </div>
            </div>

            <ul className="mt-4 space-y-1 border-t border-[#E2E8F0] pt-4" aria-label="Company setup checklist">
              {overview.items.map((item) => {
                const rowContent = (
                  <>
                    <span className="flex items-center gap-2 text-[#0F172A]">
                      {item.ok ? (
                        <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-[#16A34A]" aria-hidden="true" />
                      ) : (
                        <Circle className="h-3.5 w-3.5 shrink-0 text-[#94A3B8]" aria-hidden="true" />
                      )}
                      <span>{item.label}</span>
                    </span>
                    <span
                      className={
                        item.ok
                          ? 'font-medium text-[#16A34A]'
                          : 'font-medium text-[#2563EB]'
                      }
                    >
                      {item.ok ? 'Complete' : 'Complete now'}
                    </span>
                  </>
                );

                return (
                  <li key={item.key}>
                    {onManageCompany ? (
                      <button
                        type="button"
                        onClick={onManageCompany}
                        aria-label={`${item.label}: ${item.ok ? 'Complete' : 'Missing'}. Open company profile`}
                        className="flex w-full cursor-pointer items-center justify-between gap-2 rounded-[8px] px-2 py-1.5 text-left text-xs transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                      >
                        {rowContent}
                      </button>
                    ) : (
                      <div className="flex items-center justify-between gap-2 px-2 py-1.5 text-xs">
                        {rowContent}
                      </div>
                    )}
                  </li>
                );
              })}
            </ul>

            <Button
              type="button"
              variant="outline"
              onClick={onManageCompany}
              className="mt-5 w-full min-h-[40px]"
            >
              <Building2 className="h-4 w-4" aria-hidden="true" />
              <span>Edit Company Profile</span>
            </Button>
          </>
        )}
      </Card>
    );
  }
);
CompanyOverviewCard.displayName = 'CompanyOverviewCard';

const RECRUITER_ACTIONS = [
  {
    to: '/recruiter/jobs/new',
    label: 'Post New Job',
    description: 'Publish a new campus role',
    icon: PlusCircle,
  },
  {
    to: '/recruiter/jobs',
    label: 'Manage Jobs',
    description: 'Edit, filter, or close openings',
    icon: Briefcase,
  },
  {
    to: '/recruiter/applications',
    label: 'View Applications',
    description: 'Screen and shortlist candidates',
    icon: ClipboardList,
  },
  {
    to: '/recruiter/profile',
    label: 'Company Profile',
    description: 'Update employer details',
    icon: Building2,
  },
];

export const RecruiterQuickActionsCard = React.memo(() => (
  <Card className="p-5 sm:p-6">
    <h2 className="text-base font-semibold text-[#0F172A]">Quick Actions</h2>
    <p className="mt-1 text-xs text-[#64748B]">Shortcuts to core recruiting workflows.</p>

    <nav aria-label="Recruiter quick actions" className="mt-4 space-y-2.5">
      {RECRUITER_ACTIONS.map(({ to, label, description, icon: Icon }) => (
        <Link
          key={to}
          to={to}
          className="group flex min-h-[48px] items-center justify-between gap-3 rounded-[10px] border border-[#E2E8F0] bg-white px-3.5 py-2.5 transition-colors hover:border-[#CBD5E1] hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
        >
          <span className="flex min-w-0 items-center gap-3">
            <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Icon className="h-4 w-4" aria-hidden="true" />
            </span>
            <span className="min-w-0">
              <span className="block truncate text-sm font-medium text-[#0F172A]">{label}</span>
              <span className="block truncate text-xs text-[#64748B]">{description}</span>
            </span>
          </span>
          <ChevronRight
            className="h-4 w-4 shrink-0 text-[#94A3B8] transition-transform group-hover:translate-x-0.5 group-hover:text-[#0F172A]"
            aria-hidden="true"
          />
        </Link>
      ))}
    </nav>
  </Card>
));
RecruiterQuickActionsCard.displayName = 'RecruiterQuickActionsCard';
