import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  ArrowLeft,
  ArrowRight,
  KeyRound,
  LogIn,
  Mail,
  Phone,
  RefreshCw,
} from 'lucide-react';
import { signInWithPopup } from 'firebase/auth';
import api from '../api/api';
import authService from '../services/authService';
import { useAuth } from '../context/AuthContext';
import { firebaseAuth, googleProvider, isFirebaseConfigured } from '../firebase';
import AuthShell from '../components/auth/AuthShell';
import PasswordInput from '../components/auth/PasswordInput';
import ResendVerificationForm from '../components/auth/ResendVerificationForm';
import Alert from '../components/ui/Alert';
import Button from '../components/ui/Button';
import Input from '../components/ui/Input';
import {
  extractAuthErrorMessage,
  normalizePhoneNumber,
  validateEmail,
  validateMobilePhone,
} from '../utils/authValidation';

const GoogleMark = () => (
  <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
    <path
      fill="#4285F4"
      d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
    />
    <path
      fill="#34A853"
      d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
    />
    <path
      fill="#FBBC05"
      d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"
    />
    <path
      fill="#EA4335"
      d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"
    />
  </svg>
);

const LoginPage = () => {
  const [authMethod, setAuthMethod] = useState('email'); // 'email' | 'mobile'

  // Email/Password state
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);

  // Mobile OTP state
  const [phoneNumber, setPhoneNumber] = useState('');
  const [otp, setOtp] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [otpLoading, setOtpLoading] = useState(false);
  const [verifyLoading, setVerifyLoading] = useState(false);
  const [resendCooldown, setResendCooldown] = useState(0);

  // Inline validation & feedback
  const [fieldErrors, setFieldErrors] = useState({});
  const [formAlert, setFormAlert] = useState(null); // { variant, message }
  const [emailVerificationRequired, setEmailVerificationRequired] = useState(false);

  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { login, logout } = useAuth();

  const isBusy = loading || googleLoading || otpLoading || verifyLoading;

  useEffect(() => {
    const errorParam = searchParams.get('error');
    if (errorParam) {
      setFormAlert({ variant: 'danger', message: decodeURIComponent(errorParam) });
    }
  }, [searchParams]);

  // Resend cooldown timer
  const cooldownActive = resendCooldown > 0;
  useEffect(() => {
    if (!cooldownActive) return undefined;
    const timer = setInterval(() => {
      setResendCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldownActive]);

  const handleRoleRedirect = (role) => {
    if (role === 'RECRUITER') {
      navigate('/recruiter/dashboard');
    } else if (role === 'ADMIN') {
      navigate('/admin/dashboard');
    } else {
      navigate('/dashboard');
    }
  };

  const clearErrorField = (field) => {
    setFieldErrors((prev) => (prev[field] ? { ...prev, [field]: '' } : prev));
  };

  const handleMethodSwitch = (method) => {
    setAuthMethod(method);
    setFieldErrors({});
    setFormAlert(null);
    setEmailVerificationRequired(false);
    if (method === 'email') {
      setOtpSent(false);
    }
  };

  const handleGoogleLogin = async () => {
    if (isBusy) return;
    setFormAlert(null);

    if (!isFirebaseConfigured) {
      setFormAlert({
        variant: 'warning',
        message: 'Google Sign-In is currently unavailable. Please use email and password or mobile OTP.',
      });
      return;
    }

    setGoogleLoading(true);
    try {
      const userCredential = await signInWithPopup(firebaseAuth, googleProvider);
      const idToken = await userCredential.user.getIdToken();

      const response = await api.post('/api/auth/firebase', { idToken });
      const {
        token,
        onboardingToken,
        role,
        requiresPhoneOnboarding,
        phoneVerified,
        phoneNumber: verifiedPhone,
        pendingPhoneNumber,
      } = response.data || {};
      const userEmail = userCredential.user.email || email;

      if (onboardingToken) {
        logout();
        try {
          localStorage.setItem('onboardingToken', onboardingToken);
        } catch {
          // ignore storage errors
        }
        toast.info('Please add your mobile number to finish setting up your account.');
        navigate('/onboarding/mobile', { replace: true });
        return;
      }

      login(token, role, {
        email: userEmail,
        role,
        requiresPhoneOnboarding: Boolean(requiresPhoneOnboarding),
        phoneVerified: Boolean(phoneVerified),
        phoneNumber: verifiedPhone ?? null,
        pendingPhoneNumber: pendingPhoneNumber ?? null,
      });
      if (requiresPhoneOnboarding) {
        toast.info('Please add your mobile number to finish setting up your account.');
        navigate('/onboarding/mobile', { replace: true });
        return;
      }
      toast.success('Welcome back!');
      handleRoleRedirect(role);
    } catch (error) {
      if (error?.code === 'auth/popup-closed-by-user') {
        toast.info('Google sign-in was cancelled');
      } else if (error?.code === 'auth/popup-blocked') {
        setFormAlert({
          variant: 'danger',
          message: 'Popup was blocked by your browser. Please allow popups for this site and try again.',
        });
      } else if (error?.code === 'auth/network-request-failed') {
        setFormAlert({
          variant: 'danger',
          message: 'Network error during Google sign-in. Please check your connection and try again.',
        });
      } else {
        setFormAlert({
          variant: 'danger',
          message: extractAuthErrorMessage(error, 'Google authentication failed. Please try again.'),
        });
      }
    } finally {
      setGoogleLoading(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (isBusy) return;
    setFormAlert(null);
    setEmailVerificationRequired(false);

    const emailErr = validateEmail(email);
    const passwordErr = password ? '' : 'Password is required.';
    if (emailErr || passwordErr) {
      setFieldErrors({ email: emailErr, password: passwordErr });
      return;
    }

    setLoading(true);
    try {
      const cleanEmail = email.trim();
      const response = await api.post('/api/auth/login', { email: cleanEmail, password });
      const {
        token,
        onboardingToken,
        role,
        requiresPhoneOnboarding,
        phoneVerified,
        phoneNumber: verifiedPhone,
        pendingPhoneNumber,
      } = response.data || {};
      if (onboardingToken) {
        logout();
        try {
          localStorage.setItem('onboardingToken', onboardingToken);
        } catch {
          // ignore storage errors
        }
        toast.info('Please verify your mobile number to finish setting up your account.');
        navigate('/onboarding/mobile', { replace: true });
        return;
      }
      if (!token) {
        setEmailVerificationRequired(true);
        setFormAlert({
          variant: 'warning',
          message: 'Please verify your email address before signing in.',
        });
        return;
      }
      login(token, role, {
        email: cleanEmail,
        role,
        requiresPhoneOnboarding: Boolean(requiresPhoneOnboarding),
        phoneVerified: Boolean(phoneVerified),
        phoneNumber: verifiedPhone ?? null,
        pendingPhoneNumber: pendingPhoneNumber ?? null,
      });
      if (requiresPhoneOnboarding) {
        navigate('/onboarding/mobile', { replace: true });
        return;
      }
      toast.success('Welcome back!');
      handleRoleRedirect(role);
    } catch (error) {
      const status = error?.status ?? error?.response?.status;
      const needsVerification =
        status === 403 &&
        (error?.details?.code === 'EMAIL_NOT_VERIFIED' ||
          error?.details?.requiresEmailVerification);
      setEmailVerificationRequired(Boolean(needsVerification));
      setFormAlert({
        variant: status === 429 || needsVerification ? 'warning' : 'danger',
        message: extractAuthErrorMessage(error, 'Invalid email or password'),
      });
    } finally {
      setLoading(false);
    }
  };

  const handleRequestOtp = async (e) => {
    if (e) e.preventDefault();
    if (isBusy) return;
    setFormAlert(null);

    const phoneError = validateMobilePhone(phoneNumber);
    if (phoneError) {
      setFieldErrors({ phoneNumber: phoneError });
      return;
    }
    const normalizedPhone = normalizePhoneNumber(phoneNumber);

    setOtpLoading(true);
    try {
      const data = await authService.requestMobileOtp(normalizedPhone);
      toast.success(data.message || 'OTP sent successfully!');
      setPhoneNumber(normalizedPhone);
      setOtpSent(true);
      setResendCooldown(60);
    } catch (error) {
      if (error?.status === 429 && error?.retryAfterSeconds) {
        setResendCooldown(error.retryAfterSeconds);
      }
      const status = error?.status ?? error?.response?.status;
      setFormAlert({
        variant: status === 429 ? 'warning' : 'danger',
        message: extractAuthErrorMessage(error, 'Failed to request OTP. Please try again.'),
      });
    } finally {
      setOtpLoading(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    if (isBusy) return;
    setFormAlert(null);

    const phoneError = validateMobilePhone(phoneNumber);
    if (phoneError) {
      setFieldErrors({ phoneNumber: phoneError });
      return;
    }
    const normalizedPhone = normalizePhoneNumber(phoneNumber);

    const cleanOtp = (otp || '').trim();
    if (!/^\d{6}$/.test(cleanOtp)) {
      setFieldErrors({ otp: 'Please enter the complete 6-digit OTP.' });
      return;
    }

    setVerifyLoading(true);
    try {
      const data = await authService.verifyMobileOtp(normalizedPhone, cleanOtp);
      const { token, role } = data;
      login(token, role, {
        phoneNumber: normalizedPhone,
        phoneVerified: true,
        requiresPhoneOnboarding: false,
        role,
      });
      toast.success('Mobile verification successful!');
      handleRoleRedirect(role);
    } catch (error) {
      const status = error?.status ?? error?.response?.status;
      setFormAlert({
        variant: status === 429 ? 'warning' : 'danger',
        message: extractAuthErrorMessage(error, 'OTP verification failed. Please try again.'),
      });
    } finally {
      setVerifyLoading(false);
    }
  };

  return (
    <AuthShell
      variant="split"
      title="Welcome Back"
      subtitle="Sign in to continue your career journey with CampusJobs."
      sideEyebrow="CampusJobs Workspace"
      sideHeading="Manage Your Campus Placement Journey"
      sideDescription="Sign in as a student, recruiter, or placement administrator with role-based access."
    >
      {formAlert ? (
        <Alert variant={formAlert.variant} className="mb-5">
          {formAlert.message}
        </Alert>
      ) : null}

      {emailVerificationRequired ? (
        <div className="mb-5 rounded-[12px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 space-y-3">
          <p className="text-xs font-medium text-[#0F172A]">
            Need a new verification link for your account?
          </p>
          <ResendVerificationForm
            initialEmail={email.trim()}
            allowMaskedSummary
            compact
            buttonLabel="Resend Verification Email"
          />
          <div className="text-right">
            <Link
              to="/verify-email-pending"
              state={{ email: email.trim() }}
              className="text-xs font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
            >
              View verification instructions
            </Link>
          </div>
        </div>
      ) : null}

      {/* Google Sign-In Button (Firebase Auth) */}
      <div className="space-y-2">
        <Button
          type="button"
          variant="outline"
          onClick={handleGoogleLogin}
          loading={googleLoading}
          disabled={isBusy || !isFirebaseConfigured}
          title={
            isFirebaseConfigured
              ? 'Sign in with Google'
              : 'Google Sign-In is unavailable because Firebase authentication is not configured'
          }
          className="w-full min-h-[44px]"
        >
          {!googleLoading ? <GoogleMark /> : null}
          <span>
            {!isFirebaseConfigured
              ? 'Google Sign-In Unavailable'
              : googleLoading
              ? 'Connecting to Google...'
              : 'Continue with Google'}
          </span>
        </Button>
        {!isFirebaseConfigured ? (
          <p className="text-center text-xs text-[#64748B]">
            Firebase OAuth is not configured in this environment. Use Email Login or Mobile OTP
            below.
          </p>
        ) : null}
      </div>

      <div className="my-5 flex items-center gap-3">
        <span className="h-px flex-1 bg-[#E2E8F0]" aria-hidden="true" />
        <span className="text-xs font-medium uppercase tracking-wider text-[#64748B]">or</span>
        <span className="h-px flex-1 bg-[#E2E8F0]" aria-hidden="true" />
      </div>

      {/* Method Switcher Tabs */}
      <div
        role="tablist"
        aria-label="Sign in method"
        className="mb-5 grid grid-cols-2 gap-1 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-1"
      >
        <button
          type="button"
          role="tab"
          aria-selected={authMethod === 'email'}
          onClick={() => handleMethodSwitch('email')}
          className={`flex min-h-[44px] items-center justify-center gap-2 rounded-[8px] px-3 py-1.5 text-xs font-semibold transition-colors ${
            authMethod === 'email'
              ? 'bg-white text-[#0F172A] shadow-sm'
              : 'text-[#64748B] hover:text-[#0F172A]'
          }`}
        >
          <Mail className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Email Login</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={authMethod === 'mobile'}
          onClick={() => handleMethodSwitch('mobile')}
          className={`flex min-h-[44px] items-center justify-center gap-2 rounded-[8px] px-3 py-1.5 text-xs font-semibold transition-colors ${
            authMethod === 'mobile'
              ? 'bg-white text-[#0F172A] shadow-sm'
              : 'text-[#64748B] hover:text-[#0F172A]'
          }`}
        >
          <Phone className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Mobile OTP</span>
        </button>
      </div>

      {/* Email Login Form */}
      {authMethod === 'email' ? (
        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          <Input
            id="login-email"
            label="Email address"
            type="email"
            required
            autoComplete="email"
            value={email}
            onChange={(e) => {
              setEmail(e.target.value);
              clearErrorField('email');
            }}
            placeholder="you@example.com"
            leftIcon={<Mail className="h-4 w-4" />}
            error={fieldErrors.email}
            disabled={isBusy}
          />

          <div>
            <PasswordInput
              id="login-password"
              label="Password"
              required
              autoComplete="current-password"
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
                clearErrorField('password');
              }}
              placeholder="Enter your password"
              error={fieldErrors.password}
              disabled={isBusy}
            />
            <div className="mt-1 flex justify-end">
              <Link
                to="/forgot-password"
                className="inline-flex min-h-[44px] items-center text-xs font-medium text-[#2563EB] hover:text-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30 rounded"
              >
                Forgot password?
              </Link>
            </div>
          </div>

          <Button
            type="submit"
            variant="primary"
            loading={loading}
            disabled={isBusy}
            className="w-full min-h-[44px]"
          >
            {!loading ? <LogIn className="h-4 w-4" aria-hidden="true" /> : null}
            <span>{loading ? 'Signing In...' : 'Sign In'}</span>
          </Button>
        </form>
      ) : (
        /* Mobile OTP Login Form */
        <div className="space-y-4">
          {!otpSent ? (
            <form onSubmit={handleRequestOtp} noValidate className="space-y-4">
              <Input
                id="login-phone"
                label="Mobile Number"
                type="tel"
                required
                autoComplete="tel"
                value={phoneNumber}
                onChange={(e) => {
                  setPhoneNumber(e.target.value);
                  clearErrorField('phoneNumber');
                }}
                placeholder="+91 9876543210"
                leftIcon={<Phone className="h-4 w-4" />}
                helperText="Enter your 10-digit number or international format (+country code)."
                error={fieldErrors.phoneNumber}
                disabled={isBusy}
              />

              <Button
                type="submit"
                variant="primary"
                loading={otpLoading}
                disabled={isBusy}
                className="w-full min-h-[44px]"
              >
                {!otpLoading ? <KeyRound className="h-4 w-4" aria-hidden="true" /> : null}
                <span>{otpLoading ? 'Sending Code...' : 'Send Verification Code'}</span>
              </Button>
            </form>
          ) : (
            <form onSubmit={handleVerifyOtp} noValidate className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-3.5 py-2.5 text-xs text-[#64748B]">
                <span>
                  Code sent to <strong className="font-semibold text-[#0F172A]">{phoneNumber}</strong>
                </span>
                <button
                  type="button"
                  onClick={() => {
                    setOtpSent(false);
                    setOtp('');
                    clearErrorField('otp');
                  }}
                  className="inline-flex items-center gap-1 font-medium text-[#2563EB] hover:text-[#1D4ED8]"
                >
                  <ArrowLeft className="h-3 w-3" aria-hidden="true" />
                  <span>Edit</span>
                </button>
              </div>

              <Input
                id="login-otp"
                label="6-Digit Verification Code"
                type="text"
                inputMode="numeric"
                autoComplete="one-time-code"
                required
                maxLength={6}
                pattern="\d{6}"
                value={otp}
                onChange={(e) => {
                  setOtp(e.target.value.replace(/\D/g, ''));
                  clearErrorField('otp');
                }}
                placeholder="123456"
                leftIcon={<KeyRound className="h-4 w-4" />}
                className="text-center font-mono text-base tracking-[0.25em]"
                error={fieldErrors.otp}
                disabled={isBusy}
              />

              <div className="flex items-center justify-between text-xs">
                <span className="text-[#64748B]">Didn&apos;t receive the code?</span>
                {resendCooldown > 0 ? (
                  <span className="font-medium text-[#64748B]">Resend in {resendCooldown}s</span>
                ) : (
                  <button
                    type="button"
                    onClick={handleRequestOtp}
                    disabled={isBusy}
                    className="inline-flex items-center gap-1 font-semibold text-[#2563EB] hover:text-[#1D4ED8] disabled:opacity-50"
                  >
                    <RefreshCw className="h-3 w-3" aria-hidden="true" />
                    <span>Resend OTP</span>
                  </button>
                )}
              </div>

              <Button
                type="submit"
                variant="primary"
                loading={verifyLoading}
                disabled={isBusy || otp.length !== 6}
                className="w-full min-h-[44px]"
              >
                {!verifyLoading ? <LogIn className="h-4 w-4" aria-hidden="true" /> : null}
                <span>{verifyLoading ? 'Verifying...' : 'Verify & Sign In'}</span>
              </Button>
            </form>
          )}
        </div>
      )}

      <div className="mt-6 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-5 text-sm">
        <span className="text-[#64748B]">Don&apos;t have an account?</span>
        <Link
          to="/register"
          className="inline-flex min-h-[44px] items-center gap-1 font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
        >
          <span>Create Account</span>
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>
    </AuthShell>
  );
};

export default LoginPage;
