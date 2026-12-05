import React from 'react';
import { Link } from 'react-router-dom';
import { ChevronRight, ClipboardList, FileUp, Search, User } from 'lucide-react';
import { Card } from '../ui/Card';

const QUICK_ACTIONS = [
  {
    to: '/jobs',
    label: 'Find Jobs',
    description: 'Browse open campus placements',
    icon: Search,
  },
  {
    to: '/applications',
    label: 'My Applications',
    description: 'Track submitted application status',
    icon: ClipboardList,
  },
  {
    to: '/profile',
    label: 'My Profile',
    description: 'Update academics, CGPA & skills',
    icon: User,
  },
  {
    to: '/profile/resume',
    label: 'Upload Resume',
    description: 'Manage your PDF resume',
    icon: FileUp,
  },
];

const QuickActionsCard = () => (
  <Card className="p-5 sm:p-6">
    <h2 className="text-base font-semibold text-[#0F172A]">Quick Actions</h2>
    <p className="mt-1 text-xs text-[#64748B]">Jump directly to common student tasks.</p>

    <nav aria-label="Student quick actions" className="mt-4 space-y-2.5">
      {QUICK_ACTIONS.map(({ to, label, description, icon: Icon }) => (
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
);

export default React.memo(QuickActionsCard);
