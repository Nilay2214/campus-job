import React from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Briefcase,
  Building2,
  Calendar,
  CheckCircle2,
  MapPin,
} from 'lucide-react';
import { Card } from '../ui/Card';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import Alert from '../ui/Alert';
import EmptyState from '../ui/EmptyState';
import Skeleton from '../ui/Skeleton';
import {
  formatSalaryRange,
  formatShortDate,
  parseSkillsList,
} from '../../utils/studentDashboardUtils';

const LatestOpportunitiesCard = ({
  jobs = [],
  appliedJobIds,
  applyingJobId = null,
  loading = false,
  error = '',
  onRetry,
  onViewJob,
  onApplyJob,
}) => {
  const visibleJobs = Array.isArray(jobs) ? jobs.slice(0, 5) : [];

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-[#0F172A]">Latest Opportunities</h2>
          <p className="mt-1 text-xs text-[#64748B]">
            Explore recently posted roles that match your career goals.
          </p>
        </div>
        <Link
          to="/jobs"
          className="inline-flex min-h-[44px] shrink-0 items-center gap-1 rounded-[8px] px-2.5 py-2 text-xs font-semibold text-[#2563EB] transition-colors hover:bg-[#EFF6FF] hover:text-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
        >
          <span>View All Jobs</span>
          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
        </Link>
      </div>

      {loading ? (
        <div className="mt-5 space-y-3">
          {[1, 2, 3].map((row) => (
            <Skeleton key={row} className="h-32 w-full" />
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
      ) : visibleJobs.length === 0 ? (
        <div className="mt-4">
          <EmptyState
            icon={Briefcase}
            title="No available jobs"
            description="There are no open campus job postings right now. Check back soon."
            className="py-8"
          />
        </div>
      ) : (
        <div className="mt-5 space-y-3.5">
          {visibleJobs.map((job) => {
            const jobId = job?.id ?? job?.jobId;
            const companyName = job?.company?.name ?? job?.companyName ?? 'Company';
            const salaryText = formatSalaryRange(job?.salaryMin, job?.salaryMax);
            const skills = parseSkillsList(job?.requiredSkills);
            const status = String(job?.status ?? 'ACTIVE').trim().toUpperCase();
            const isActive = status === 'ACTIVE';
            const alreadyApplied =
              jobId != null && appliedJobIds instanceof Set && appliedJobIds.has(String(jobId));
            const isApplyingThis = applyingJobId != null && String(applyingJobId) === String(jobId);

            return (
              <article
                key={jobId ?? job?.title}
                className="rounded-[12px] border border-[#E2E8F0] bg-white p-4 transition-colors hover:border-slate-300"
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <h3 className="text-sm font-semibold text-[#0F172A] sm:text-base">
                        {job?.title ?? 'Untitled Position'}
                      </h3>
                      {(job?.demoData || job?.company?.demoData) ? (
                        <Badge variant="neutral">Practice listing — not an actual vacancy</Badge>
                      ) : null}
                      {alreadyApplied ? (
                        <Badge variant="success">
                          <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                          <span>Applied</span>
                        </Badge>
                      ) : !isActive ? (
                        <Badge variant="neutral">{status}</Badge>
                      ) : null}
                    </div>

                    <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-[#64748B]">
                      <span className="inline-flex items-center gap-1.5 font-medium text-[#0F172A]">
                        <Building2 className="h-3.5 w-3.5 text-[#64748B]" aria-hidden="true" />
                        <span>{companyName}</span>
                      </span>
                      {job?.location ? (
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{job.location}</span>
                        </span>
                      ) : null}
                      {job?.createdAt ? (
                        <span className="inline-flex items-center gap-1">
                          <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Posted {formatShortDate(job.createdAt)}</span>
                        </span>
                      ) : null}
                    </div>
                  </div>

                  {salaryText ? (
                    <span className="shrink-0 text-xs font-semibold text-[#172554] sm:text-sm">
                      {salaryText}
                    </span>
                  ) : null}
                </div>

                {/* Badges + Skills */}
                {(job?.employmentType || job?.workMode || skills.length > 0) ? (
                  <div className="mt-3 flex flex-wrap items-center gap-1.5">
                    {job?.employmentType ? (
                      <Badge variant="information">{job.employmentType}</Badge>
                    ) : null}
                    {job?.workMode ? <Badge variant="neutral">{job.workMode}</Badge> : null}
                    {skills.slice(0, 4).map((skill, idx) => (
                      <span
                        key={`${skill}-${idx}`}
                        className="inline-flex items-center rounded-full border border-[#E2E8F0] bg-[#F8FAFC] px-2.5 py-0.5 text-xs text-[#64748B]"
                      >
                        {skill}
                      </span>
                    ))}
                    {skills.length > 4 ? (
                      <span className="text-xs text-[#64748B]">+{skills.length - 4} more</span>
                    ) : null}
                  </div>
                ) : null}

                {/* Actions */}
                <div className="mt-4 flex flex-col gap-2 border-t border-[#E2E8F0] pt-3 sm:flex-row sm:items-center sm:justify-end">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={!jobId}
                    onClick={() => onViewJob?.(jobId)}
                    className="min-h-[38px] w-full sm:w-auto"
                  >
                    View Details
                  </Button>
                  {isActive && !alreadyApplied && onApplyJob ? (
                    <Button
                      type="button"
                      variant="primary"
                      size="sm"
                      loading={isApplyingThis}
                      disabled={!jobId || Boolean(applyingJobId)}
                      onClick={() => onApplyJob(jobId)}
                      className="min-h-[38px] w-full sm:w-auto"
                    >
                      {isApplyingThis ? 'Applying...' : 'Apply Now'}
                    </Button>
                  ) : null}
                </div>
              </article>
            );
          })}
        </div>
      )}
    </Card>
  );
};

export default React.memo(LatestOpportunitiesCard);
