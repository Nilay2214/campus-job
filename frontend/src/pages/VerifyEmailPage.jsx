import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ArrowLeft, CheckCircle2, KeyRound, MailCheck, ShieldAlert } from 'lucide-react';
import { verifyEmail } from '../services/authService';
import AuthShell from '../components/auth/AuthShell';
import ResendVerificationForm from '../components/auth/ResendVerificationForm';
import Alert from '../components/ui/Alert';
import Button from '../components/ui/Button';
import Input from '../components/ui/Input';
import Spinner from '../components/ui/Spinner';
import { extractAuthErrorMessage } from '../utils/authValidation';

const VerifyEmailPage = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const initialQueryToken = (searchParams.get('token') || '').trim();

  const [status, setStatus] = useState(initialQueryToken ? 'verifying' : 'idle'); // 'idle' | 'verifying' | 'verified' | 'error'
  const [message, setMessage] = useState('');
  const [manualToken, setManualToken] = useState('');
  const [tokenError, setTokenError] = useState('');
  const processedTokenRef = useRef('');

  const runVerification = async (rawToken) => {
    const cleanToken = (rawToken || '').trim();
    if (!cleanToken) {
      setTokenError('Verification token is required.');
      return;
    }

    setTokenError('');
    setStatus('verifying');
    setMessage('');
    try {
      const data = await verifyEmail(cleanToken);
      if (data?.onboardingToken) {
        try {
          localStorage.setItem('onboardingToken', data.onboardingToken);
        } catch {
          // The restricted token is still returned to the caller but cannot be persisted.
        }
      }
      const successMsg =
        data?.message ||
        (data?.onboardingToken
          ? 'Email verified. Verify your mobile number to finish setting up your account.'
          : 'Your email address has been verified successfully. You can now log in.');
      setStatus('verified');
      setMessage(successMsg);
      toast.success(
        data?.onboardingToken
          ? 'Email verified! Complete mobile verification to continue.'
          : 'Email verified! You can now sign in.'
      );
      if (data?.onboardingToken || data?.requiresPhoneOnboarding) {
        navigate('/onboarding/mobile', { replace: true });
      }
    } catch (error) {
      setStatus('error');
      setMessage(
        extractAuthErrorMessage(
          error,
          'This verification link is invalid, expired, or has already been used.'
        )
      );
    }
  };

  useEffect(() => {
    if (!initialQueryToken) return;
    if (processedTokenRef.current === initialQueryToken) return;
    processedTokenRef.current = initialQueryToken;

    // Remove the sensitive raw verification token from browser history/address bar immediately.
    try {
      if (typeof window !== 'undefined' && window.location.search) {
        window.history.replaceState(null, '', '/verify-email');
      }
    } catch {
      // ignore history errors
    }

    runVerification(initialQueryToken);
  }, [initialQueryToken]);

  const handleManualSubmit = async (e) => {
    e.preventDefault();
    if (status === 'verifying') return;
    await runVerification(manualToken);
  };

  return (
    <AuthShell
      variant="centered"
      title={
        status === 'verified'
          ? 'Email Verified'
          : status === 'error'
          ? 'Verification Issue'
          : 'Verify Your Email'
      }
      subtitle={
        status === 'verified'
          ? 'Your CampusJobs account is ready for sign in.'
          : 'Confirming ownership of your registered email address.'
      }
      icon={
        status === 'verified' ? (
          <CheckCircle2 className="h-5 w-5 text-[#16A34A]" aria-hidden="true" />
        ) : status === 'error' ? (
          <ShieldAlert className="h-5 w-5 text-[#DC2626]" aria-hidden="true" />
        ) : (
          <MailCheck className="h-5 w-5" aria-hidden="true" />
        )
      }
    >
      {status === 'verifying' ? (
        <div
          className="flex flex-col items-center justify-center gap-3 py-8 text-center"
          role="status"
          aria-live="polite"
        >
          <Spinner />
          <p className="text-sm font-medium text-[#0F172A]">Verifying your email address...</p>
          <p className="text-xs text-[#64748B]">Please wait a moment while we confirm your link.</p>
        </div>
      ) : status === 'verified' ? (
        <div className="space-y-5">
          <Alert variant="success" title="Email Address Confirmed">
            {message} Your role welcome email is on its way to your inbox.
          </Alert>

          <Link
            to="/login"
            className="inline-flex min-h-[44px] w-full items-center justify-center rounded-[10px] bg-[#2563EB] px-4 py-2.5 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
          >
            Login to CampusJobs
          </Link>
        </div>
      ) : (
        <div className="space-y-5">
          {status === 'error' ? (
            <Alert variant="danger" title="Unable to Verify Email">
              {message}
            </Alert>
          ) : (
            <Alert variant="information">
              Open the verification link from your email, paste your verification token below, or
              request a fresh link.
            </Alert>
          )}

          {status === 'idle' ? (
            <form onSubmit={handleManualSubmit} noValidate className="space-y-3">
              <Input
                id="verify-email-token"
                label="Verification Token"
                type="text"
                autoComplete="off"
                value={manualToken}
                onChange={(e) => {
                  setManualToken(e.target.value);
                  if (tokenError) setTokenError('');
                }}
                placeholder="Paste your verification token"
                leftIcon={<KeyRound className="h-4 w-4" />}
                error={tokenError}
              />
              <Button type="submit" variant="primary" className="w-full min-h-[44px]">
                Verify Email Address
              </Button>
            </form>
          ) : null}

          <div className="rounded-[12px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 space-y-3">
            <div>
              <p className="text-sm font-semibold text-[#0F172A]">Need a new verification link?</p>
              <p className="mt-0.5 text-xs text-[#64748B]">
                Enter your email address below and we will send a fresh verification link if your
                account still needs verification.
              </p>
            </div>
            <ResendVerificationForm buttonLabel="Resend Verification Email" />
          </div>

          <Link
            to="/login"
            className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2.5 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Back to Login</span>
          </Link>
        </div>
      )}
    </AuthShell>
  );
};

export default VerifyEmailPage;
