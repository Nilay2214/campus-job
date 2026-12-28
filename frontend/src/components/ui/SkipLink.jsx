/**
 * Accessible skip-to-main-content link.
 * Visually hidden until focused via keyboard navigation, then appears fixed at top-left.
 */
const SkipLink = ({ targetId = 'main-content', children = 'Skip to main content' }) => (
  <a
    href={`#${targetId}`}
    className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[60] focus:inline-flex focus:min-h-[44px] focus:items-center focus:rounded-[10px] focus:border focus:border-[#2563EB]/30 focus:bg-white focus:px-4 focus:py-2.5 focus:text-sm focus:font-semibold focus:text-[#0F172A] focus:shadow-lg focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
  >
    {children}
  </a>
);

export default SkipLink;
