import { Inbox } from 'lucide-react';
import Button from './Button';

const EmptyState = ({
  icon: Icon = Inbox,
  title = 'No items found',
  description,
  actionLabel,
  onAction,
  headingLevel = 'h2',
  children,
  className = '',
}) => {
  const Heading = headingLevel === 'h3' ? 'h3' : 'h2';
  return (
    <div
      className={`rounded-[12px] border border-[#E2E8F0] bg-white px-6 py-12 text-center ${className}`}
    >
      <div className="mx-auto grid h-12 w-12 place-items-center rounded-[10px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
        <Icon className="h-5 w-5" aria-hidden="true" />
      </div>
      <Heading className="mt-4 text-base font-semibold text-[#0F172A]">{title}</Heading>
    {description ? (
      <p className="mx-auto mt-1.5 max-w-md text-sm text-[#64748B]">{description}</p>
    ) : null}
    {actionLabel && onAction ? (
      <div className="mt-5">
        <Button variant="primary" size="md" onClick={onAction}>
          {actionLabel}
        </Button>
      </div>
    ) : null}
    {children ? <div className="mt-5">{children}</div> : null}
    </div>
  );
};

export default EmptyState;
