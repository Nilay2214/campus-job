import Navbar from './Navbar';

/**
 * Shared layout wrapper for authenticated pages.
 * Renders the role-aware Navbar and page content on the light SaaS surface.
 */
const Layout = ({ children }) => {
  return (
    <div className="min-h-screen bg-[#F8FAFC] text-[#0F172A]">
      <Navbar />
      <main id="main-content" className="mx-auto w-full max-w-7xl px-4 py-8 sm:px-6 lg:px-8">{children}</main>
    </div>
  );
};

export default Layout;
