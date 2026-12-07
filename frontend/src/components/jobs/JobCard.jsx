import React from 'react';
import { Calendar, CheckCircle2, Clock, MapPin } from 'lucide-react';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import { Card } from '../ui/Card';
import {
  formatSalaryRange,
  formatShortDate,
  parseSkillsList,
} from '../../utils/studentDashboardUtils';

const getInitials = (name) => {
  const safe = String(name ?? '').trim();
  if (!safe) return 'CO';
  const parts = safe.split(/\s+/).filter(Boolean);
  const first = parts[0]?.[0] ?? '';
  const second = parts.length > 1 ? parts[1]?.[0] ?? '' : parts[0]?.[1] ?? '';
  return `${first}${second}`.toUpperCase() || 'CO';
};

/**
 * JobCard
 * Light SaaS job discovery card displaying real JobDTO attributes.
 */
const JobCard = ({
  job,
  onViewDetails,
  onApply,
  loading = false,
  applying = false,
  isStudent = false,
  isApplied = false,
}) => {
  const companyName = job?.company?.name ?? job?.companyName ?? 'Company';
  const salaryText = formatSalaryRange(job?.salaryMin, job?.salaryMax) || 'Not disclosed';
  const postedText = formatShortDate(job?.createdAt);
  const deadlineText = formatShortDate(job?.deadline);
  const requiredSkills = parseSkillsList(job?.requiredSkills);

  const status = String(job?.status ?? 'ACTIVE').trim().toUpperCase();
  const isActive = status === 'ACTIVE';
  const isPractice = Boolean(job?.demoData || job?.company?.demoData);
  const isApplyDisabled = !isActive || loading || applying || isApplied;

  return (
    <Card
      variant="interactive"
      className="flex h-full flex-col justify-between p-5"
      aria-label={`Job: ${job?.title ?? 'Untitled'}`}
    >
      <div>
        {/* Card Header */}
        <header className="flex items-start justify-between gap-3">
          <div className="flex min-w-0 items-start gap-3">
            <div className="grid h-11 w-11 shrink-0 place-items-center rounded-[10px] border border-blue-100 bg-[#EFF6FF] text-xs font-bold text-[#2563EB]">
              {getInitials(companyName)}
            </div>

            <div className="min-w-0">
              <p className="truncate text-xs font-medium text-[#64748B]">{companyName}</p>
              <h2 className="mt-0.5 truncate text-base font-semibold text-[#0F172A]">
                {job?.title ?? '—'}
              </h2>
            </div>
          </div>

          {isApplied ? (
            <Badge variant="success" className="shrink-0">
              <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
              <span>Applied</span>
            </Badge>
          ) : !isActive ? (
            <Badge variant="neutral" className="shrink-0">
              {status}
            </Badge>
          ) : null}
        </header>

        {isPractice ? (
          <div className="mt-3 rounded-[8px] border border-amber-200 bg-amber-50/70 px-2.5 py-1.5 text-[11px] font-medium text-amber-900">
            Practice listing — not an actual vacancy
          </div>
        ) : null}

        {/* Badges */}
        {(job?.employmentType || job?.workMode || job?.experience) ? (
          <div className="mt-3 flex flex-wrap gap-1.5">
            {job?.employmentType ? (
              <Badge variant="information">{job.employmentType}</Badge>
            ) : null}
            {job?.workMode ? <Badge variant="neutral">{job.workMode}</Badge> : null}
            {job?.experience ? <Badge variant="neutral">Exp: {job.experience}</Badge> : null}
          </div>
        ) : null}

        {/* Metadata */}
        <div className="mt-4 grid grid-cols-1 gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3 text-xs text-[#64748B] sm:grid-cols-2">
          <div className="flex items-center gap-1.5 min-w-0">
            <MapPin className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate font-medium text-[#0F172A]">{job?.location ?? '—'}</span>
          </div>
          <div className="truncate">
            <span>Salary: </span>
            <span className="font-semibold text-[#172554]">{salaryText}</span>
          </div>
          <div className="flex items-center gap-1.5 min-w-0">
            <Calendar className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">Posted {postedText}</span>
          </div>
          <div className="flex items-center gap-1.5 min-w-0">
            <Clock className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">Deadline {deadlineText}</span>
          </div>
        </div>

        {/* Skills */}
        <div className="mt-3">
          {requiredSkills.length > 0 ? (
            <div className="flex flex-wrap items-center gap-1.5">
              {requiredSkills.slice(0, 5).map((skill, idx) => (
                <span
                  key={`${skill}-${idx}`}
                  className="inline-flex items-center rounded-full border border-[#E2E8F0] bg-white px-2.5 py-0.5 text-xs text-[#0F172A]"
                >
                  {skill}
                </span>
              ))}
              {requiredSkills.length > 5 ? (
                <span className="text-xs text-[#64748B]">+{requiredSkills.length - 5} more</span>
              ) : null}
            </div>
          ) : (
            <p className="text-xs text-[#64748B]">Skills not specified</p>
          )}
        </div>
      </div>

      {/* Footer Actions */}
      <footer className="mt-4 flex flex-col gap-2 border-t border-[#E2E8F0] pt-4 sm:flex-row sm:items-center">
        <Button
          type="button"
          variant={isStudent && isActive && !isApplied ? 'outline' : 'primary'}
          size="sm"
          onClick={() => onViewDetails?.(job?.id)}
          className="min-h-[38px] flex-1"
        >
          View Details
        </Button>

        {isStudent && isActive && !isApplied ? (
          <Button
            type="button"
            variant="primary"
            size="sm"
            loading={applying}
            disabled={isApplyDisabled}
            onClick={() => onApply?.(job?.id)}
            aria-disabled={isApplyDisabled}
            className="min-h-[38px] flex-1"
          >
            {applying ? 'Applying...' : 'Apply Now'}
          </Button>
        ) : null}
      </footer>
    </Card>
  );
};

export default React.memo(JobCard);
