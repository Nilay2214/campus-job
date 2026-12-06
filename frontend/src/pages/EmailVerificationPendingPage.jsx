import { Link, useLocation } from 'react-router-dom';
import { ArrowLeft, MailCheck } from 'lucide-react';
import AuthShell from '../components/auth/AuthShell';
import ResendVerificationForm from '../components/auth/ResendVerificationForm';
import Alert from '../components/ui/Alert';
import { maskEmailForDisplay } from '../utils/authValidation';

const EmailVerificationPendingPage = () => {
  const location = useLocation();
  const pendingEmail = (location.state?.email || '').trim();
  const maskedEmail = maskEmailForDisplay(pendingEmail);

  return (
    <AuthShell
      variant="centered"
      title="Check Your Inbox"
      subtitle="Your account has been created, and one quick verification step is required before signing in."
      icon={<MailCheck className="h-5 w-5" aria-hidden="true" />}
    >
      <div className="space-y-5">
        <Alert variant="information" title="Email Verification Required">
          {maskedEmail ? (
            <>
              We prepared a verification link for <strong>{maskedEmail}</strong>. Open the link in
              your inbox (valid for 24 hours) to activate your account and receive your welcome
              email.
            </>
          ) : (
            <>
              Please open the verification link sent to your registered email address (valid for 24
              hours). Once verified, your account will be activated for sign in.
            </>
          )}
        </Alert>

        <div className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 text-xs leading-5 text-[#64748B]">
          <p className="font-semibold text-[#0F172A]">Did not receive the email?</p>
          <ul className="mt-1.5 list-disc space-y-1 pl-4">
            <li>Check your spam or promotions folder in case it was filtered.</li>
            <li>Make sure you entered the right email address during registration.</li>
            <li>You can request a fresh verification link below after the cooldown timer.</li>
          </ul>
        </div>

        <ResendVerificationForm
          initialEmail={pendingEmail}
          allowMaskedSummary={Boolean(pendingEmail)}
          buttonLabel="Resend Verification Email"
        />

        <div className="border-t border-[#E2E8F0] pt-4">
          <Link
            to="/login"
            className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2.5 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Back to Login</span>
          </Link>
        </div>
      </div>
    </AuthShell>
  );
};

export default EmailVerificationPendingPage;
