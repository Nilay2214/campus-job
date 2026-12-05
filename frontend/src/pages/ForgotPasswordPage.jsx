import { useState } from 'react';
import { Link } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ArrowLeft, KeyRound, Mail } from 'lucide-react';
import { requestPasswordReset } from '../services/authService';
import AuthShell from '../components/auth/AuthShell';
import Alert from '../components/ui/Alert';
import Button from '../components/ui/Button';
import Input from '../components/ui/Input';
import { extractAuthErrorMessage, validateEmail } from '../utils/authValidation';

const ForgotPasswordPage = () => {
  const [email, setEmail] = useState('');
  const [loading, setLoading] = useState(false);
  const [sent, setSent] = useState(false);
  const [emailError, setEmailError] = useState('');
  const [formAlert, setFormAlert] = useState(null); // { variant, message }

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (loading) return;
    setFormAlert(null);

    const validationError = validateEmail(email);
    if (validationError) {
      setEmailError(validationError);
      return;
    }

    setLoading(true);
    try {
      await requestPasswordReset(email.trim());
      setSent(true);
      toast.success('Password reset instructions sent if the account exists.');
    } catch (error) {
      const status = error?.status ?? error?.response?.status;
      setFormAlert({
        variant: status === 429 ? 'warning' : 'danger',
        message: extractAuthErrorMessage(
          error,
          status === 503
            ? 'Password reset email service is temporarily unavailable. Please try again later.'
            : 'Unable to process password reset request. Please try again.'
        ),
      });
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthShell
      variant="centered"
      title="Forgot Your Password?"
      subtitle="Enter your registered email address to receive password reset instructions."
      icon={<KeyRound className="h-5 w-5" aria-hidden="true" />}
    >
      {formAlert ? (
        <Alert variant={formAlert.variant} className="mb-5">
          {formAlert.message}
        </Alert>
      ) : null}

      {sent ? (
        <div className="space-y-5">
          <Alert variant="success" title="Check your email">
            If an account exists for that email address, password reset instructions have been sent.
          </Alert>

          <div className="space-y-2.5">
            <Link
              to="/login"
              className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] bg-[#2563EB] px-4 py-2.5 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
            >
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              <span>Return to Login</span>
            </Link>

            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setSent(false);
                setFormAlert(null);
              }}
              className="w-full min-h-[44px]"
            >
              Send to a different email
            </Button>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          <Input
            id="forgot-email"
            label="Email address"
            type="email"
            required
            autoComplete="email"
            value={email}
            onChange={(e) => {
              setEmail(e.target.value);
              if (emailError) setEmailError('');
            }}
            placeholder="you@example.com"
            leftIcon={<Mail className="h-4 w-4" />}
            error={emailError}
            disabled={loading}
          />

          <Button
            type="submit"
            variant="primary"
            loading={loading}
            disabled={loading}
            className="w-full min-h-[44px]"
          >
            <span>{loading ? 'Sending Instructions...' : 'Send Reset Instructions'}</span>
          </Button>
        </form>
      )}

      <div className="mt-6 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-5 text-sm">
        <Link
          to="/login"
          className="inline-flex items-center gap-1.5 font-medium text-[#64748B] transition-colors hover:text-[#0F172A]"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Sign In</span>
        </Link>
        <Link
          to="/register"
          className="font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
        >
          Create Account
        </Link>
      </div>
    </AuthShell>
  );
};

export default ForgotPasswordPage;
