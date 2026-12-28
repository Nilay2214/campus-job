import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { toast } from 'react-toastify';
import {
  FileCheck2,
  FileUp,
  RotateCcw,
  Save,
  UserCheck,
} from 'lucide-react';
import {
  getStudentProfile,
  saveStudentProfile,
} from '../../services/studentProfileService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Input from '../../components/ui/Input';
import Skeleton from '../../components/ui/Skeleton';
import Textarea from '../../components/ui/Textarea';
import PhoneVerificationCard from '../../components/auth/PhoneVerificationCard';
import { extractSectionError } from '../../utils/studentDashboardUtils';

const currentYear = new Date().getFullYear();

const isValidUrl = (value) => {
  if (!value) return false;
  const v = String(value).trim();
  if (/[\u0000-\u001f\u007f\s]/.test(v)) return false;
  try {
    const parsed = new URL(v);
    return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && Boolean(parsed.hostname);
  } catch {
    return false;
  }
};

const isValidPhone = (value) => /^\d{10}$/.test(String(value ?? '').trim());

const isValidCgpa = (value) => {
  const s = String(value ?? '').trim();
  if (!s) return false;
  const n = Number(s);
  return Number.isFinite(n) && n >= 0 && n <= 10;
};

const isValidGraduationYear = (value) => {
  const s = String(value ?? '').trim();
  if (!s) return false;
  const n = Number(s);
  return Number.isFinite(n) && n >= currentYear && n <= currentYear + 10;
};

const safeString = (v) => (v == null ? '' : String(v));

const INITIAL_FORM = {
  fullName: '',
  email: '',
  phone: '',
  branch: '',
  cgpa: '',
  graduationYear: '',
  skills: '',
  linkedInUrl: '',
  githubUrl: '',
  portfolioUrl: '',
  address: '',
  aboutMe: '',
};

const mapProfileToForm = (profile) => {
  const p = profile ?? {};
  return {
    fullName: safeString(p?.fullName ?? p?.name ?? ''),
    email: safeString(p?.email ?? ''),
    phone: safeString(p?.phoneNumber ?? p?.phone ?? ''),
    branch: safeString(p?.branch ?? p?.department ?? ''),
    cgpa: safeString(p?.cgpa ?? p?.CGPA ?? ''),
    graduationYear: safeString(p?.graduationYear ?? p?.gradYear ?? ''),
    skills:
      typeof p?.skills === 'string'
        ? p.skills
        : Array.isArray(p?.skills)
        ? p.skills.join(', ')
        : '',
    linkedInUrl: safeString(p?.linkedInUrl ?? p?.linkedin ?? ''),
    githubUrl: safeString(p?.githubUrl ?? p?.github ?? ''),
    portfolioUrl: safeString(p?.portfolioUrl ?? p?.portfolio ?? ''),
    address: safeString(p?.address ?? ''),
    aboutMe: safeString(p?.aboutMe ?? p?.about ?? ''),
  };
};

const StudentProfile = () => {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [initialForm, setInitialForm] = useState(INITIAL_FORM);
  const [form, setForm] = useState(INITIAL_FORM);
  const [hasResume, setHasResume] = useState(false);
  const [touched, setTouched] = useState({});
  const [saving, setSaving] = useState(false);

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const patchFromProfile = useCallback((profile) => {
    const nextValues = mapProfileToForm(profile);
    setInitialForm(nextValues);
    setForm(nextValues);
    setHasResume(Boolean(profile?.resumeUrl && String(profile.resumeUrl).trim()));
    setTouched({});
  }, []);

  const fetchProfile = useCallback(async () => {
    const seq = ++seqRef.current;
    setLoading(true);
    setError('');
    try {
      const profile = await getStudentProfile();
      if (!mountedRef.current || seqRef.current !== seq) return;
      if (!profile || Object.keys(profile).length === 0) {
        setInitialForm(INITIAL_FORM);
        setForm(INITIAL_FORM);
        setHasResume(false);
        setTouched({});
        return;
      }
      patchFromProfile(profile);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      setError(extractSectionError(e, 'Failed to load profile'));
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setLoading(false);
      }
    }
  }, [patchFromProfile]);

  const handleReset = () => {
    setForm(initialForm);
    setTouched({});
    toast.info('Unsaved changes discarded');
  };

  useEffect(() => {
    fetchProfile();
  }, [fetchProfile]);

  const updateField = (field) => (e) => {
    const value = e.target.value;
    setForm((prev) => ({ ...prev, [field]: value }));
  };

  const markTouched = (field) => () => {
    setTouched((prev) => (prev[field] ? prev : { ...prev, [field]: true }));
  };

  const requiredNameOk = form.fullName.trim().length > 0;
  const phoneOk = form.phone.trim().length > 0 && isValidPhone(form.phone);
  const cgpaOk = String(form.cgpa).trim() !== '' && isValidCgpa(form.cgpa);
  const gradYearOk =
    String(form.graduationYear).trim() !== '' && isValidGraduationYear(form.graduationYear);

  const optionalUrlOk = (value) => {
    const v = String(value ?? '').trim();
    if (!v) return true;
    return isValidUrl(v);
  };

  const linkedInOk = optionalUrlOk(form.linkedInUrl);
  const githubOk = optionalUrlOk(form.githubUrl);
  const portfolioOk = optionalUrlOk(form.portfolioUrl);

  const canSave =
    requiredNameOk && phoneOk && cgpaOk && gradYearOk && linkedInOk && githubOk && portfolioOk && !saving;

  const fieldErrors = useMemo(() => {
    const errors = {};
    if (touched.fullName && !requiredNameOk) errors.fullName = 'Full Name is required.';
    if ((touched.phone || form.phone.trim().length > 0) && !phoneOk) {
      errors.phone = 'Phone Number must be exactly 10 digits.';
    }
    if ((touched.cgpa || String(form.cgpa).trim() !== '') && !cgpaOk) {
      errors.cgpa = 'CGPA must be between 0 and 10.';
    }
    if ((touched.graduationYear || String(form.graduationYear).trim() !== '') && !gradYearOk) {
      errors.graduationYear = `Graduation Year must be between ${currentYear} and ${currentYear + 10}.`;
    }
    if (!linkedInOk) errors.linkedInUrl = 'Enter a valid http:// or https:// LinkedIn URL.';
    if (!githubOk) errors.githubUrl = 'Enter a valid http:// or https:// GitHub URL.';
    if (!portfolioOk) errors.portfolioUrl = 'Enter a valid http:// or https:// Portfolio URL.';
    return errors;
  }, [
    touched,
    form.phone,
    form.cgpa,
    form.graduationYear,
    requiredNameOk,
    phoneOk,
    cgpaOk,
    gradYearOk,
    linkedInOk,
    githubOk,
    portfolioOk,
  ]);

  const validationMessage = useMemo(() => {
    if (!requiredNameOk) return 'Full Name is required.';
    if (!phoneOk) return 'Phone Number must be exactly 10 digits.';
    if (!cgpaOk) return 'CGPA must be between 0 and 10.';
    if (!gradYearOk) return `Graduation Year must be between ${currentYear} and ${currentYear + 10}.`;
    if (!linkedInOk) return 'LinkedIn URL is invalid.';
    if (!githubOk) return 'GitHub URL is invalid.';
    if (!portfolioOk) return 'Portfolio URL is invalid.';
    return '';
  }, [requiredNameOk, phoneOk, cgpaOk, gradYearOk, linkedInOk, githubOk, portfolioOk]);

  const onSave = async () => {
    if (!canSave) {
      setTouched({
        fullName: true,
        phone: true,
        cgpa: true,
        graduationYear: true,
      });
      if (validationMessage) toast.error(validationMessage);
      return;
    }

    setSaving(true);
    try {
      const payload = {
        fullName: form.fullName.trim(),
        phone: form.phone.trim(),
        branch: form.branch.trim(),
        cgpa: String(form.cgpa).trim(),
        graduationYear: String(form.graduationYear).trim(),
        skills: form.skills
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean)
          .join(', '),
        linkedInUrl: form.linkedInUrl.trim() || null,
        githubUrl: form.githubUrl.trim() || null,
        portfolioUrl: form.portfolioUrl.trim() || null,
        address: form.address.trim(),
        aboutMe: form.aboutMe.trim(),
      };

      await saveStudentProfile(payload);
      toast.success('Profile saved successfully');
      await fetchProfile();
    } catch (e) {
      if (e?.status !== 401) {
        toast.error(extractSectionError(e, 'Failed to save profile'));
      }
    } finally {
      if (mountedRef.current) {
        setSaving(false);
      }
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-5xl space-y-6" role="status" aria-label="Loading student profile">
        <h1 className="sr-only">Student Profile</h1>
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <Card className="p-6 space-y-5">
          <Skeleton className="h-6 w-48" />
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {[1, 2, 3, 4, 5, 6].map((idx) => (
              <Skeleton key={idx} className="h-14 w-full" />
            ))}
          </div>
        </Card>
      </div>
    );
  }

  if (error) {
    return (
      <div className="mx-auto max-w-3xl">
        <h1 className="sr-only">Student Profile</h1>
        <Alert
          variant="danger"
          title="Error loading profile"
          action={
            <Button variant="outline" size="sm" onClick={fetchProfile}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      {/* Page Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 md:flex-row md:items-center md:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <UserCheck className="h-4 w-4" aria-hidden="true" />
            </span>
            <Badge variant={hasResume ? 'success' : 'warning'}>
              <FileCheck2 className="h-3 w-3" aria-hidden="true" />
              <span>{hasResume ? 'Resume Uploaded' : 'Resume Missing'}</span>
            </Badge>
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Student Profile
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            View and update your academic credentials, skills, and portfolio links.
          </p>
        </div>

        <div className="flex shrink-0 flex-wrap items-center gap-3">
          <Link
            to="/profile/resume"
            className="inline-flex min-h-[42px] w-full items-center justify-center gap-2 rounded-[10px] border border-[#E2E8F0] bg-white px-4 py-2 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30 sm:w-auto"
          >
            <FileUp className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
            <span>{hasResume ? 'Manage Resume' : 'Upload Resume'}</span>
          </Link>
        </div>
      </header>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          onSave();
        }}
        noValidate
        aria-label="Student profile form"
        className="space-y-6"
      >
        {/* Academic & Contact Information */}
        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Basic &amp; Academic Details</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              Fields marked with <span className="text-[#DC2626]">*</span> are required to save your
              profile.
            </p>
          </div>

          <div className="mt-5 grid grid-cols-1 gap-4 md:grid-cols-2">
            <Input
              id="fullName"
              name="fullName"
              label={
                <>
                  Full Name <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.fullName}
              onChange={updateField('fullName')}
              onBlur={markTouched('fullName')}
              placeholder="Your full name"
              aria-label="Full name"
              required
              error={fieldErrors.fullName}
            />

            <Input
              id="email"
              name="email"
              label="Email"
              value={form.email}
              readOnly
              disabled
              aria-label="Email"
              helperText="Account email cannot be edited here."
            />

            <Input
              id="phone"
              name="phone"
              label={
                <>
                  Phone Number <span className="text-[#DC2626]">*</span>
                </>
              }
              inputMode="tel"
              value={form.phone}
              onChange={updateField('phone')}
              onBlur={markTouched('phone')}
              placeholder="10 digit number"
              aria-label="Phone number"
              required
              error={fieldErrors.phone}
            />

            <Input
              id="branch"
              name="branch"
              label="Branch"
              value={form.branch}
              onChange={updateField('branch')}
              placeholder="Computer Engineering"
              aria-label="Branch"
            />

            <Input
              id="cgpa"
              name="cgpa"
              label={
                <>
                  CGPA <span className="text-[#DC2626]">*</span>
                </>
              }
              inputMode="decimal"
              value={form.cgpa}
              onChange={updateField('cgpa')}
              onBlur={markTouched('cgpa')}
              placeholder="0 - 10"
              aria-label="CGPA"
              required
              error={fieldErrors.cgpa}
            />

            <Input
              id="graduationYear"
              name="graduationYear"
              label={
                <>
                  Graduation Year <span className="text-[#DC2626]">*</span>
                </>
              }
              inputMode="numeric"
              value={form.graduationYear}
              onChange={updateField('graduationYear')}
              onBlur={markTouched('graduationYear')}
              placeholder={`${currentYear} - ${currentYear + 10}`}
              aria-label="Graduation year"
              required
              error={fieldErrors.graduationYear}
            />
          </div>
        </Card>

        {/* Skills & Online Profiles */}
        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Skills &amp; Links</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              List comma-separated technical skills and optional public profile links.
            </p>
          </div>

          <div className="mt-5 grid grid-cols-1 gap-4 md:grid-cols-2">
            <div className="md:col-span-2">
              <Input
                id="skills"
                name="skills"
                label="Skills"
                value={form.skills}
                onChange={updateField('skills')}
                placeholder="React, Spring Boot, MySQL"
                aria-label="Skills"
                helperText="Separate multiple skills with commas."
              />
            </div>

            <Input
              id="linkedInUrl"
              name="linkedInUrl"
              label="LinkedIn URL"
              type="url"
              value={form.linkedInUrl}
              onChange={updateField('linkedInUrl')}
              placeholder="https://linkedin.com/in/..."
              aria-label="LinkedIn URL"
              error={fieldErrors.linkedInUrl}
            />

            <Input
              id="githubUrl"
              name="githubUrl"
              label="GitHub URL"
              type="url"
              value={form.githubUrl}
              onChange={updateField('githubUrl')}
              placeholder="https://github.com/..."
              aria-label="GitHub URL"
              error={fieldErrors.githubUrl}
            />

            <div className="md:col-span-2">
              <Input
                id="portfolioUrl"
                name="portfolioUrl"
                label="Portfolio URL"
                type="url"
                value={form.portfolioUrl}
                onChange={updateField('portfolioUrl')}
                placeholder="https://..."
                aria-label="Portfolio URL"
                error={fieldErrors.portfolioUrl}
              />
            </div>
          </div>
        </Card>

        {/* Additional Details */}
        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Additional Information</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              Optional background summary and contact address details.
            </p>
          </div>

          <div className="mt-5 grid grid-cols-1 gap-4">
            <Textarea
              id="address"
              name="address"
              label="Address"
              rows={3}
              value={form.address}
              onChange={updateField('address')}
              placeholder="City, State"
              aria-label="Address"
            />

            <Textarea
              id="aboutMe"
              name="aboutMe"
              label="About Me"
              rows={4}
              value={form.aboutMe}
              onChange={updateField('aboutMe')}
              placeholder="Briefly highlight your interests, projects, and placement goals."
              aria-label="About me"
            />
          </div>
        </Card>

        {!canSave && validationMessage ? (
          <Alert variant="warning">{validationMessage}</Alert>
        ) : null}

        {/* Form Footer Actions */}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-end">
          <Button
            type="button"
            variant="outline"
            onClick={handleReset}
            disabled={saving}
            className="min-h-[42px] w-full sm:w-auto"
          >
            <RotateCcw className="h-4 w-4" aria-hidden="true" />
            <span>Reset</span>
          </Button>

          <Button
            type="submit"
            variant="primary"
            loading={saving}
            disabled={!canSave}
            className="min-h-[42px] w-full sm:w-auto"
          >
            {!saving ? <Save className="h-4 w-4" aria-hidden="true" /> : null}
            <span>{saving ? 'Saving...' : 'Save Profile'}</span>
          </Button>
        </div>
      </form>

      <PhoneVerificationCard />
    </div>
  );
};

export default React.memo(StudentProfile);
