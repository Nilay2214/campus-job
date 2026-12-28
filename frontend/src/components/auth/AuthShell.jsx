import { Link } from 'react-router-dom';
import { ArrowLeft, Briefcase, CheckCircle2 } from 'lucide-react';
import { Card } from '../ui/Card';
import SkipLink from '../ui/SkipLink';

const DEFAULT_HIGHLIGHTS = [
  {
    title: 'Verified Campus Opportunities',
    description: 'Browse openings published by campus recruiters with clear eligibility details.',
  },
  {
    title: 'Real-Time Application Tracking',
    description: 'Follow every application stage from initial screening through final selection.',
  },
  {
    title: 'Dedicated Role Workspaces',
    description: 'Tailored tools for students, recruiters, and placement administrators.',
  },
];

/**
 * Shared light minimalist SaaS wrapper for authentication pages.
 * Supports balanced desktop split layout (`variant="split"`) and focused centered card (`variant="centered"`).
 */
const AuthShell = ({
  variant = 'centered',
  title,
  subtitle,
  icon = null,
  sideEyebrow = 'Campus Placement Portal',
  sideHeading = 'Built for Structured Campus Hiring',
  sideDescription = 'Manage applications, resumes, job postings, and placement workflows in one place.',
  highlights = DEFAULT_HIGHLIGHTS,
  children,
}) => {
  const isSplit = variant === 'split';

  return (
    <div className="min-h-screen overflow-x-clip bg-[#F8FAFC] text-[#0F172A] flex flex-col">
      <SkipLink />
      {/* Compact SaaS Top Header */}
      <header className="border-b border-[#E2E8F0] bg-white">
        <nav
          aria-label="Main navigation"
          className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8"
        >
          <Link
            to="/"
            className="inline-flex min-h-[44px] items-center gap-2.5 rounded-[10px] py-1 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
          >
            <span className="inline-flex h-9 w-9 items-center justify-center rounded-[10px] bg-[#2563EB] text-white shadow-sm">
              <Briefcase className="h-4 w-4" strokeWidth={2.2} aria-hidden="true" />
            </span>
            <span className="text-base font-semibold tracking-tight text-[#0F172A]">
              CampusJobs
            </span>
          </Link>

          <Link
            to="/"
            className="inline-flex min-h-[44px] items-center gap-1.5 rounded-[10px] px-3 py-1.5 text-sm font-medium text-[#64748B] transition-colors hover:bg-[#F8FAFC] hover:text-[#0F172A] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Back to Home</span>
          </Link>
        </nav>
      </header>

      <main
        id="main-content"
        tabIndex={-1}
        className="flex flex-1 items-center justify-center px-4 py-8 focus:outline-none sm:px-6 sm:py-12 lg:px-8"
      >
        {isSplit ? (
          <div className="w-full max-w-5xl grid items-center gap-8 lg:grid-cols-12 lg:gap-12">
            {/* Primary Authentication Form Card (first in DOM for h1 -> h2 order, right column on desktop) */}
            <div className="mx-auto w-full max-w-md min-w-0 lg:col-span-7 lg:order-2">
              <Card className="p-6 sm:p-8 shadow-[0_4px_16px_rgba(15,23,42,0.05)]">
                <div className="mb-6">
                  {icon ? (
                    <div className="mb-4 inline-flex h-11 w-11 items-center justify-center rounded-[12px] border border-[#DBEAFE] bg-[#EFF6FF] text-[#2563EB]">
                      {icon}
                    </div>
                  ) : null}
                  <h1 className="text-2xl font-bold tracking-tight text-[#0F172A]">{title}</h1>
                  {subtitle ? (
                    <p className="mt-1.5 text-sm leading-6 text-[#64748B]">{subtitle}</p>
                  ) : null}
                </div>
                {children}
              </Card>
            </div>

            {/* Desktop Product Value Panel */}
            <aside className="hidden min-w-0 lg:block lg:col-span-5 lg:order-1">
              <div className="rounded-[14px] border border-[#E2E8F0] bg-white p-7 shadow-[0_1px_2px_rgba(15,23,42,0.04)]">
                <span className="inline-flex items-center rounded-full border border-[#DBEAFE] bg-[#EFF6FF] px-3 py-1 text-xs font-medium text-[#2563EB]">
                  {sideEyebrow}
                </span>
                <h2 className="mt-4 text-2xl font-bold tracking-tight text-[#172554]">
                  {sideHeading}
                </h2>
                <p className="mt-2.5 text-sm leading-6 text-[#64748B]">{sideDescription}</p>

                <ul className="mt-6 space-y-4 border-t border-[#E2E8F0] pt-6">
                  {highlights.map((item) => (
                    <li key={item.title} className="flex items-start gap-3">
                      <span className="mt-0.5 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-[#EFF6FF] text-[#2563EB]">
                        <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                      </span>
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-[#0F172A]">{item.title}</p>
                        <p className="mt-0.5 text-xs leading-5 text-[#64748B]">{item.description}</p>
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            </aside>
          </div>
        ) : (
          <div className="mx-auto w-full max-w-md min-w-0">
            <Card className="p-6 sm:p-8 shadow-[0_4px_16px_rgba(15,23,42,0.05)]">
              <div className="mb-6">
                {icon ? (
                  <div className="mb-4 inline-flex h-11 w-11 items-center justify-center rounded-[12px] border border-[#DBEAFE] bg-[#EFF6FF] text-[#2563EB]">
                    {icon}
                  </div>
                ) : null}
                <h1 className="text-2xl font-bold tracking-tight text-[#0F172A]">{title}</h1>
                {subtitle ? (
                  <p className="mt-1.5 text-sm leading-6 text-[#64748B]">{subtitle}</p>
                ) : null}
              </div>
              {children}
            </Card>
          </div>
        )}
      </main>
    </div>
  );
};

export default AuthShell;
