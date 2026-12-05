import React from 'react';
import { Card } from './Card';

/**
 * Reusable statistics card.
 *
 * @param {Object} props
 * @param {string} props.title
 * @param {number|string} props.value
 * @param {React.ReactNode} [props.icon]
 * @param {string} [props.iconClass]
 * @param {string} [props.hint]
 * @param {string} [props.sub]
 */
const StatCard = ({
  title,
  value = 0,
  icon,
  iconClass = 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
  hint,
  sub,
}) => {
  const subtitle = hint ?? sub;
  return (
    <Card variant="stat" className="transition-colors duration-150 hover:border-slate-300">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="truncate text-sm font-medium text-[#64748B]">{title}</p>
          <p className="mt-2 text-3xl font-bold tracking-tight text-[#0F172A]">{value ?? 0}</p>
          {subtitle ? <p className="mt-1 text-xs text-[#64748B]">{subtitle}</p> : null}
        </div>
        {icon ? (
          <div
            className={`grid h-10 w-10 shrink-0 place-items-center rounded-[10px] border ${iconClass}`}
          >
            {icon}
          </div>
        ) : null}
      </div>
    </Card>
  );
};

export default StatCard;
