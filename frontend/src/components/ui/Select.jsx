import React, { useId } from 'react';

const Select = React.forwardRef(
  ({ label, id, helperText, error, options, className = '', containerClassName = '', children, ...props }, ref) => {
    const generatedId = useId();
    const selectId = id || generatedId;
    const describedBy = error
      ? `${selectId}-error`
      : helperText
      ? `${selectId}-helper`
      : undefined;

    return (
      <div className={`w-full ${containerClassName}`}>
        {label ? (
          <label
            htmlFor={selectId}
            className="mb-1.5 block text-sm font-medium text-[#0F172A]"
          >
            {label}
          </label>
        ) : null}
        <select
          ref={ref}
          id={selectId}
          aria-invalid={error ? 'true' : undefined}
          aria-describedby={describedBy}
          className={`min-h-[44px] w-full rounded-[10px] border bg-white px-3.5 py-2 text-sm text-[#0F172A] transition-colors focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-[#F8FAFC] disabled:text-[#64748B] ${
            error
              ? 'border-[#DC2626] focus:border-[#DC2626] focus:ring-[#DC2626]/20'
              : 'border-[#E2E8F0] focus:border-[#2563EB] focus:ring-[#2563EB]/20'
          } ${className}`}
          {...props}
        >
          {Array.isArray(options)
            ? options.map((opt) => (
                <option key={opt.value} value={opt.value} disabled={opt.disabled}>
                  {opt.label}
                </option>
              ))
            : children}
        </select>
        {error ? (
          <p id={`${selectId}-error`} className="mt-1.5 text-xs font-medium text-[#DC2626]">
            {error}
          </p>
        ) : helperText ? (
          <p id={`${selectId}-helper`} className="mt-1.5 text-xs text-[#64748B]">
            {helperText}
          </p>
        ) : null}
      </div>
    );
  }
);
Select.displayName = 'Select';

export default Select;
