import { useEffect, useState } from 'react';
import { Mail, RefreshCw } from 'lucide-react';
import { toast } from 'react-toastify';
import { resendVerificationEmail } from '../../services/authService';
import Alert from '../ui/Alert';
import Button from '../ui/Button';
import Input from '../ui/Input';
import { extractAuthErrorMessage, maskEmailForDisplay, validateEmail } from '../../utils/authValidation';

/**
 * Shared resend-verification-email panel with 60s cooldown handling and masked email privacy.
 */
const ResendVerificationForm = ({
  initialEmail = '',
  allowMaskedSummary = false,
  compact = false,
  buttonLabel = 'Resend Verification Email',
}) => {
  const cleanInitial = (initialEmail || '').trim();
  const [email, setEmail] = useState(cleanInitial);
  const [showEmailField, setShowEmailField] = useState(!allowMaskedSummary || !cleanInitial);
  const [emailError, setEmailError] = useState('');
  const [loading, setLoading] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [feedback, setFeedback] = useState(null); // { variant, message }

  useEffect(() => {
    const nextEmail = (initialEmail || '').trim();
    if (nextEmail) {
      setEmail(nextEmail);
    }
  }, [initialEmail]);

  const cooldownActive = cooldown > 0;
  useEffect(() => {
    if (!cooldownActive) return undefined;
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldownActive]);

  const handleResend = async (e) => {
    if (e) e.preventDefault();
    if (loading || cooldownActive) return;

    const targetEmail = (email || '').trim();
    const validationErr = validateEmail(targetEmail);
    if (validationErr) {
      setShowEmailField(true);
      setEmailError(validationErr);
      return;
    }

    setEmailError('');
    setFeedback(null);
    setLoading(true);
    try {
      const data = await resendVerificationEmail(targetEmail);
      const msg =
        data?.message ||
        'If an account requires email verification, a verification email has been sent.';
      setCooldown(60);
      setFeedback({ variant: 'success', message: msg });
      toast.success('Verification email request sent.');
    } catch (error) {
      const status = error?.status ?? error?.response?.status;
      if (status === 429) {
        setCooldown(error?.retryAfterSeconds || 60);
      }
      setFeedback({
        variant: status === 429 ? 'warning' : 'danger',
        message: extractAuthErrorMessage(
          error,
          'Unable to resend verification email right now. Please try again.'
        ),
      });
    } finally {
      setLoading(false);
    }
  };

  const maskedEmail = maskEmailForDisplay(email);

  return (
    <div className={compact ? 'space-y-3' : 'space-y-4'}>
      {feedback ? (
        <Alert variant={feedback.variant}>{feedback.message}</Alert>
      ) : null}

      {allowMaskedSummary && !showEmailField && maskedEmail ? (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-3.5 py-2.5 text-xs text-[#64748B]">
          <span>
            Registered email: <strong className="text-[#0F172A]">{maskedEmail}</strong>
          </span>
          <button
            type="button"
            onClick={() => setShowEmailField(true)}
            className="font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
          >
            Use different email
          </button>
        </div>
      ) : null}

      <div className="space-y-3">
        {showEmailField ? (
          <Input
            id={compact ? 'resend-verification-email-compact' : 'resend-verification-email'}
            label="Email address"
            type="email"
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
        ) : null}

        <Button
          type="button"
          variant={compact ? 'outline' : 'primary'}
          onClick={handleResend}
          loading={loading}
          disabled={loading || cooldownActive}
          className="w-full min-h-[44px]"
        >
          {!loading ? <RefreshCw className="h-4 w-4" aria-hidden="true" /> : null}
          <span>
            {loading
              ? 'Sending Verification Email...'
              : cooldownActive
              ? `Resend available in ${cooldown}s`
              : buttonLabel}
          </span>
        </Button>
      </div>
    </div>
  );
};

export default ResendVerificationForm;
