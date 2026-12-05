const Skeleton = ({ className = '' }) => (
  <div
    className={`animate-pulse rounded-[10px] bg-slate-200/80 ${className}`}
    aria-hidden="true"
  />
);

export default Skeleton;
