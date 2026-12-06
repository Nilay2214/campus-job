import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ArrowLeft, CheckCircle2, Circle, KeyRound } from 'lucide-react';
import { resetPassword } from '../services/authService';
import AuthShell from '../components/auth/AuthShell';
import PasswordInput from '../components/auth/PasswordInput';
import Alert from '../components/ui/Alert';
import Button from '../components/ui/Button';
import Input from '../components/ui/Input';
import {
  extractAuthErrorMessage,
  validatePasswordRules,
} from '../utils/authValidation';

const RequirementItem = ({ met, label }) => (
  <li
    className={`flex items-center gap-2 text-xs ${
      met ? 'font-medium text-[#16A34A]' : 'text-[#64748B]'
    }`}
  >
    {met ? (
      <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-[#16A34A]" aria-hidden="true" />
    ) : (
      <Circle className="h-3.5 w-3.5 shrink-0 text-[#94A3B8]" aria-hidden="true" />
    )}
    <span>{label}</span>
  </li>
);

const ResetPasswordPage = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const tokenFromQuery = (searchParams.get('token') || '').trim();
  const hasUrlToken = Boolean(tokenFromQuery);

  const [token, setToken] = useState(tokenFromQuery);
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [success, setSuccess] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');

  useEffect(() => {
    if (tokenFromQuery) {
      setToken(tokenFromQuery);
    }
  }, [tokenFromQuery]);

  const passwordRules = validatePasswordRules(newPassword);
  const passwordsMatch = Boolean(confirmPassword) && newPassword === confirmPassword;

  useEffect(() => {
    if (!success) return undefined;
    const timer = setTimeout(() => {
      navigate('/login', { replace: true });
    }, 2000);
    return () => clearTimeout(timer);
  }, [success, navigate]);

  const clearFieldError = (field) => {
    setFieldErrors((prev) => (prev[field] ? { ...prev, [field]: '' } : prev));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (loading || success) return;
    setFormError('');

    const trimmedToken = token.trim();
    const nextErrors = {};

    if (!trimmedToken) {
      nextErrors.token = 'Reset token is required.';
    }
    if (!passwordRules.minLengthOk) {
      nextErrors.newPassword = 'Password must be at least 8 characters.';
    } else if (!passwordRules.maxBytesOk) {
      nextErrors.newPassword = 'Password must not exceed 72 UTF-8 bytes.';
    }
    if (!confirmPassword) {
      nextErrors.confirmPassword = 'Please confirm your new password.';
    } else if (newPassword !== confirmPassword) {
      nextErrors.confirmPassword = 'Passwords do not match.';
    }

    if (Object.keys(nextErrors).length > 0) {
      setFieldErrors(nextErrors);
      return;
    }

    setLoading(true);
    try {
      await resetPassword(trimmedToken, newPassword);
      setSuccess(true);
      toast.success('Password reset successfully. Redirecting to sign in...');
    } catch (error) {
      setFormError(
        extractAuthErrorMessage(error, 'Failed to reset password. Please check your token and try again.')
      );
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthShell
      variant="centered"
      title="Create a New Password"
      subtitle="Choose a secure password for your CampusJobs account."
      icon={<KeyRound className="h-5 w-5" aria-hidden="true" />}
    >
      {formError ? (
        <Alert variant="danger" className="mb-5">
          {formError}
        </Alert>
      ) : null}

      {success ? (
        <div className="space-y-5">
          <Alert variant="success" title="Password Reset Successful">
            Your password has been updated. Redirecting you to the sign-in screen...
          </Alert>

          <Link
            to="/login"
            className="inline-flex min-h-[44px] w-full items-center justify-center rounded-[10px] bg-[#2563EB] px-4 py-2.5 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#1D4ED8] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
          >
            Back to Login
          </Link>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          {hasUrlToken ? (
            <Alert variant="information">
              Reset token detected from your link. Enter and confirm your new password below.
            </Alert>
          ) : (
            <Input
              id="reset-token"
              label="Reset Token"
              type="text"
              required
              autoComplete="off"
              value={token}
              onChange={(e) => {
                setToken(e.target.value);
                clearFieldError('token');
              }}
              placeholder="Paste the reset token from your email"
              leftIcon={<KeyRound className="h-4 w-4" />}
              error={fieldErrors.token}
              disabled={loading}
            />
          )}

          <PasswordInput
            id="reset-new-password"
            label="New Password"
            required
            minLength={8}
            maxLength={72}
            autoComplete="new-password"
            value={newPassword}
            onChange={(e) => {
              setNewPassword(e.target.value);
              clearFieldError('newPassword');
            }}
            placeholder="8 to 72 characters"
            error={fieldErrors.newPassword}
            disabled={loading}
          />

          <PasswordInput
            id="reset-confirm-password"
            label="Confirm New Password"
            required
            minLength={8}
            maxLength={72}
            autoComplete="new-password"
            value={confirmPassword}
            onChange={(e) => {
              setConfirmPassword(e.target.value);
              clearFieldError('confirmPassword');
            }}
            placeholder="Re-enter your new password"
            error={
              fieldErrors.confirmPassword ||
              (confirmPassword && newPassword !== confirmPassword ? 'Passwords do not match.' : '')
            }
            disabled={loading}
          />

          <div className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5">
            <p className="mb-2 text-xs font-semibold text-[#0F172A]">Password requirements</p>
            <ul className="space-y-1.5">
              <RequirementItem met={passwordRules.minLengthOk} label="At least 8 characters" />
              <RequirementItem
                met={Boolean(newPassword) && passwordRules.maxBytesOk}
                label={`Maximum 72 UTF-8 bytes (${passwordRules.byteLength}/72 used)`}
              />
              <RequirementItem
                met={passwordRules.isValid && passwordsMatch}
                label="Matches confirmation password"
              />
            </ul>
          </div>

          <Button
            type="submit"
            variant="primary"
            loading={loading}
            disabled={loading}
            className="w-full min-h-[44px]"
          >
            <span>{loading ? 'Updating Password...' : 'Reset Password'}</span>
          </Button>
        </form>
      )}

      {!success ? (
        <div className="mt-6 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-5 text-sm">
          <Link
            to="/forgot-password"
            className="inline-flex items-center gap-1.5 font-medium text-[#64748B] transition-colors hover:text-[#0F172A]"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Request new token</span>
          </Link>
          <Link to="/login" className="font-semibold text-[#2563EB] hover:text-[#1D4ED8]">
            Sign In
          </Link>
        </div>
      ) : null}
    </AuthShell>
  );
};

export default ResetPasswordPage;
