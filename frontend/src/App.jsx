import { Suspense, lazy } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { ToastContainer } from 'react-toastify';
import 'react-toastify/dist/ReactToastify.css';

import Layout from './components/layout/Layout';
import Spinner from './components/ui/Spinner';

// Auth pages are loaded eagerly for instant first-paint.
import HomePage from './pages/HomePage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import EmailVerificationPendingPage from './pages/EmailVerificationPendingPage';
import VerifyEmailPage from './pages/VerifyEmailPage';
import ForgotPasswordPage from './pages/ForgotPasswordPage';
import ResetPasswordPage from './pages/ResetPasswordPage';
import OnboardingMobilePage from './pages/OnboardingMobilePage';
import NotFound from './pages/NotFound';

// Route-based code splitting (React.lazy). Each group is a separate chunk.
// Jobs
const JobList = lazy(() => import('./pages/jobs/JobList'));
const JobDetails = lazy(() => import('./pages/jobs/JobDetails'));

// Student
const StudentDashboard = lazy(() => import('./pages/dashboard/StudentDashboard'));
const MyApplications = lazy(() => import('./pages/applications/MyApplications'));
const StudentProfile = lazy(() => import('./pages/profile/StudentProfile'));
const ResumeUpload = lazy(() => import('./pages/profile/ResumeUpload'));

// Recruiter
const RecruiterDashboard = lazy(() => import('./pages/recruiter/RecruiterDashboard'));
const PostJob = lazy(() => import('./pages/recruiter/PostJob'));
const ManageJobs = lazy(() => import('./pages/recruiter/ManageJobs'));
const EditJob = lazy(() => import('./pages/recruiter/EditJob'));
const RecruiterApplications = lazy(() => import('./pages/recruiter/RecruiterApplications'));
const CandidateDetails = lazy(() => import('./pages/recruiter/CandidateDetails'));
const CompanyProfile = lazy(() => import('./pages/recruiter/CompanyProfile'));

// Admin
const AdminDashboard = lazy(() => import('./pages/admin/AdminDashboard'));
const ManageUsers = lazy(() => import('./pages/admin/ManageUsers'));
const AdminUserDetails = lazy(() => import('./pages/admin/AdminUserDetails'));
const ManageCompanies = lazy(() => import('./pages/admin/ManageCompanies'));
const AdminCompanyDetails = lazy(() => import('./pages/admin/AdminCompanyDetails'));
const AdminJobs = lazy(() => import('./pages/admin/AdminJobs'));
const AdminJobDetails = lazy(() => import('./pages/admin/AdminJobDetails'));
const AdminApplications = lazy(() => import('./pages/admin/AdminApplications'));
const AdminApplicationDetails = lazy(() => import('./pages/admin/AdminApplicationDetails'));
const PlacementAnalytics = lazy(() => import('./pages/admin/PlacementAnalytics'));
const Reports = lazy(() => import('./pages/admin/Reports'));
const AuditLogs = lazy(() => import('./pages/admin/AuditLogs'));

import { useAuth } from './context/AuthContext';

// Suspense fallback shown while a lazy route chunk loads.
const RouteFallback = () => (
  <main
    id="main-content"
    tabIndex={-1}
    className="min-h-screen bg-white flex flex-col items-center justify-center gap-3 text-[#64748B] focus:outline-none"
    role="status"
    aria-live="polite"
  >
    <h1 className="sr-only">Loading CampusJobs</h1>
    <Spinner />
    <span className="text-sm font-medium">Loading...</span>
  </main>
);

const withSuspense = (element) => <Suspense fallback={<RouteFallback />}>{element}</Suspense>;

const App = () => {
  const { isAuthenticated, role, user } = useAuth();
  const needsOnboarding = Boolean(isAuthenticated && user?.requiresPhoneOnboarding);
  const hasOnboardingToken = (() => {
    try {
      return Boolean(localStorage.getItem('onboardingToken'));
    } catch {
      return false;
    }
  })();
  const defaultRoleHome =
    role === 'RECRUITER' ? '/recruiter/dashboard' : role === 'ADMIN' ? '/admin/dashboard' : '/dashboard';

  // Route guard helpers (children wrapped in shared Layout + Suspense)
  const RequireAuth = ({ children }) => {
    if (!isAuthenticated) {
      return <Navigate to="/login" replace />;
    }
    if (needsOnboarding) {
      return <Navigate to="/onboarding/mobile" replace />;
    }
    return withSuspense(<Layout>{children}</Layout>);
  };

  const RequireRole = ({ role: requiredRole, children }) => {
    if (!isAuthenticated) {
      return <Navigate to="/login" replace />;
    }
    if (needsOnboarding) {
      return <Navigate to="/onboarding/mobile" replace />;
    }
    if (role !== requiredRole) {
      return <Navigate to={defaultRoleHome} replace />;
    }
    return withSuspense(<Layout>{children}</Layout>);
  };

  const PublicOnlyRoute = ({ children }) => {
    if (isAuthenticated) {
      if (needsOnboarding) {
        return <Navigate to="/onboarding/mobile" replace />;
      }
      return <Navigate to={defaultRoleHome} replace />;
    }
    return children;
  };

  return (
    <>
      <Routes>
        {/* Public Landing Page */}
        <Route path="/" element={<HomePage />} />

        {/* Auth (outside Layout, eager for first paint) */}
        <Route path="/login" element={<PublicOnlyRoute><LoginPage /></PublicOnlyRoute>} />
        <Route path="/register" element={<PublicOnlyRoute><RegisterPage /></PublicOnlyRoute>} />
        <Route
          path="/verify-email-pending"
          element={<PublicOnlyRoute><EmailVerificationPendingPage /></PublicOnlyRoute>}
        />
        <Route path="/verify-email" element={<VerifyEmailPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route
          path="/onboarding/mobile"
          element={
            hasOnboardingToken || needsOnboarding ? (
              <OnboardingMobilePage />
            ) : isAuthenticated ? (
              <Navigate to={defaultRoleHome} replace />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />

        {/* Any authenticated user (role-aware dashboard) */}
        <Route
          path="/dashboard"
          element={
            isAuthenticated ? (
              needsOnboarding ? (
                <Navigate to="/onboarding/mobile" replace />
              ) : role === 'STUDENT' ? (
                withSuspense(
                  <Layout>
                    <StudentDashboard />
                  </Layout>
                )
              ) : role === 'RECRUITER' ? (
                <Navigate to="/recruiter/dashboard" replace />
              ) : role === 'ADMIN' ? (
                <Navigate to="/admin/dashboard" replace />
              ) : (
                <Navigate to="/login" replace />
              )
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />

        {/* Jobs (STUDENT, RECRUITER, ADMIN) */}
        <Route path="/jobs" element={<RequireAuth><JobList /></RequireAuth>} />
        <Route path="/jobs/:jobId" element={<RequireAuth><JobDetails /></RequireAuth>} />

        {/* ===== STUDENT ROUTES ===== */}
        <Route
          path="/applications"
          element={<RequireRole role="STUDENT"><MyApplications /></RequireRole>}
        />
        <Route
          path="/profile"
          element={<RequireRole role="STUDENT"><StudentProfile /></RequireRole>}
        />
        <Route
          path="/profile/resume"
          element={<RequireRole role="STUDENT"><ResumeUpload /></RequireRole>}
        />
        <Route
          path="/resume"
          element={<RequireRole role="STUDENT"><ResumeUpload /></RequireRole>}
        />

        {/* ===== RECRUITER ROUTES ===== */}
        <Route
          path="/recruiter/dashboard"
          element={<RequireRole role="RECRUITER"><RecruiterDashboard /></RequireRole>}
        />
        <Route
          path="/recruiter"
          element={<RequireRole role="RECRUITER"><RecruiterDashboard /></RequireRole>}
        />
        <Route
          path="/recruiter/jobs"
          element={<RequireRole role="RECRUITER"><ManageJobs /></RequireRole>}
        />
        <Route
          path="/recruiter/manage-jobs"
          element={<RequireRole role="RECRUITER"><ManageJobs /></RequireRole>}
        />
        <Route
          path="/recruiter/jobs/new"
          element={<RequireRole role="RECRUITER"><PostJob /></RequireRole>}
        />
        <Route
          path="/recruiter/jobs/edit/:jobId"
          element={<RequireRole role="RECRUITER"><EditJob /></RequireRole>}
        />
        <Route
          path="/recruiter/jobs/:jobId/edit"
          element={<RequireRole role="RECRUITER"><EditJob /></RequireRole>}
        />
        <Route
          path="/recruiter/applications"
          element={<RequireRole role="RECRUITER"><RecruiterApplications /></RequireRole>}
        />
        <Route
          path="/recruiter/jobs/:jobId/applications"
          element={<RequireRole role="RECRUITER"><RecruiterApplications /></RequireRole>}
        />
        <Route
          path="/recruiter/candidates/:studentId"
          element={<RequireRole role="RECRUITER"><CandidateDetails /></RequireRole>}
        />
        <Route
          path="/recruiter/profile"
          element={<RequireRole role="RECRUITER"><CompanyProfile /></RequireRole>}
        />

        {/* ===== ADMIN ROUTES ===== */}
        <Route
          path="/admin/dashboard"
          element={<RequireRole role="ADMIN"><AdminDashboard /></RequireRole>}
        />
        <Route
          path="/admin"
          element={<RequireRole role="ADMIN"><AdminDashboard /></RequireRole>}
        />
        <Route
          path="/admin/users"
          element={<RequireRole role="ADMIN"><ManageUsers /></RequireRole>}
        />
        <Route
          path="/admin/users/:userId"
          element={<RequireRole role="ADMIN"><AdminUserDetails /></RequireRole>}
        />
        <Route
          path="/admin/companies"
          element={<RequireRole role="ADMIN"><ManageCompanies /></RequireRole>}
        />
        <Route
          path="/admin/companies/:companyId"
          element={<RequireRole role="ADMIN"><AdminCompanyDetails /></RequireRole>}
        />
        <Route
          path="/admin/jobs"
          element={<RequireRole role="ADMIN"><AdminJobs /></RequireRole>}
        />
        <Route
          path="/admin/jobs/:jobId"
          element={<RequireRole role="ADMIN"><AdminJobDetails /></RequireRole>}
        />
        <Route
          path="/admin/applications"
          element={<RequireRole role="ADMIN"><AdminApplications /></RequireRole>}
        />
        <Route
          path="/admin/applications/:applicationId"
          element={<RequireRole role="ADMIN"><AdminApplicationDetails /></RequireRole>}
        />
        <Route
          path="/admin/reports"
          element={<RequireRole role="ADMIN"><Reports /></RequireRole>}
        />
        <Route
          path="/admin/analytics"
          element={<RequireRole role="ADMIN"><PlacementAnalytics /></RequireRole>}
        />
        <Route
          path="/admin/audit-logs"
          element={<RequireRole role="ADMIN"><AuditLogs /></RequireRole>}
        />

        {/* Unknown routes -> NotFound */}
        <Route path="*" element={<NotFound />} />
      </Routes>
      <ToastContainer position="top-right" theme="light" />
    </>
  );
};

export default App;
