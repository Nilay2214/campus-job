import React from 'react';

const cardVariants = {
  default:
    'rounded-[12px] border border-[#E2E8F0] bg-white shadow-[0_1px_2px_rgba(15,23,42,0.04)]',
  compact:
    'rounded-[10px] border border-[#E2E8F0] bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]',
  interactive:
    'rounded-[12px] border border-[#E2E8F0] bg-white shadow-[0_1px_2px_rgba(15,23,42,0.04)] transition-all duration-150 hover:border-slate-300 hover:shadow-[0_6px_16px_rgba(15,23,42,0.06)]',
  stat:
    'rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)]',
};

const Card = React.forwardRef(({ variant = 'default', className = '', children, ...props }, ref) => {
  const variantClasses = cardVariants[variant] || cardVariants.default;
  return (
    <div ref={ref} className={`${variantClasses} ${className}`} {...props}>
      {children}
    </div>
  );
});
Card.displayName = 'Card';

const CardHeader = ({ className = '', children, ...props }) => (
  <div className={`p-5 pb-0 ${className}`} {...props}>
    {children}
  </div>
);

const CardTitle = ({ className = '', children, ...props }) => (
  <h3 className={`text-base font-semibold text-[#0F172A] ${className}`} {...props}>
    {children}
  </h3>
);

const CardDescription = ({ className = '', children, ...props }) => (
  <p className={`mt-1 text-sm text-[#64748B] ${className}`} {...props}>
    {children}
  </p>
);

const CardContent = ({ className = '', children, ...props }) => (
  <div className={`p-5 ${className}`} {...props}>
    {children}
  </div>
);

const CardFooter = ({ className = '', children, ...props }) => (
  <div className={`flex items-center gap-3 px-5 pb-5 ${className}`} {...props}>
    {children}
  </div>
);

export { Card, CardHeader, CardTitle, CardDescription, CardContent, CardFooter };
