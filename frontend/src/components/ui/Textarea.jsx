import React, { useId } from 'react';

const Textarea = React.forwardRef(
  ({ label, id, helperText, error, rows = 4, className = '', containerClassName = '', ...props }, ref) => {
    const generatedId = useId();
    const textareaId = id || generatedId;
    const describedBy = error
      ? `${textareaId}-error`
      : helperText
      ? `${textareaId}-helper`
      : undefined;

    return (
      <div className={`w-full ${containerClassName}`}>
        {label ? (
          <label
            htmlFor={textareaId}
            className="mb-1.5 block text-sm font-medium text-[#0F172A]"
          >
            {label}
          </label>
        ) : null}
        <textarea
          ref={ref}
          id={textareaId}
          rows={rows}
          aria-invalid={error ? 'true' : undefined}
          aria-describedby={describedBy}
          className={`w-full rounded-[10px] border bg-white px-3.5 py-2 text-sm text-[#0F172A] placeholder:text-[#64748B]/70 transition-colors focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-[#F8FAFC] disabled:text-[#64748B] ${
            error
              ? 'border-[#DC2626] focus:border-[#DC2626] focus:ring-[#DC2626]/20'
              : 'border-[#E2E8F0] focus:border-[#2563EB] focus:ring-[#2563EB]/20'
          } ${className}`}
          {...props}
        />
        {error ? (
          <p id={`${textareaId}-error`} className="mt-1.5 text-xs font-medium text-[#DC2626]">
            {error}
          </p>
        ) : helperText ? (
          <p id={`${textareaId}-helper`} className="mt-1.5 text-xs text-[#64748B]">
            {helperText}
          </p>
        ) : null}
      </div>
    );
  }
);
Textarea.displayName = 'Textarea';

export default Textarea;
