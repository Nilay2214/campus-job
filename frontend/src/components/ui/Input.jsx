import React, { useId } from 'react';

const Input = React.forwardRef(
  (
    {
      label,
      id,
      helperText,
      error,
      leftIcon = null,
      rightElement = null,
      className = '',
      containerClassName = '',
      ...props
    },
    ref
  ) => {
    const generatedId = useId();
    const inputId = id || generatedId;
    const describedBy = error
      ? `${inputId}-error`
      : helperText
      ? `${inputId}-helper`
      : undefined;

    const paddingClasses = `${leftIcon ? 'pl-10' : 'pl-3.5'} ${rightElement ? 'pr-11' : 'pr-3.5'}`;

    return (
      <div className={`w-full ${containerClassName}`}>
        {label ? (
          <label
            htmlFor={inputId}
            className="mb-1.5 block text-sm font-medium text-[#0F172A]"
          >
            {label}
          </label>
        ) : null}
        <div
          className={`flex items-center rounded-[10px] border bg-white transition-colors focus-within:ring-2 ${
            error
              ? 'border-[#DC2626] focus-within:border-[#DC2626] focus-within:ring-[#DC2626]/20'
              : 'border-[#E2E8F0] focus-within:border-[#2563EB] focus-within:ring-[#2563EB]/20'
          }`}
        >
          {leftIcon ? (
            <span
              className="pointer-events-none pl-3.5 text-[#64748B] flex items-center"
              aria-hidden="true"
            >
              {leftIcon}
            </span>
          ) : null}
          <input
            ref={ref}
            id={inputId}
            aria-invalid={error ? 'true' : undefined}
            aria-describedby={describedBy}
            className={`min-h-[44px] w-full min-w-0 flex-1 rounded-[10px] bg-transparent py-2.5 text-sm text-[#0F172A] placeholder:text-[#64748B]/70 focus:outline-none disabled:cursor-not-allowed disabled:bg-[#F8FAFC] disabled:text-[#64748B] ${
              leftIcon ? 'pl-2.5' : 'pl-3.5'
            } ${rightElement ? 'pr-2' : 'pr-3.5'} ${className}`}
            {...props}
          />
          {rightElement ? (
            <div className="shrink-0 flex items-center">
              {rightElement}
            </div>
          ) : null}
        </div>
        {error ? (
          <p id={`${inputId}-error`} className="mt-1.5 text-xs font-medium text-[#DC2626]">
            {error}
          </p>
        ) : helperText ? (
          <p id={`${inputId}-helper`} className="mt-1.5 text-xs text-[#64748B]">
            {helperText}
          </p>
        ) : null}
      </div>
    );
  }
);
Input.displayName = 'Input';

export default Input;
