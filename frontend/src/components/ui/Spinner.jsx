const Spinner = ({ className = '' }) => (
  <span
    className={`inline-block h-5 w-5 animate-spin rounded-full border-2 border-[#2563EB] border-t-transparent ${className}`}
    role="status"
    aria-label="Loading"
  />
);

export default Spinner;
