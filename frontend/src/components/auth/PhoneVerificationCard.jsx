import { useEffect, useState } from 'react';
import { toast } from 'react-toastify';
import { CheckCircle2, KeyRound, Phone, RefreshCw, ShieldAlert } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import authService from '../../services/authService';
import Alert from '../ui/Alert';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import { Card } from '../ui/Card';
import Input from '../ui/Input';
import {
  extractAuthErrorMessage,
  normalizePhoneNumber,
  validateMobilePhone,
} from '../../utils/authValidation';

/**
 * Account mobile verification & linking card for Student and Recruiter settings pages.
 * Keeps verified ownership separate from unverified pending contact and fails closed when
 * production SMS delivery is disabled.
 */
const PhoneVerificationCard = () => {
  const { updateUser } = useAuth();
  const [statusLoading, setStatusLoading] = useState(true);
  const [accountStatus, setAccountStatus] = useState({
    phoneNumber: null,
    pendingPhoneNumber: null,
    phoneVerified: false,
    smsAvailable: false,
  });

  const [phoneInput, setPhoneInput] = useState('');
  const [otpInput, setOtpInput] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [sending, setSending] = useState(false);
  const [verifying, setVerifying] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [fieldError, setFieldError] = useState('');
  const [banner, setBanner] = useState(null);

  useEffect(() => {
    let active = true;
    const loadStatus = async () => {
      try {
        const data = await authService.getAccountPhoneStatus();
        if (!active) return;
        setAccountStatus({
          phoneNumber: data?.phoneNumber ?? null,
          pendingPhoneNumber: data?.pendingPhoneNumber ?? null,
          phoneVerified: Boolean(data?.phoneVerified),
          smsAvailable: Boolean(data?.smsAvailable),
        });
        setPhoneInput(data?.phoneNumber || data?.pendingPhoneNumber || '');
      } catch {
        // Leave default state quietly if offline or unauthenticated
      } finally {
        if (active) setStatusLoading(false);
      }
    };
    loadStatus();
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (cooldown <= 0) return undefined;
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldown]);

  const handleRequestOtp = async (e) => {
    if (e) e.preventDefault();
    if (sending || verifying) return;
    setBanner(null);

    const err = validateMobilePhone(phoneInput);
    if (err) {
      setFieldError(err);
      return;
    }
    const normalized = normalizePhoneNumber(phoneInput);

    setSending(true);
    try {
      const res = await authService.requestAccountPhoneOtp(normalized);
      setPhoneInput(normalized);
      setOtpSent(true);
      setCooldown(60);
      setAccountStatus((prev) => ({ ...prev, pendingPhoneNumber: normalized }));
      updateUser({ pendingPhoneNumber: normalized });
      toast.success(res?.message || 'Verification OTP sent to your mobile number.');
    } catch (error) {
      if (error?.status === 429 && error?.retryAfterSeconds) {
        setCooldown(error.retryAfterSeconds);
      }
      setBanner({
        variant: error?.status === 429 || error?.status === 503 ? 'warning' : 'danger',
        message: extractAuthErrorMessage(error, 'Unable to send verification OTP right now.'),
      });
    } finally {
      setSending(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    if (sending || verifying) return;
    setBanner(null);

    const err = validateMobilePhone(phoneInput);
    if (err) {
      setFieldError(err);
      return;
    }
    const cleanOtp = (otpInput || '').trim();
    if (!/^\d{6}$/.test(cleanOtp)) {
      setFieldError('Please enter the 6-digit OTP.');
      return;
    }
    const normalized = normalizePhoneNumber(phoneInput);

    setVerifying(true);
    try {
      const data = await authService.verifyAccountPhoneOtp(normalized, cleanOtp);
      setAccountStatus((prev) => ({
        ...prev,
        phoneNumber: data?.phoneNumber ?? normalized,
        pendingPhoneNumber: null,
        phoneVerified: true,
      }));
      updateUser({
        phoneNumber: data?.phoneNumber ?? normalized,
        pendingPhoneNumber: null,
        phoneVerified: true,
        requiresPhoneOnboarding: false,
      });
      setOtpSent(false);
      setOtpInput('');
      setCooldown(0);
      toast.success('Mobile number verified and linked to your account.');
    } catch (error) {
      setBanner({
        variant: error?.status === 429 ? 'warning' : 'danger',
        message: extractAuthErrorMessage(error, 'Unable to verify OTP. Please try again.'),
      });
    } finally {
      setVerifying(false);
    }
  };

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3 border-b border-[#E2E8F0] pb-4">
        <div>
          <h2 className="text-base font-semibold text-[#0F172A]">Account Mobile &amp; OTP Verification</h2>
          <p className="mt-1 text-xs text-[#64748B]">
            Verify mobile ownership via OTP to enable mobile OTP sign-in for this account.
          </p>
        </div>
        {!statusLoading ? (
          accountStatus.phoneVerified ? (
            <Badge variant="success">
              <CheckCircle2 className="mr-1 h-3 w-3" aria-hidden="true" />
              Verified
            </Badge>
          ) : (
            <Badge variant="warning">
              <ShieldAlert className="mr-1 h-3 w-3" aria-hidden="true" />
              Unverified
            </Badge>
          )
        ) : null}
      </div>

      <div className="mt-4 space-y-4">
        {!statusLoading && accountStatus.phoneVerified && accountStatus.phoneNumber ? (
          <div className="rounded-[10px] border border-emerald-200 bg-emerald-50/60 px-3.5 py-2.5 text-xs text-emerald-900">
            Verified mobile number:{' '}
            <strong className="font-semibold">{accountStatus.phoneNumber}</strong>
          </div>
        ) : null}

        {!statusLoading && !accountStatus.phoneVerified && accountStatus.pendingPhoneNumber ? (
          <div className="rounded-[10px] border border-amber-200 bg-amber-50/70 px-3.5 py-2.5 text-xs text-amber-900">
            Pending unverified number:{' '}
            <strong className="font-semibold">{accountStatus.pendingPhoneNumber}</strong> — not yet verified.
          </div>
        ) : null}

        {!statusLoading && !accountStatus.smsAvailable ? (
          <Alert variant="warning">
            SMS delivery is currently disabled in this environment. Mobile numbers are stored as unverified contact until OTP verification succeeds.
          </Alert>
        ) : null}

        {banner ? <Alert variant={banner.variant}>{banner.message}</Alert> : null}

        {!otpSent ? (
          <form onSubmit={handleRequestOtp} noValidate className="flex flex-col gap-3 sm:flex-row sm:items-end">
            <div className="flex-1">
              <Input
                id="account-link-phone"
                label={accountStatus.phoneVerified ? 'Update Verified Mobile Number' : 'Mobile Number'}
                type="tel"
                value={phoneInput}
                onChange={(e) => {
                  setPhoneInput(e.target.value);
                  if (fieldError) setFieldError('');
                }}
                placeholder="+91 9876543210"
                leftIcon={<Phone className="h-4 w-4" />}
                error={fieldError}
                disabled={sending || statusLoading}
              />
            </div>
            <Button
              type="submit"
              variant="outline"
              loading={sending}
              disabled={sending || statusLoading || cooldown > 0}
              className="min-h-[42px] shrink-0"
            >
              <KeyRound className="h-4 w-4" aria-hidden="true" />
              <span>{cooldown > 0 ? `Wait ${cooldown}s` : 'Send Linking OTP'}</span>
            </Button>
          </form>
        ) : (
          <form onSubmit={handleVerifyOtp} noValidate className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[#64748B]">
              <span>
                Enter 6-digit OTP sent to <strong className="text-[#0F172A]">{phoneInput}</strong>
              </span>
              <button
                type="button"
                onClick={() => {
                  setOtpSent(false);
                  setOtpInput('');
                  setFieldError('');
                  setBanner(null);
                }}
                className="font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
              >
                Change number
              </button>
            </div>
            <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
              <div className="flex-1">
                <Input
                  id="account-link-otp"
                  label="6-Digit Verification Code"
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={otpInput}
                  onChange={(e) => {
                    setOtpInput(e.target.value.replace(/\D/g, ''));
                    if (fieldError) setFieldError('');
                  }}
                  placeholder="123456"
                  error={fieldError}
                  disabled={verifying}
                />
              </div>
              <Button
                type="submit"
                variant="primary"
                loading={verifying}
                disabled={verifying || otpInput.length !== 6}
                className="min-h-[42px] shrink-0"
              >
                Verify &amp; Link
              </Button>
            </div>
            <div className="flex items-center justify-end text-xs">
              {cooldown > 0 ? (
                <span className="text-[#64748B]">Resend in {cooldown}s</span>
              ) : (
                <button
                  type="button"
                  onClick={handleRequestOtp}
                  disabled={sending || verifying}
                  className="inline-flex items-center gap-1 font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
                >
                  <RefreshCw className="h-3 w-3" aria-hidden="true" />
                  <span>Resend OTP</span>
                </button>
              )}
            </div>
          </form>
        )}
      </div>
    </Card>
  );
};

export default PhoneVerificationCard;
