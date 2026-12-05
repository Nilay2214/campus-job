import React from 'react';

const variants = {
  // Primary semantic variants
  success: 'bg-green-50 text-[#16A34A] border-green-200',
  warning: 'bg-amber-50 text-[#D97706] border-amber-200',
  danger: 'bg-red-50 text-[#DC2626] border-red-200',
  information: 'bg-[#EFF6FF] text-[#2563EB] border-blue-200',
  info: 'bg-[#EFF6FF] text-[#2563EB] border-blue-200',
  neutral: 'bg-[#F8FAFC] text-[#64748B] border-[#E2E8F0]',

  // Backward-compatible variant aliases
  default: 'bg-[#F8FAFC] text-[#64748B] border-[#E2E8F0]',
  indigo: 'bg-[#EFF6FF] text-[#2563EB] border-blue-200',
  emerald: 'bg-green-50 text-[#16A34A] border-green-200',
  amber: 'bg-amber-50 text-[#D97706] border-amber-200',
  red: 'bg-red-50 text-[#DC2626] border-red-200',
  violet: 'bg-slate-100 text-[#172554] border-slate-200',
};

const Badge = ({ variant, tone, className = '', children, ...props }) => {
  const key = variant || tone || 'neutral';
  const resolved = variants[key] || variants.neutral;
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-medium ${resolved} ${className}`}
      {...props}
    >
      {children}
    </span>
  );
};

export default Badge;
