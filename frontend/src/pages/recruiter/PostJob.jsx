import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ArrowLeft, PlusCircle, RotateCcw } from 'lucide-react';
import { createJob } from '../../services/recruiterJobService';
import { getMyCompanies } from '../../services/companyService';
import Alert from '../../components/ui/Alert';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Textarea from '../../components/ui/Textarea';
import { extractSectionError } from '../../utils/recruiterDashboardUtils';

const MIN_TITLE_LENGTH = 3;

const isValidFutureOrToday = (value) => {
  if (!value) return false;
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return false;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const target = new Date(d);
  target.setHours(0, 0, 0, 0);
  return target.getTime() >= today.getTime();
};

const toLocalDateTime = (dateOnly) => {
  if (!dateOnly) return null;
  return `${dateOnly}T23:59:59`;
};

const INITIAL_FORM = {
  title: '',
  companyId: '',
  location: '',
  experience: '',
  employmentType: 'FULL_TIME',
  workMode: 'ONSITE',
  salaryMin: '',
  salaryMax: '',
  requiredSkills: '',
  description: '',
  qualifications: '',
  deadline: '',
  status: 'ACTIVE',
};

const PostJob = () => {
  const navigate = useNavigate();
  const [saving, setSaving] = useState(false);
  const [form, setForm] = useState(INITIAL_FORM);
  const [error, setError] = useState('');
  const [companies, setCompanies] = useState([]);
  const [companiesLoading, setCompaniesLoading] = useState(true);

  const mountedRef = useRef(true);
  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadCompanies = useCallback(async () => {
    setCompaniesLoading(true);
    try {
      const data = await getMyCompanies();
      if (!mountedRef.current) return;
      const list = Array.isArray(data) ? data : [];
      setCompanies(list);
      if (list.length === 1 && list[0]?.id != null) {
        setForm((prev) =>
          prev.companyId ? prev : { ...prev, companyId: String(list[0].id) }
        );
      }
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      const msg = extractSectionError(e, 'Failed to load companies');
      setError(msg);
      toast.error(msg);
    } finally {
      if (mountedRef.current) {
        setCompaniesLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    loadCompanies();
  }, [loadCompanies]);

  const setField = (key, value) => {
    setError('');
    setForm((prev) => ({
      ...prev,
      [key]: value,
    }));
  };

  const validation = useMemo(() => {
    const title = String(form.title ?? '').trim();
    if (!title) return 'Job Title is required.';
    if (title.length < MIN_TITLE_LENGTH) {
      return `Job Title must be at least ${MIN_TITLE_LENGTH} characters.`;
    }

    const companyId = String(form.companyId ?? '').trim();
    if (!companyId) return 'Company is required.';

    const location = String(form.location ?? '').trim();
    if (!location) return 'Location is required.';

    const exp = String(form.experience ?? '').trim();
    if (!exp) return 'Experience is required.';

    const salaryMin = Number(form.salaryMin);
    if (form.salaryMin === '' || !Number.isFinite(salaryMin) || salaryMin <= 0) {
      return 'Minimum salary must be greater than 0.';
    }

    const salaryMax = Number(form.salaryMax);
    if (form.salaryMax === '' || !Number.isFinite(salaryMax) || salaryMax <= 0) {
      return 'Maximum salary is required and must be greater than 0.';
    }
    if (salaryMax < salaryMin) return 'Salary Max must be >= Salary Min.';

    const skills = String(form.requiredSkills ?? '').trim();
    if (!skills) return 'Required Skills is required.';

    const description = String(form.description ?? '').trim();
    if (!description) return 'Job Description is required.';

    if (!isValidFutureOrToday(form.deadline)) {
      return 'Application Deadline must be today or in the future.';
    }

    return '';
  }, [form]);

  const canSubmit = !saving && !validation;

  const resetForm = () => {
    setForm({
      ...INITIAL_FORM,
      companyId: companies.length === 1 && companies[0]?.id != null ? String(companies[0].id) : '',
    });
    setError('');
  };

  const onSubmit = async (e) => {
    e?.preventDefault?.();
    if (!canSubmit) {
      if (validation) toast.error(validation);
      return;
    }

    setSaving(true);
    setError('');

    try {
      const payload = {
        title: String(form.title ?? '').trim(),
        companyId: Number(form.companyId),
        location: String(form.location ?? '').trim(),
        experience: String(form.experience ?? '').trim(),
        employmentType: form.employmentType,
        workMode: form.workMode,
        salaryMin: Number(form.salaryMin),
        salaryMax: Number(form.salaryMax),
        requiredSkills: String(form.requiredSkills ?? '')
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean)
          .join(', '),
        description: String(form.description ?? '').trim(),
        eligibility: String(form.qualifications ?? '').trim(),
        deadline: toLocalDateTime(form.deadline),
        status: form.status || 'ACTIVE',
      };

      const created = await createJob(payload);
      if (!mountedRef.current) return;
      toast.success('Job posted successfully');
      if (created?.id) {
        navigate('/recruiter/jobs');
      } else {
        resetForm();
      }
    } catch (err) {
      if (!mountedRef.current || err?.status === 401) return;
      const msg = extractSectionError(err, 'Failed to post job');
      setError(msg);
      toast.error(msg);
    } finally {
      if (mountedRef.current) {
        setSaving(false);
      }
    }
  };

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <PlusCircle className="h-4 w-4" aria-hidden="true" />
            </span>
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Post New Job
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Publish a new campus placement opening with clear eligibility and role details.
          </p>
        </div>

        <Link
          to="/recruiter/jobs"
          className="inline-flex min-h-[40px] w-full shrink-0 items-center justify-center gap-1.5 rounded-[10px] border border-[#E2E8F0] bg-white px-3.5 py-2 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC] sm:w-auto"
        >
          <ArrowLeft className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
          <span>Back to Jobs</span>
        </Link>
      </header>

      {error ? <Alert variant="danger">{error}</Alert> : null}

      {companies.length === 0 && !companiesLoading ? (
        <Alert
          variant="warning"
          title="Company profile required"
          action={
            <Button
              variant="outline"
              size="sm"
              onClick={() => navigate('/recruiter/profile')}
            >
              Setup Company
            </Button>
          }
        >
          You need an organization profile before posting jobs. Create one in Company Profile
          first.
        </Alert>
      ) : null}

      <form onSubmit={onSubmit} noValidate aria-label="Post job form" className="space-y-6">
        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Role &amp; Compensation</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              Core role metadata displayed to eligible campus students.
            </p>
          </div>

          <div className="mt-5 grid grid-cols-1 gap-4 md:grid-cols-2">
            <Input
              id="title"
              name="title"
              label={
                <>
                  Job Title <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.title}
              onChange={(e) => setField('title', e.target.value)}
              placeholder="Software Engineer"
              aria-label="Job title"
              required
            />

            <Select
              id="companyId"
              name="companyId"
              label={
                <>
                  Company <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.companyId}
              onChange={(e) => setField('companyId', e.target.value)}
              aria-label="Company"
              required
              disabled={companiesLoading}
              className="min-h-[44px]"
            >
              <option value="">
                {companiesLoading ? 'Loading companies...' : 'Select a company'}
              </option>
              {(companies ?? []).map((c) => (
                <option key={c?.id} value={c?.id ?? ''}>
                  {c?.name ?? `Company #${c?.id}`}
                </option>
              ))}
            </Select>

            <Input
              id="location"
              name="location"
              label={
                <>
                  Location <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.location}
              onChange={(e) => setField('location', e.target.value)}
              placeholder="Bengaluru"
              aria-label="Location"
              required
            />

            <Input
              id="experience"
              name="experience"
              label={
                <>
                  Experience <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.experience}
              onChange={(e) => setField('experience', e.target.value)}
              placeholder="0-2 Years or Fresher"
              aria-label="Experience"
              required
            />

            <Select
              id="employmentType"
              label="Employment Type"
              value={form.employmentType}
              onChange={(e) => setField('employmentType', e.target.value)}
              aria-label="Employment type"
              className="min-h-[44px]"
            >
              <option value="FULL_TIME">Full Time</option>
              <option value="PART_TIME">Part Time</option>
              <option value="INTERNSHIP">Internship</option>
              <option value="CONTRACT">Contract</option>
            </Select>

            <Select
              id="workMode"
              label="Work Mode"
              value={form.workMode}
              onChange={(e) => setField('workMode', e.target.value)}
              aria-label="Work mode"
              className="min-h-[44px]"
            >
              <option value="ONSITE">On Site</option>
              <option value="HYBRID">Hybrid</option>
              <option value="REMOTE">Remote</option>
            </Select>

            <Input
              id="salaryMin"
              name="salaryMin"
              type="number"
              min={1}
              label={
                <>
                  Salary Min (Annual INR) <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.salaryMin}
              onChange={(e) => setField('salaryMin', e.target.value)}
              placeholder="500000"
              aria-label="Salary minimum"
              required
            />

            <Input
              id="salaryMax"
              name="salaryMax"
              type="number"
              min={1}
              label={
                <>
                  Salary Max (Annual INR) <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.salaryMax}
              onChange={(e) => setField('salaryMax', e.target.value)}
              placeholder="1200000"
              aria-label="Salary maximum"
              required
            />

            <Input
              id="deadline"
              name="deadline"
              type="date"
              label={
                <>
                  Application Deadline <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.deadline}
              onChange={(e) => setField('deadline', e.target.value)}
              aria-label="Application deadline"
              required
            />

            <Select
              id="status"
              label="Initial Status"
              value={form.status}
              onChange={(e) => setField('status', e.target.value)}
              aria-label="Job status"
              className="min-h-[44px]"
            >
              <option value="ACTIVE">ACTIVE</option>
              <option value="DRAFT">DRAFT</option>
            </Select>
          </div>
        </Card>

        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Requirements &amp; Description</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              Specify required technical skills, role overview, and academic eligibility.
            </p>
          </div>

          <div className="mt-5 space-y-4">
            <Input
              id="requiredSkills"
              name="requiredSkills"
              label={
                <>
                  Required Skills <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.requiredSkills}
              onChange={(e) => setField('requiredSkills', e.target.value)}
              placeholder="React, Spring Boot, MySQL"
              helperText="Separate multiple skills with commas."
              aria-label="Required skills"
              required
            />

            <Textarea
              id="description"
              name="description"
              label={
                <>
                  Job Description <span className="text-[#DC2626]">*</span>
                </>
              }
              rows={5}
              value={form.description}
              onChange={(e) => setField('description', e.target.value)}
              placeholder="Describe day-to-day responsibilities, project scope, and expectations..."
              aria-label="Job description"
              required
            />

            <Textarea
              id="qualifications"
              name="qualifications"
              label="Eligibility & Qualifications"
              rows={3}
              value={form.qualifications}
              onChange={(e) => setField('qualifications', e.target.value)}
              placeholder="e.g., B.Tech CSE/IT, 7.5+ CGPA, 2027 batch"
              aria-label="Qualifications"
            />
          </div>
        </Card>

        {!canSubmit && validation ? <Alert variant="warning">{validation}</Alert> : null}

        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-end">
          <Button
            type="button"
            variant="outline"
            onClick={resetForm}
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
            disabled={!canSubmit}
            className="min-h-[42px] w-full sm:w-auto"
          >
            {!saving ? <PlusCircle className="h-4 w-4" aria-hidden="true" /> : null}
            <span>{saving ? 'Posting...' : 'Post Job'}</span>
          </Button>
        </div>
      </form>
    </div>
  );
};

export default React.memo(PostJob);
