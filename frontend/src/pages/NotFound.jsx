import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, Briefcase, Home, SearchX } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import Button from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import SkipLink from '../components/ui/SkipLink';

const ROLE_DASHBOARD = {
  STUDENT: { to: '/dashboard', label: 'Go to Dashboard' },
  RECRUITER: { to: '/recruiter/dashboard', label: 'Go to Recruiter Dashboard' },
  ADMIN: { to: '/admin/dashboard', label: 'Go to Admin Dashboard' },
};

/**
 * NotFound
 * 404 fallback page styled with the CampusJobs light design system and role-aware navigation.
 */
const NotFound = () => {
  const navigate = useNavigate();
  const { isAuthenticated, role } = useAuth();

  const normalizedRole = role ? String(role).toUpperCase() : '';
  const primaryDestination =
    isAuthenticated && ROLE_DASHBOARD[normalizedRole]
      ? ROLE_DASHBOARD[normalizedRole]
      : { to: '/', label: 'Go to Home' };

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#F8FAFC] p-4 text-[#0F172A]">
      <SkipLink />
      <main id="main-content" tabIndex={-1} className="flex w-full justify-center focus:outline-none">
        <Card className="w-full max-w-lg p-8 text-center">
        <div className="mx-auto inline-flex h-16 w-16 items-center justify-center rounded-[14px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
          <SearchX className="h-8 w-8" aria-hidden="true" />
        </div>

        <p className="mt-5 text-xs font-semibold uppercase tracking-wider text-[#2563EB]">
          Error 404
        </p>
        <h1 className="mt-1 text-3xl font-bold tracking-tight text-[#0F172A]">Page not found</h1>
        <p className="mt-2 text-sm leading-6 text-[#64748B]">
          The page you are looking for does not exist, was moved, or is unavailable for your
          account.
        </p>

        <div className="mt-6 flex flex-col gap-2.5 sm:flex-row sm:justify-center">
          <Button
            type="button"
            variant="primary"
            onClick={() => navigate(primaryDestination.to)}
            className="min-h-[42px]"
          >
            <Home className="h-4 w-4" aria-hidden="true" />
            <span>{primaryDestination.label}</span>
          </Button>

          <Link
            to="/jobs"
            className="inline-flex min-h-[42px] items-center justify-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
          >
            <Briefcase className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
            <span>Browse Jobs</span>
          </Link>

          <Button
            type="button"
            variant="outline"
            onClick={() => navigate(-1)}
            className="min-h-[42px]"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Go Back</span>
          </Button>
        </div>
        </Card>
      </main>
    </div>
  );
};

export default React.memo(NotFound);
