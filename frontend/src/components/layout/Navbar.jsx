import { useEffect, useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom';
import { Briefcase, LogOut, Menu, X } from 'lucide-react';
import { toast } from 'react-toastify';
import { useAuth } from '../../context/AuthContext';
import Badge from '../ui/Badge';

const ROLE_LINKS = {
  STUDENT: [
    { to: '/dashboard', label: 'Dashboard' },
    { to: '/jobs', label: 'Browse Jobs' },
    { to: '/applications', label: 'My Applications' },
    { to: '/profile', label: 'Profile' },
  ],
  RECRUITER: [
    { to: '/recruiter/dashboard', label: 'Dashboard' },
    { to: '/recruiter/jobs', label: 'Manage Jobs' },
    { to: '/recruiter/jobs/new', label: 'Post Job' },
    { to: '/recruiter/applications', label: 'Applications' },
    { to: '/recruiter/profile', label: 'Company Profile' },
  ],
  ADMIN: [
    { to: '/admin/dashboard', label: 'Dashboard' },
    { to: '/admin/users', label: 'Users' },
    { to: '/admin/companies', label: 'Companies' },
    { to: '/admin/jobs', label: 'Jobs' },
    { to: '/admin/applications', label: 'Applications' },
    { to: '/admin/analytics', label: 'Analytics' },
    { to: '/admin/reports', label: 'Reports' },
    { to: '/admin/audit-logs', label: 'Audit Logs' },
  ],
};

const ROLE_HOME = {
  STUDENT: '/dashboard',
  RECRUITER: '/recruiter/dashboard',
  ADMIN: '/admin/dashboard',
};

const ROLE_BADGE_VARIANT = {
  STUDENT: 'information',
  RECRUITER: 'success',
  ADMIN: 'neutral',
};

const isAuthItemActive = (itemTo, routerIsActive, pathname) => {
  if (itemTo === '/recruiter/jobs') {
    return pathname === '/recruiter/jobs' || /^\/recruiter\/jobs\/[^/]+\/edit$/.test(pathname);
  }
  if (itemTo === '/recruiter/applications') {
    return (
      pathname.startsWith('/recruiter/applications') ||
      /^\/recruiter\/jobs\/[^/]+\/applications$/.test(pathname) ||
      pathname.startsWith('/recruiter/candidates/')
    );
  }
  if (itemTo === '/admin/users') {
    return pathname.startsWith('/admin/users');
  }
  if (itemTo === '/admin/companies') {
    return pathname.startsWith('/admin/companies');
  }
  if (itemTo === '/admin/jobs') {
    return pathname.startsWith('/admin/jobs');
  }
  if (itemTo === '/admin/applications') {
    return pathname.startsWith('/admin/applications');
  }
  return routerIsActive;
};

const desktopNavLinkClass = ({ isActive }) =>
  [
    'inline-flex min-h-[44px] whitespace-nowrap items-center rounded-[10px] px-3 py-3 text-sm font-medium transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30',
    isActive
      ? 'bg-[#EFF6FF] text-[#2563EB]'
      : 'text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A]',
  ].join(' ');

const mobileNavLinkClass = ({ isActive }) =>
  [
    'flex min-h-[44px] items-center rounded-[10px] px-3.5 py-2.5 text-sm font-medium transition-colors duration-150',
    isActive
      ? 'bg-[#EFF6FF] text-[#2563EB]'
      : 'text-[#0F172A] hover:bg-[#F8FAFC]',
  ].join(' ');

/**
 * Top navigation bar supporting both public marketing routes and role-aware
 * authenticated portals with responsive mobile drawer navigation.
 */
const Navbar = () => {
  const { role, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [open, setOpen] = useState(false);

  const normalizedRole = role ? String(role).toUpperCase() : '';
  const isAuthenticated = Boolean(normalizedRole && ROLE_LINKS[normalizedRole]);
  const authLinks = isAuthenticated ? ROLE_LINKS[normalizedRole] : [];
  const brandHome = ROLE_HOME[normalizedRole] || '/';

  useEffect(() => {
    setOpen(false);
  }, [location.pathname, location.hash]);

  useEffect(() => {
    if (!open) return undefined;
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open]);

  const handleHowItWorksClick = (event) => {
    setOpen(false);
    if (location.pathname === '/') {
      const target = document.getElementById('how-it-works');
      if (target) {
        event.preventDefault();
        target.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    }
  };

  const handleLogout = () => {
    logout();
    setOpen(false);
    toast.success('Logged out successfully');
    navigate('/login');
  };

  return (
    <>
      <a href="#main-content" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-20 focus:z-[60] focus:rounded-[10px] focus:bg-white focus:px-4 focus:py-3 focus:text-sm focus:font-semibold focus:text-[#0F172A] focus:shadow-lg">
        Skip to main content
      </a>
      <header className="sticky top-0 z-40 border-b border-[#E2E8F0] bg-white">
      <nav
        aria-label="Main navigation"
        className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8"
      >
        {/* Left: Brand Logo & Wordmark */}
        <Link
          to={brandHome}
          className="inline-flex min-h-[44px] shrink-0 items-center gap-2.5 rounded-[10px] py-1 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
        >
          <span className="inline-flex h-9 w-9 items-center justify-center rounded-[10px] bg-[#2563EB] text-white shadow-sm">
            <Briefcase className="h-4 w-4" strokeWidth={2.2} aria-hidden="true" />
          </span>
          <span className="text-base font-semibold tracking-tight text-[#0F172A]">
            CampusJobs
          </span>
        </Link>

        {/* Center: Primary Navigation Links */}
        {isAuthenticated ? (
          <div className="hidden items-center gap-1 lg:flex">
            {authLinks.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.to === '/dashboard' || item.to === '/recruiter/dashboard' || item.to === '/admin/dashboard'}
                className={({ isActive }) =>
                  desktopNavLinkClass({
                    isActive: isAuthItemActive(item.to, isActive, location.pathname),
                  })
                }
              >
                {item.label}
              </NavLink>
            ))}
          </div>
        ) : (
          <div className="hidden items-center gap-1 lg:flex">
            <NavLink to="/" end className={desktopNavLinkClass}>
              Home
            </NavLink>
            <NavLink to="/jobs" className={desktopNavLinkClass}>
              Find Jobs
            </NavLink>
            <Link
              to="/#how-it-works"
              onClick={handleHowItWorksClick}
              className="inline-flex min-h-[44px] whitespace-nowrap items-center rounded-[10px] px-3 py-3 text-sm font-medium text-[#64748B] transition-colors duration-150 hover:bg-[#F8FAFC] hover:text-[#0F172A] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
            >
              About / How It Works
            </Link>
          </div>
        )}

        {/* Right: Actions */}
        <div className="hidden shrink-0 items-center gap-2.5 lg:flex">
          {isAuthenticated ? (
            <>
              <Badge variant={ROLE_BADGE_VARIANT[normalizedRole] || 'neutral'}>
                {normalizedRole}
              </Badge>
              <button
                type="button"
                onClick={handleLogout}
                className="inline-flex min-h-[44px] items-center gap-1.5 rounded-[10px] border border-[#E2E8F0] bg-white px-3.5 py-3 text-sm font-medium text-[#0F172A] transition-colors duration-150 hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
              >
                <LogOut className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
                <span>Logout</span>
              </button>
            </>
          ) : (
            <>
              <Link
                to="/login"
                className="inline-flex min-h-[44px] items-center justify-center rounded-[10px] px-3.5 py-3 text-sm font-medium text-[#0F172A] transition-colors duration-150 hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
              >
                Login
              </Link>
              <Link
                to="/register"
                className="inline-flex min-h-[44px] items-center justify-center rounded-[10px] bg-[#2563EB] px-4 py-3 text-sm font-medium text-white shadow-sm transition-colors duration-150 hover:bg-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
              >
                Get Started
              </Link>
            </>
          )}
        </div>

        {/* Mobile Menu Toggle */}
        <button
          type="button"
          onClick={() => setOpen((prev) => !prev)}
          aria-expanded={open}
          aria-controls="mobile-nav-drawer"
          aria-label={open ? 'Close navigation menu' : 'Open navigation menu'}
          className="inline-flex h-11 w-11 items-center justify-center rounded-[10px] border border-[#E2E8F0] bg-white text-[#0F172A] transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30 lg:hidden"
        >
          {open ? <X className="h-5 w-5" aria-hidden="true" /> : <Menu className="h-5 w-5" aria-hidden="true" />}
        </button>
      </nav>

      {/* Mobile Drawer */}
      {open && (
        <div
          id="mobile-nav-drawer"
          className="border-t border-[#E2E8F0] bg-white px-4 pb-5 pt-3 lg:hidden"
        >
          {isAuthenticated ? (
            <div className="space-y-1.5">
              <div className="mb-3 flex items-center justify-between border-b border-[#E2E8F0] pb-3">
                <span className="text-xs font-medium uppercase tracking-wider text-[#64748B]">
                  Signed in role
                </span>
                <Badge variant={ROLE_BADGE_VARIANT[normalizedRole] || 'neutral'}>
                  {normalizedRole}
                </Badge>
              </div>
              {authLinks.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.to === '/dashboard' || item.to === '/recruiter/dashboard' || item.to === '/admin/dashboard'}
                  className={({ isActive }) =>
                    mobileNavLinkClass({
                      isActive: isAuthItemActive(item.to, isActive, location.pathname),
                    })
                  }
                >
                  {item.label}
                </NavLink>
              ))}
              <div className="pt-3">
                <button
                  type="button"
                  onClick={handleLogout}
                  className="flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2.5 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC]"
                >
                  <LogOut className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
                  <span>Logout</span>
                </button>
              </div>
            </div>
          ) : (
            <div className="space-y-1.5">
              <NavLink to="/" end className={mobileNavLinkClass}>
                Home
              </NavLink>
              <NavLink to="/jobs" className={mobileNavLinkClass}>
                Find Jobs
              </NavLink>
              <Link
                to="/#how-it-works"
                onClick={handleHowItWorksClick}
                className="flex min-h-[44px] items-center rounded-[10px] px-3.5 py-2.5 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC]"
              >
                About / How It Works
              </Link>
              <div className="mt-4 grid grid-cols-2 gap-2.5 border-t border-[#E2E8F0] pt-4">
                <Link
                  to="/login"
                  className="inline-flex min-h-[44px] items-center justify-center rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2.5 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC]"
                >
                  Login
                </Link>
                <Link
                  to="/register"
                  className="inline-flex min-h-[44px] items-center justify-center rounded-[10px] bg-[#2563EB] px-4 py-2.5 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#1D4ED8]"
                >
                  Get Started
                </Link>
              </div>
            </div>
          )}
        </div>
      )}
      </header>
    </>
  );
};

export default Navbar;
