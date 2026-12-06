import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ArrowRight, LogOut, Phone, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import authService from '../services/authService';
import AuthShell from '../components/auth/AuthShell';
import Alert from '../components/ui/Alert';
import Button from '../components/ui/Button';
import Input from '../components/ui/Input';
import {
  extractAuthErrorMessage,
  normalizePhoneNumber,
  validateMobilePhone,
} from '../utils/authValidation';

const OnboardingMobilePage = () => {
  const [phoneNumber, setPhoneNumber] = useState('');
  const [fieldError, setFieldError] = useState('');
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);

  const navigate = useNavigate();
  const { role, user, updateUser, logout } = useAuth();

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (saving) return;
    setFormError('');

    const validationError = validateMobilePhone(phoneNumber);
    if (validationError) {
      setFieldError(validationError);
      return;
    }

    const normalized = normalizePhoneNumber(phoneNumber);
    setSaving(true);
    try {
      const data = await authService.completePhoneOnboarding(normalized);
      updateUser({
        requiresPhoneOnboarding: false,
        pendingPhoneNumber: data?.pendingPhoneNumber ?? normalized,
        phoneNumber: data?.phoneNumber ?? null,
        phoneVerified: Boolean(data?.phoneVerified),
      });
      toast.success('Mobile number added! Welcome to CampusJobs.');
      if (role === 'RECRUITER') {
        navigate('/recruiter/dashboard', { replace: true });
      } else if (role === 'ADMIN') {
        navigate('/admin/dashboard', { replace: true });
      } else {
        navigate('/dashboard', { replace: true });
      }
    } catch (error) {
      const msg = extractAuthErrorMessage(error, 'Unable to save mobile number. Please try again.');
      if (error?.status === 400 && error?.details?.phoneNumber) {
        setFieldError(error.details.phoneNumber);
      } else {
        setFormError(msg);
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <AuthShell
      variant="split"
      title="Complete Account Setup"
      subtitle="Add your mobile number to finish setting up your CampusJobs profile."
      sideEyebrow="One Last Step"
      sideHeading="Mandatory Mobile Contact"
      sideDescription="All new Student and Recruiter accounts require a valid mobile number before accessing placement workflows."
    >
      {user?.email ? (
        <div className="mb-4 flex items-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] px-3.5 py-2.5 text-xs text-[#64748B]">
          <ShieldCheck className="h-4 w-4 shrink-0 text-[#2563EB]" aria-hidden="true" />
          <span className="truncate">
            Signed in as <strong className="font-semibold text-[#0F172A]">{user.email}</strong>
          </span>
        </div>
      ) : null}

      {formError ? (
        <Alert variant="danger" className="mb-4">
          {formError}
        </Alert>
      ) : null}

      <form onSubmit={handleSubmit} noValidate className="space-y-4">
        <Input
          id="onboarding-phone"
          label="Mobile Number"
          type="tel"
          required
          autoComplete="tel"
          value={phoneNumber}
          onChange={(e) => {
            setPhoneNumber(e.target.value);
            if (fieldError) setFieldError('');
          }}
          placeholder="+91 9876543210"
          leftIcon={<Phone className="h-4 w-4" />}
          helperText="Default country code is India (+91). Stored as unverified contact until verified by OTP."
          error={fieldError}
          disabled={saving}
        />

        <Button
          type="submit"
          variant="primary"
          loading={saving}
          disabled={saving}
          className="w-full min-h-[44px]"
        >
          <span>{saving ? 'Saving Mobile Number...' : 'Continue to Dashboard'}</span>
          {!saving ? <ArrowRight className="h-4 w-4" aria-hidden="true" /> : null}
        </Button>
      </form>

      <div className="mt-6 flex items-center justify-between border-t border-[#E2E8F0] pt-4 text-xs text-[#64748B]">
        <span>Wrong Google account?</span>
        <button
          type="button"
          onClick={() => {
            logout();
            navigate('/login', { replace: true });
          }}
          className="inline-flex items-center gap-1 font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
        >
          <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Sign out</span>
        </button>
      </div>
    </AuthShell>
  );
};

export default OnboardingMobilePage;
