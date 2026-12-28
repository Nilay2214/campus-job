import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  ArrowRight,
  Building2,
  GraduationCap,
  Mail,
  Phone,
  User as UserIcon,
} from 'lucide-react';
import api from '../api/api';
import { useAuth } from '../context/AuthContext';
import AuthShell from '../components/auth/AuthShell';
import PasswordInput from '../components/auth/PasswordInput';
import Alert from '../components/ui/Alert';
import Button from '../components/ui/Button';
import Input from '../components/ui/Input';
import {
  extractAuthErrorMessage,
  normalizePhoneNumber,
  validateEmail,
  validateMobilePhone,
  validatePasswordRules,
} from '../utils/authValidation';

const ROLE_OPTIONS = [
  {
    value: 'STUDENT',
    label: 'Student',
    hint: 'Explore roles & track applications',
    icon: GraduationCap,
  },
  {
    value: 'RECRUITER',
    label: 'Recruiter',
    hint: 'Post openings & review candidates',
    icon: Building2,
  },
];

const STRENGTH_BAR_COLORS = [
  'bg-[#E2E8F0]',
  'bg-[#DC2626]',
  'bg-[#D97706]',
  'bg-[#2563EB]',
  'bg-[#16A34A]',
];

const RegisterPage = () => {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [role, setRole] = useState('STUDENT');
  const [loading, setLoading] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');

  const navigate = useNavigate();
  const { login } = useAuth();

  const passwordStatus = validatePasswordRules(password);

  const clearFieldError = (field) => {
    setFieldErrors((prev) => (prev[field] ? { ...prev, [field]: '' } : prev));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (loading) return;
    setFormError('');

    const cleanName = fullName.trim();
    const cleanEmail = email.trim();
    const nextErrors = {};

    if (!cleanName) {
      nextErrors.fullName = 'Full name is required.';
    }
    const emailError = validateEmail(cleanEmail);
    if (emailError) {
      nextErrors.email = emailError;
    }
    const phoneError = validateMobilePhone(phoneNumber);
    if (phoneError) {
      nextErrors.phoneNumber = phoneError;
    }
    if (!passwordStatus.minLengthOk) {
      nextErrors.password = 'Password must be at least 8 characters.';
    } else if (!passwordStatus.maxBytesOk) {
      nextErrors.password = 'Password must not exceed 72 UTF-8 bytes.';
    }
    if (!confirmPassword) {
      nextErrors.confirmPassword = 'Please confirm your password.';
    } else if (confirmPassword !== password) {
      nextErrors.confirmPassword = 'Passwords do not match.';
    }

    if (Object.keys(nextErrors).length > 0) {
      setFieldErrors(nextErrors);
      return;
    }
    const normalizedPhone = normalizePhoneNumber(phoneNumber);

    setLoading(true);
    try {
      const response = await api.post('/api/auth/register', {
        fullName: cleanName,
        email: cleanEmail,
        phoneNumber: normalizedPhone,
        password,
        role,
      });
      const {
        token,
        role: assignedRole,
        requiresEmailVerification,
        pendingPhoneNumber,
      } = response.data || {};
      if (requiresEmailVerification || !token) {
        toast.success('Account created! Please check your email to verify your account.');
        navigate('/verify-email-pending', {
          replace: true,
          state: {
            email: cleanEmail,
            role: assignedRole || role,
          },
        });
        return;
      }
      login(token, assignedRole, {
        fullName: cleanName,
        email: cleanEmail,
        pendingPhoneNumber: pendingPhoneNumber || normalizedPhone,
        phoneVerified: false,
        role: assignedRole,
      });
      toast.success('Account created successfully!');
      if (assignedRole === 'RECRUITER') {
        navigate('/recruiter/dashboard');
      } else {
        navigate('/dashboard');
      }
    } catch (error) {
      const serverFieldErrors = error?.details;
      if (error?.status === 400 && serverFieldErrors && typeof serverFieldErrors === 'object' && !Array.isArray(serverFieldErrors)) {
        const mapped = {};
        if (serverFieldErrors.phoneNumber) mapped.phoneNumber = serverFieldErrors.phoneNumber;
        if (serverFieldErrors.email) mapped.email = serverFieldErrors.email;
        if (serverFieldErrors.password) mapped.password = serverFieldErrors.password;
        if (Object.keys(mapped).length > 0) {
          setFieldErrors((prev) => ({ ...prev, ...mapped }));
        }
      }
      setFormError(extractAuthErrorMessage(error, 'Registration failed. Please try again.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthShell
      variant="split"
      title="Create Your Account"
      subtitle="Join CampusJobs and take the next step in your professional journey."
      sideEyebrow="Student & Recruiter Onboarding"
      sideHeading="Get Started with CampusJobs"
      sideDescription="Create a dedicated student or recruiter account to participate in campus placement drives."
    >
      {formError ? (
        <Alert variant="danger" className="mb-5">
          {formError}
        </Alert>
      ) : null}

      <form onSubmit={handleSubmit} noValidate className="space-y-4">
        <Input
          id="register-fullName"
          label="Full Name"
          type="text"
          required
          autoComplete="name"
          value={fullName}
          onChange={(e) => {
            setFullName(e.target.value);
            clearFieldError('fullName');
          }}
          placeholder="Your full name"
          leftIcon={<UserIcon className="h-4 w-4" />}
          error={fieldErrors.fullName}
          disabled={loading}
        />

        <Input
          id="register-email"
          label="Email address"
          type="email"
          required
          autoComplete="email"
          value={email}
          onChange={(e) => {
            setEmail(e.target.value);
            clearFieldError('email');
          }}
          placeholder="you@example.com"
          leftIcon={<Mail className="h-4 w-4" />}
          error={fieldErrors.email}
          disabled={loading}
        />

        <Input
          id="register-phone"
          label="Mobile Number"
          type="tel"
          required
          autoComplete="tel"
          value={phoneNumber}
          onChange={(e) => {
            setPhoneNumber(e.target.value);
            clearFieldError('phoneNumber');
          }}
          placeholder="+91 9876543210"
          leftIcon={<Phone className="h-4 w-4" />}
          helperText="Required for account contact (India +91 default). Verified separately via OTP."
          error={fieldErrors.phoneNumber}
          disabled={loading}
        />

        <div>
          <PasswordInput
            id="register-password"
            label="Password"
            required
            minLength={8}
            maxLength={72}
            autoComplete="new-password"
            value={password}
            onChange={(e) => {
              setPassword(e.target.value);
              clearFieldError('password');
            }}
            placeholder="8 to 72 characters"
            error={fieldErrors.password}
            disabled={loading}
          />

          {/* Password Strength Guidance */}
          <div className="mt-2 space-y-1.5">
            <div className="grid grid-cols-4 gap-1.5" aria-hidden="true">
              {[1, 2, 3, 4].map((segment) => (
                <span
                  key={segment}
                  className={`h-1.5 rounded-full transition-colors ${
                    passwordStatus.strengthScore >= segment
                      ? STRENGTH_BAR_COLORS[passwordStatus.strengthScore]
                      : 'bg-[#E2E8F0]'
                  }`}
                />
              ))}
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[#64748B]">
              <span>
                Use 8–72 characters ({passwordStatus.byteLength}/72 UTF-8 bytes)
              </span>
              {password ? (
                <span
                  className={`font-medium ${
                    passwordStatus.isValid ? 'text-[#0F172A]' : 'text-[#DC2626]'
                  }`}
                >
                  {passwordStatus.strengthLabel}
                </span>
              ) : null}
            </div>
          </div>
        </div>

        <PasswordInput
          id="register-confirmPassword"
          label="Confirm Password"
          required
          minLength={8}
          maxLength={72}
          autoComplete="new-password"
          value={confirmPassword}
          onChange={(e) => {
            setConfirmPassword(e.target.value);
            clearFieldError('confirmPassword');
          }}
          placeholder="Re-enter your password"
          error={fieldErrors.confirmPassword}
          disabled={loading}
        />

        {/* Role Selector (STUDENT & RECRUITER only) */}
        <div>
          <span className="mb-1.5 block text-sm font-medium text-[#0F172A]">Account Type</span>
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
            {ROLE_OPTIONS.map(({ value, label, hint, icon: Icon }) => {
              const selected = role === value;
              return (
                <button
                  key={value}
                  type="button"
                  aria-pressed={selected}
                  disabled={loading}
                  onClick={() => setRole(value)}
                  className={`flex items-start gap-3 rounded-[10px] border p-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30 ${
                    selected
                      ? 'border-[#2563EB] bg-[#EFF6FF] text-[#172554]'
                      : 'border-[#E2E8F0] bg-white text-[#0F172A] hover:bg-[#F8FAFC]'
                  }`}
                >
                  <span
                    className={`mt-0.5 inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-[8px] ${
                      selected
                        ? 'bg-[#2563EB] text-white'
                        : 'border border-[#E2E8F0] bg-[#F8FAFC] text-[#64748B]'
                    }`}
                  >
                    <Icon className="h-4 w-4" aria-hidden="true" />
                  </span>
                  <span className="min-w-0">
                    <span className="block text-sm font-semibold">{label}</span>
                    <span className="mt-0.5 block text-xs text-[#64748B]">{hint}</span>
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <Button
          type="submit"
          variant="primary"
          loading={loading}
          disabled={loading}
          className="w-full min-h-[44px]"
        >
          <span>{loading ? 'Creating Account...' : 'Create Account'}</span>
        </Button>
      </form>

      <div className="mt-6 flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-5 text-sm">
        <span className="text-[#64748B]">Already have an account?</span>
        <Link
          to="/login"
          className="inline-flex min-h-[44px] items-center gap-1 font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
        >
          <span>Sign In</span>
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>
    </AuthShell>
  );
};

export default RegisterPage;
