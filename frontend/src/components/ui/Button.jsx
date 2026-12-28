import React from 'react';

const variants = {
  primary:
    'bg-[#2563EB] text-white hover:bg-[#1D4ED8] border border-transparent shadow-[0_1px_2px_rgba(15,23,42,0.06)]',
  secondary:
    'bg-[#EFF6FF] text-[#172554] hover:bg-blue-100 border border-blue-200',
  outline:
    'bg-white text-[#0F172A] border border-[#E2E8F0] hover:bg-[#F8FAFC] hover:border-slate-300',
  ghost:
    'bg-transparent text-[#64748B] hover:bg-[#F8FAFC] hover:text-[#0F172A] border border-transparent',
  danger:
    'bg-[#DC2626] text-white hover:bg-red-700 border border-transparent shadow-[0_1px_2px_rgba(15,23,42,0.06)]',
  success:
    'bg-[#16A34A] text-white hover:bg-green-700 border border-transparent shadow-[0_1px_2px_rgba(15,23,42,0.06)]',
};

const sizes = {
  sm: 'min-h-[44px] px-3 py-2 text-xs',
  md: 'min-h-[44px] px-4 py-2 text-sm',
  lg: 'min-h-[44px] px-5 py-2.5 text-sm sm:text-base',
};

const Button = React.forwardRef(
  ({ variant = 'primary', size = 'md', type = 'button', className = '', loading = false, disabled = false, children, ...props }, ref) => {
    const resolvedVariant = variants[variant] || variants.primary;
    const resolvedSize = sizes[size] || sizes.md;
    const isDisabled = Boolean(loading || disabled);

    return (
      <button
        ref={ref}
        type={type}
        className={`inline-flex items-center justify-center gap-2 rounded-[10px] font-medium transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40 focus-visible:ring-offset-2 disabled:opacity-55 disabled:cursor-not-allowed ${resolvedVariant} ${resolvedSize} ${className}`}
        disabled={isDisabled}
        aria-busy={loading ? 'true' : undefined}
        {...props}
      >
        {loading && (
          <span
            className="h-4 w-4 animate-spin rounded-full border-2 border-current border-t-transparent opacity-80"
            aria-hidden="true"
          />
        )}
        {children}
      </button>
    );
  }
);
Button.displayName = 'Button';

export default Button;
