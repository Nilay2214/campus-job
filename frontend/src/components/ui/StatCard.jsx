import React from 'react';
import { Link } from 'react-router-dom';
import { Card } from './Card';

/**
 * Reusable statistics card. Renders as a React Router Link when `to` is given,
 * an accessible button when `onClick` is given, or a static card otherwise.
 *
 * @param {Object} props
 * @param {string} props.title
 * @param {number|string} props.value
 * @param {React.ReactNode} [props.icon]
 * @param {string} [props.iconClass]
 * @param {string} [props.hint]
 * @param {string} [props.sub]
 * @param {string} [props.to]
 * @param {Function} [props.onClick]
 * @param {string} [props.ariaLabel]
 * @param {string} [props.className]
 */
const StatCard = ({
  title,
  value = 0,
  icon,
  iconClass = 'border-blue-100 bg-[#EFF6FF] text-[#2563EB]',
  hint,
  sub,
  to,
  onClick,
  ariaLabel,
  className = '',
}) => {
  const subtitle = hint ?? sub;
  const isInteractive = Boolean(to || onClick);
  const interactiveCardClasses = isInteractive
    ? 'cursor-pointer transition-all duration-150 hover:border-slate-300 hover:shadow-[0_1px_2px_rgba(15,23,42,0.06),0_4px_12px_rgba(15,23,42,0.05)]'
    : '';

  const cardContent = (
    <Card variant="stat" className={`${interactiveCardClasses} ${className}`.trim()}>
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p
            className={`truncate text-sm font-medium text-[#64748B] ${
              isInteractive ? 'transition-colors group-hover:text-[#0F172A]' : ''
            }`}
          >
            {title}
          </p>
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

  const label = ariaLabel || `${title}: ${value ?? 0}`;
  const wrapperClass =
    'group block w-full rounded-[12px] text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] focus-visible:ring-offset-2';

  if (to) {
    return (
      <Link to={to} aria-label={label} className={wrapperClass}>
        {cardContent}
      </Link>
    );
  }

  if (onClick) {
    return (
      <button type="button" onClick={onClick} aria-label={label} className={wrapperClass}>
        {cardContent}
      </button>
    );
  }

  return cardContent;
};

export default StatCard;
