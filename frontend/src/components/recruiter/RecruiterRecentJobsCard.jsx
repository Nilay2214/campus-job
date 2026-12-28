import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Briefcase, Calendar, Edit3, MapPin, Users } from 'lucide-react';
import Alert from '../ui/Alert';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import { Card } from '../ui/Card';
import EmptyState from '../ui/EmptyState';
import Skeleton from '../ui/Skeleton';
import {
  formatSalaryRange,
  formatShortDate,
  getJobStatusMeta,
} from '../../utils/recruiterDashboardUtils';

const RecruiterRecentJobsCard = ({
  jobs = [],
  loading = false,
  error = '',
  onRetry,
  onEditJob,
  onViewApplicants,
  onPostJob,
}) => {
  const visibleJobs = Array.isArray(jobs) ? jobs.slice(0, 5) : [];

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-[#0F172A]">Recent Job Postings</h2>
          <p className="mt-1 text-xs text-[#64748B]">
            Your latest published, draft, and closed campus job openings.
          </p>
        </div>
        <Link
          to="/recruiter/jobs"
          className="inline-flex min-h-[44px] shrink-0 items-center gap-1 rounded-[8px] px-2.5 py-2 text-xs font-semibold text-[#2563EB] transition-colors hover:bg-[#EFF6FF] hover:text-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
        >
          <span>Manage Jobs</span>
          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
        </Link>
      </div>

      {loading ? (
        <div className="mt-5 space-y-3">
          {[1, 2, 3].map((row) => (
            <Skeleton key={row} className="h-28 w-full" />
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
            title="No jobs posted yet"
            description="Create your first job listing to start receiving student applications."
            actionLabel={onPostJob ? 'Post New Job' : undefined}
            onAction={onPostJob}
            className="py-8"
          />
        </div>
      ) : (
        <div className="mt-5 space-y-3.5">
          {visibleJobs.map((job) => {
            const jobId = job?.id;
            const statusMeta = getJobStatusMeta(job?.status);
            const salaryText = formatSalaryRange(job?.salaryMin, job?.salaryMax);

            return (
              <article
                key={jobId ?? job?.title}
                className="rounded-[12px] border border-[#E2E8F0] bg-white p-4 transition-colors hover:border-slate-300"
                aria-label={`Job: ${job?.title ?? 'Untitled'}`}
              >
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <h3 className="text-sm font-semibold text-[#0F172A] sm:text-base">
                        {job?.title ?? 'Untitled Job'}
                      </h3>
                      <Badge variant={statusMeta.variant}>{statusMeta.label}</Badge>
                    </div>

                    <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-[#64748B]">
                      {job?.location ? (
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{job.location}</span>
                        </span>
                      ) : null}
                      {job?.employmentType ? (
                        <span>{job.employmentType}</span>
                      ) : null}
                      {job?.workMode ? <span>{job.workMode}</span> : null}
                      {job?.deadline ? (
                        <span className="inline-flex items-center gap-1">
                          <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Deadline {formatShortDate(job.deadline)}</span>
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

                <div className="mt-4 flex flex-col gap-2 border-t border-[#E2E8F0] pt-3 sm:flex-row sm:items-center sm:justify-end">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={!jobId}
                    onClick={() => onEditJob?.(jobId)}
                    aria-label="Edit job"
                    className="min-h-[38px] w-full sm:w-auto"
                  >
                    <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Edit</span>
                  </Button>
                  <Button
                    type="button"
                    variant="primary"
                    size="sm"
                    disabled={!jobId}
                    onClick={() => onViewApplicants?.(jobId)}
                    aria-label="View applicants"
                    className="min-h-[38px] w-full sm:w-auto"
                  >
                    <Users className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Applicants</span>
                  </Button>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </Card>
  );
};

export default React.memo(RecruiterRecentJobsCard);
