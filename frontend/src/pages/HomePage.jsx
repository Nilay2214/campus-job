import { Link } from 'react-router-dom';
import {
  ArrowRight,
  BarChart3,
  Briefcase,
  Building2,
  Check,
  CheckCircle2,
  ClipboardCheck,
  FileText,
  GraduationCap,
  Search,
  Send,
  ShieldCheck,
} from 'lucide-react';
import Navbar from '../components/layout/Navbar';
import Badge from '../components/ui/Badge';
import { Card } from '../components/ui/Card';
import { useAuth } from '../context/AuthContext';

const ROLE_HOME = {
  STUDENT: '/dashboard',
  RECRUITER: '/recruiter/dashboard',
  ADMIN: '/admin/dashboard',
};

const WORKFLOW_STATES = [
  {
    title: 'Application Submitted',
    subtitle: 'Profile and PDF resume attached',
    status: 'Pending',
    variant: 'warning',
  },
  {
    title: 'Recruiter Screening',
    subtitle: 'Shortlisted for hiring review',
    status: 'Shortlisted',
    variant: 'information',
  },
  {
    title: 'Placement Decision',
    subtitle: 'Final candidate outcome recorded',
    status: 'Selected',
    variant: 'success',
  },
];

const BENEFIT_GROUPS = [
  {
    role: 'Students',
    description: 'Stay organized from profile setup to final placement outcome.',
    icon: GraduationCap,
    items: [
      'Browse campus job openings',
      'Submit applications with resume',
      'Track application status in real time',
      'Maintain structured academic and skills profile',
    ],
  },
  {
    role: 'Recruiters',
    description: 'Manage campus hiring pipelines with clarity and structured review.',
    icon: Building2,
    items: [
      'Manage company profile',
      'Create and publish job listings',
      'Review student applicants',
      'Shortlist and manage hiring workflow',
    ],
  },
  {
    role: 'Administrators',
    description: 'Coordinate campus recruitment across departments and partner employers.',
    icon: ShieldCheck,
    items: [
      'Oversee platform users and companies',
      'Monitor placement activity',
      'Review audit logs and placement analytics',
      'Support institutional placement coordination',
    ],
  },
];

const HOW_IT_WORKS_STEPS = [
  {
    number: '01',
    title: 'Create your account',
    description:
      'Sign up as a student or recruiter with email registration, mobile OTP, or Google authentication.',
  },
  {
    number: '02',
    title: 'Complete your profile',
    description:
      'Add academic credentials, skills, and your PDF resume, or configure your organization details.',
  },
  {
    number: '03',
    title: 'Discover suitable opportunities',
    description:
      'Browse active campus roles by eligibility criteria, deadlines, and skills, or publish openings.',
  },
  {
    number: '04',
    title: 'Apply and track progress',
    description:
      'Submit applications and monitor each hiring stage from initial review to final selection.',
  },
];

const PLATFORM_FEATURES = [
  {
    title: 'Job discovery',
    description:
      'Explore open campus positions with clear eligibility requirements, compensation ranges, and application deadlines.',
    icon: Search,
  },
  {
    title: 'Job applications',
    description:
      'Apply directly to active postings with your structured student profile and attached PDF resume.',
    icon: Send,
  },
  {
    title: 'Application tracking',
    description:
      'View current application statuses across pending, shortlisted, and final decision stages.',
    icon: ClipboardCheck,
  },
  {
    title: 'Recruiter job management',
    description:
      'Create, update, and manage job listings while reviewing incoming student applications in one workspace.',
    icon: Briefcase,
  },
  {
    title: 'Student resume management',
    description:
      'Upload, preview, and update PDF resumes with controlled access for reviewing recruiters.',
    icon: FileText,
  },
  {
    title: 'Placement administration',
    description:
      'Verify participating companies, oversee user accounts, export reports, and inspect system audit logs.',
    icon: BarChart3,
  },
];

/**
 * Public landing page for CampusJobs using the light minimalist SaaS design system.
 */
const HomePage = () => {
  const { role } = useAuth();
  const normalizedRole = role ? String(role).toUpperCase() : '';
  const dashboardRoute = ROLE_HOME[normalizedRole] || null;

  return (
    <div className="min-h-screen overflow-x-clip bg-white text-[#0F172A]">
      <Navbar />

      <main id="main-content" tabIndex={-1} className="focus:outline-none">
        {/* Section 1: Hero */}
        <section className="bg-white py-16 sm:py-24">
          <div className="saas-container grid items-center gap-12 lg:grid-cols-12 lg:gap-12">
            <div className="min-w-0 lg:col-span-7">
              <div className="inline-flex items-center gap-2 rounded-full border border-[#DBEAFE] bg-[#EFF6FF] px-3 py-1 text-xs font-medium text-[#2563EB]">
                <span>Campus Placement &amp; Recruitment Platform</span>
              </div>

              <h1 className="mt-6 text-4xl font-bold leading-[1.12] tracking-tight text-[#0F172A] sm:text-5xl">
                Find the Right Opportunity.
                <span className="mt-1 block text-[#172554]">Build Your Future.</span>
              </h1>

              <p className="mt-5 max-w-xl text-base leading-7 text-[#64748B] sm:text-lg">
                Discover opportunities, connect with recruiters, and manage your career journey with
                CampusJobs.
              </p>

              <div className="mt-8 flex flex-col gap-3 sm:flex-row sm:items-center">
                <Link
                  to="/jobs"
                  className="inline-flex items-center justify-center gap-2 rounded-[10px] bg-[#2563EB] px-5 py-3 text-sm font-medium text-white shadow-sm transition-colors duration-150 hover:bg-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
                >
                  <span>Explore Jobs</span>
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Link>
                <Link
                  to={dashboardRoute || '/register'}
                  className="inline-flex items-center justify-center rounded-[10px] border border-[#E2E8F0] bg-white px-5 py-3 text-sm font-medium text-[#0F172A] transition-colors duration-150 hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
                >
                  {dashboardRoute ? 'Go to Dashboard' : 'Get Started'}
                </Link>
              </div>

              <div className="mt-8 flex flex-wrap items-center gap-x-6 gap-y-2 text-sm text-[#64748B]">
                <span className="inline-flex items-center gap-1.5">
                  <CheckCircle2 className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
                  Role-based student, recruiter &amp; admin portals
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <CheckCircle2 className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
                  Structured application status tracking
                </span>
              </div>
            </div>

            {/* Minimal Structured Workflow Preview */}
            <div className="min-w-0 lg:col-span-5">
              <div className="rounded-[14px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 sm:p-5">
                <div className="rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-sm">
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#E2E8F0] pb-4">
                    <div className="min-w-0">
                      <p className="text-xs font-medium uppercase tracking-wider text-[#64748B]">
                        Application Pipeline
                      </p>
                      <h2 className="mt-1 text-base font-semibold text-[#0F172A]">
                        Structured Placement Workflow
                      </h2>
                    </div>
                    <Badge variant="information" className="shrink-0">
                      Live Portal
                    </Badge>
                  </div>

                  <div className="mt-4 space-y-3">
                    {WORKFLOW_STATES.map((item) => (
                      <div
                        key={item.title}
                        className="flex items-center justify-between gap-3 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-3.5 py-3"
                      >
                        <div className="min-w-0">
                          <p className="truncate text-sm font-medium text-[#0F172A]">{item.title}</p>
                          <p className="truncate text-xs text-[#64748B]">{item.subtitle}</p>
                        </div>
                        <Badge variant={item.variant} className="shrink-0">
                          {item.status}
                        </Badge>
                      </div>
                    ))}
                  </div>

                  <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-4 text-xs text-[#64748B]">
                    <span>Supported accounts</span>
                    <span className="font-medium text-[#0F172A]">
                      Students · Recruiters · Admins
                    </span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* Section 2: Platform Benefits */}
        <section className="border-y border-[#E2E8F0] bg-[#F8FAFC] py-16 sm:py-20">
          <div className="saas-container">
            <div className="max-w-2xl">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#2563EB]">
                Platform Benefits
              </p>
              <h2 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
                Designed for Every Campus Placement Stakeholder
              </h2>
              <p className="mt-3 text-base leading-7 text-[#64748B]">
                Dedicated workflows for students, recruiters, and institutional administrators keep
                hiring clear and accountable.
              </p>
            </div>

            <div className="mt-10 grid gap-6 md:grid-cols-3">
              {BENEFIT_GROUPS.map((group) => {
                const Icon = group.icon;
                return (
                  <Card key={group.role} className="flex h-full flex-col p-6">
                    <div className="inline-flex h-10 w-10 items-center justify-center rounded-[10px] border border-[#DBEAFE] bg-[#EFF6FF] text-[#2563EB]">
                      <Icon className="h-5 w-5" aria-hidden="true" />
                    </div>
                    <h3 className="mt-5 text-lg font-semibold text-[#0F172A]">{group.role}</h3>
                    <p className="mt-1.5 text-sm leading-6 text-[#64748B]">{group.description}</p>
                    <ul className="mt-5 space-y-2.5 border-t border-[#E2E8F0] pt-5">
                      {group.items.map((item) => (
                        <li key={item} className="flex items-start gap-2.5 text-sm text-[#0F172A]">
                          <Check
                            className="mt-0.5 h-4 w-4 shrink-0 text-[#2563EB]"
                            aria-hidden="true"
                          />
                          <span>{item}</span>
                        </li>
                      ))}
                    </ul>
                  </Card>
                );
              })}
            </div>
          </div>
        </section>

        {/* Section 3: How CampusJobs Works */}
        <section id="how-it-works" className="scroll-mt-20 bg-white py-16 sm:py-20">
          <div className="saas-container">
            <div className="max-w-2xl">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#2563EB]">
                How CampusJobs Works
              </p>
              <h2 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
                From Account Setup to Final Selection
              </h2>
              <p className="mt-3 text-base leading-7 text-[#64748B]">
                Four straightforward steps connect eligible campus talent with hiring teams.
              </p>
            </div>

            <div className="mt-10 grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
              {HOW_IT_WORKS_STEPS.map((step) => (
                <div
                  key={step.number}
                  className="rounded-[12px] border border-[#E2E8F0] bg-[#F8FAFC] p-6"
                >
                  <span className="inline-flex items-center justify-center rounded-[8px] border border-[#DBEAFE] bg-[#EFF6FF] px-2.5 py-1 text-xs font-semibold text-[#2563EB]">
                    Step {step.number}
                  </span>
                  <h3 className="mt-4 text-base font-semibold text-[#0F172A]">{step.title}</h3>
                  <p className="mt-2 text-sm leading-6 text-[#64748B]">{step.description}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* Section 4: Key Platform Features */}
        <section className="border-y border-[#E2E8F0] bg-[#F8FAFC] py-16 sm:py-20">
          <div className="saas-container">
            <div className="max-w-2xl">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#2563EB]">
                Core Capabilities
              </p>
              <h2 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
                Everything Needed to Run Campus Placements
              </h2>
              <p className="mt-3 text-base leading-7 text-[#64748B]">
                Focused tools for discovering roles, submitting resumes, reviewing applicants, and
                overseeing campus outcomes.
              </p>
            </div>

            <div className="mt-10 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
              {PLATFORM_FEATURES.map((feature) => {
                const Icon = feature.icon;
                return (
                  <Card key={feature.title} variant="interactive" className="p-6">
                    <div className="inline-flex h-10 w-10 items-center justify-center rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] text-[#172554]">
                      <Icon className="h-5 w-5" aria-hidden="true" />
                    </div>
                    <h3 className="mt-4 text-base font-semibold text-[#0F172A]">{feature.title}</h3>
                    <p className="mt-2 text-sm leading-6 text-[#64748B]">{feature.description}</p>
                  </Card>
                );
              })}
            </div>
          </div>
        </section>

        {/* Section 5: Call to Action */}
        <section className="bg-white py-16 sm:py-20">
          <div className="saas-container">
            <div className="rounded-[14px] border border-[#E2E8F0] bg-[#EFF6FF]/60 px-6 py-12 text-center sm:px-12 sm:py-14">
              <h2 className="text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
                Your Next Opportunity Starts Here.
              </h2>
              <p className="mx-auto mt-3 max-w-xl text-base leading-7 text-[#64748B]">
                Create your CampusJobs account to explore active campus roles, manage your profile,
                and stay informed throughout the hiring process.
              </p>
              <div className="mt-7 flex flex-col items-center justify-center gap-3 sm:flex-row">
                <Link
                  to={dashboardRoute || '/register'}
                  className="inline-flex items-center justify-center gap-2 rounded-[10px] bg-[#2563EB] px-5 py-3 text-sm font-medium text-white shadow-sm transition-colors duration-150 hover:bg-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
                >
                  <span>{dashboardRoute ? 'Open Your Dashboard' : 'Create Your Account'}</span>
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Link>
                <Link
                  to="/jobs"
                  className="inline-flex items-center justify-center rounded-[10px] border border-[#E2E8F0] bg-white px-5 py-3 text-sm font-medium text-[#0F172A] transition-colors duration-150 hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
                >
                  Browse Open Roles
                </Link>
              </div>
            </div>
          </div>
        </section>
      </main>

      {/* Section 6: Footer */}
      <footer className="border-t border-[#E2E8F0] bg-[#F8FAFC] py-12">
        <div className="saas-container">
          <div className="grid gap-10 md:grid-cols-12">
            <div className="md:col-span-6">
              <Link
                to="/"
                className="inline-flex min-h-[44px] items-center gap-2.5 rounded-[10px] py-1 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
              >
                <span className="inline-flex h-8 w-8 items-center justify-center rounded-[10px] bg-[#2563EB] text-white">
                  <Briefcase className="h-4 w-4" strokeWidth={2.2} aria-hidden="true" />
                </span>
                <span className="text-base font-semibold tracking-tight text-[#0F172A]">
                  CampusJobs
                </span>
              </Link>
              <p className="mt-3 max-w-sm text-sm leading-6 text-[#64748B]">
                CampusJobs connects students, recruiters, and placement administrators in a clear,
                structured placement management workspace.
              </p>
            </div>

            <div className="grid grid-cols-2 gap-8 md:col-span-6 md:justify-items-end">
              <div>
                <h3 className="text-xs font-semibold uppercase tracking-wider text-[#0F172A]">
                  Platform
                </h3>
                <ul className="mt-2 space-y-0.5 text-sm">
                  <li>
                    <Link
                      to="/"
                      className="inline-flex min-h-[44px] min-w-[44px] items-center text-[#64748B] transition-colors hover:text-[#0F172A]"
                    >
                      Home
                    </Link>
                  </li>
                  <li>
                    <Link
                      to="/jobs"
                      className="inline-flex min-h-[44px] min-w-[44px] items-center text-[#64748B] transition-colors hover:text-[#0F172A]"
                    >
                      Find Jobs
                    </Link>
                  </li>
                  <li>
                    <a
                      href="#how-it-works"
                      className="inline-flex min-h-[44px] min-w-[44px] items-center text-[#64748B] transition-colors hover:text-[#0F172A]"
                    >
                      How It Works
                    </a>
                  </li>
                </ul>
              </div>

              <div>
                <h3 className="text-xs font-semibold uppercase tracking-wider text-[#0F172A]">
                  Account
                </h3>
                <ul className="mt-2 space-y-0.5 text-sm">
                  <li>
                    <Link
                      to="/login"
                      className="inline-flex min-h-[44px] min-w-[44px] items-center text-[#64748B] transition-colors hover:text-[#0F172A]"
                    >
                      Login
                    </Link>
                  </li>
                  <li>
                    <Link
                      to="/register"
                      className="inline-flex min-h-[44px] min-w-[44px] items-center text-[#64748B] transition-colors hover:text-[#0F172A]"
                    >
                      Get Started
                    </Link>
                  </li>
                  <li>
                    <Link
                      to="/forgot-password"
                      className="inline-flex min-h-[44px] min-w-[44px] items-center text-[#64748B] transition-colors hover:text-[#0F172A]"
                    >
                      Reset Password
                    </Link>
                  </li>
                </ul>
              </div>
            </div>
          </div>

          <div className="mt-10 border-t border-[#E2E8F0] pt-6 text-xs text-[#64748B]">
            <p>&copy; 2026 CampusJobs. All rights reserved.</p>
          </div>
        </div>
      </footer>
    </div>
  );
};

export default HomePage;
