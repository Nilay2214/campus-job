import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { toast } from 'react-toastify';
import { ArrowLeft, Edit3, RotateCcw, Save } from 'lucide-react';
import { getRecruiterJob, updateRecruiterJob } from '../../services/recruiterJobService';
import Alert from '../../components/ui/Alert';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import Textarea from '../../components/ui/Textarea';
import { extractSectionError } from '../../utils/recruiterDashboardUtils';

const MIN_TITLE_LENGTH = 3;
const STATUS_OPTIONS = ['ACTIVE', 'CLOSED', 'DRAFT'];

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

const toSkillString = (value) => {
  if (value == null) return '';
  if (Array.isArray(value)) return value.filter(Boolean).join(', ');
  return String(value);
};

const toLocalDateTime = (dateOnly) => {
  if (!dateOnly) return null;
  return `${dateOnly}T23:59:59`;
};

const toDateOnly = (value) => {
  if (!value) return '';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return '';
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
};

const fromSkillString = (value) =>
  String(value ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
    .join(', ');

const EditJob = () => {
  const navigate = useNavigate();
  const { jobId } = useParams();

  const [fetching, setFetching] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [notFound, setNotFound] = useState(false);

  const [form, setForm] = useState({
    title: '',
    companyId: '',
    companyName: '',
    location: '',
    experience: '',
    employmentType: 'FULL_TIME',
    workMode: 'ONSITE',
    salaryMin: '',
    salaryMax: '',
    requiredSkills: '',
    description: '',
    eligibility: '',
    deadline: '',
    status: 'ACTIVE',
  });

  const mountedRef = useRef(true);
  const seqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const setField = (key, value) => {
    setError('');
    setForm((prev) => ({
      ...prev,
      [key]: value,
    }));
  };

  const applyPopulation = (job) => {
    setForm({
      title: String(job?.title ?? ''),
      companyId: job?.company?.id ?? job?.companyId ?? '',
      companyName: job?.company?.name ?? job?.companyName ?? '',
      location: String(job?.location ?? ''),
      experience: String(job?.experience ?? ''),
      employmentType: String(job?.employmentType ?? 'FULL_TIME'),
      workMode: String(job?.workMode ?? 'ONSITE'),
      salaryMin:
        job?.salaryMin == null
          ? ''
          : Number.isFinite(Number(job.salaryMin))
          ? String(job.salaryMin)
          : '',
      salaryMax:
        job?.salaryMax == null
          ? ''
          : Number.isFinite(Number(job.salaryMax))
          ? String(job.salaryMax)
          : '',
      requiredSkills: toSkillString(job?.requiredSkills ?? job?.skills),
      description: String(job?.description ?? job?.jobDescription ?? ''),
      eligibility: String(job?.eligibility ?? job?.qualifications ?? ''),
      deadline: toDateOnly(job?.deadline),
      status: String(job?.status ?? 'ACTIVE').toUpperCase(),
    });
  };

  const fetchJob = useCallback(async () => {
    if (!jobId) return;
    const seq = ++seqRef.current;
    setFetching(true);
    setError('');
    setNotFound(false);

    try {
      const data = await getRecruiterJob(jobId);
      if (!mountedRef.current || seqRef.current !== seq) return;
      if (!data) {
        setNotFound(true);
        return;
      }
      applyPopulation(data);
    } catch (e) {
      if (!mountedRef.current || seqRef.current !== seq || e?.status === 401) return;
      const is404 = (e?.status ?? e?.response?.status) === 404;
      const msg = is404 ? 'Job not found' : extractSectionError(e, 'Failed to load job');
      setError(msg);
      if (is404) setNotFound(true);
    } finally {
      if (mountedRef.current && seqRef.current === seq) {
        setFetching(false);
      }
    }
  }, [jobId]);

  useEffect(() => {
    fetchJob();
  }, [fetchJob]);

  const validation = useMemo(() => {
    const title = String(form.title ?? '').trim();
    if (!title) return 'Job Title is required.';
    if (title.length < MIN_TITLE_LENGTH) {
      return `Job Title must be at least ${MIN_TITLE_LENGTH} characters.`;
    }

    const location = String(form.location ?? '').trim();
    if (!location) return 'Location is required.';

    const salaryMin = Number(form.salaryMin);
    if (form.salaryMin === '' || !Number.isFinite(salaryMin) || salaryMin <= 0) {
      return 'Minimum salary must be greater than 0.';
    }

    const salaryMax = Number(form.salaryMax);
    if (form.salaryMax === '' || !Number.isFinite(salaryMax) || salaryMax <= 0) {
      return 'Maximum salary is required and must be greater than 0.';
    }
    if (salaryMax < salaryMin) return 'Salary Max must be >= Salary Min.';

    const description = String(form.description ?? '').trim();
    if (!description) return 'Job Description is required.';

    if (!isValidFutureOrToday(form.deadline)) {
      return 'Application Deadline must be today or in the future.';
    }

    return '';
  }, [form]);

  const canSubmit = !fetching && !saving && !validation && Boolean(jobId);

  const resetForm = () => {
    toast.info('Form reset');
    fetchJob();
  };

  const handleSubmit = async (e) => {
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
        employmentType: String(form.employmentType ?? 'FULL_TIME'),
        workMode: String(form.workMode ?? 'ONSITE'),
        salaryMin: Number(form.salaryMin),
        salaryMax: Number(form.salaryMax),
        requiredSkills: fromSkillString(form.requiredSkills),
        description: String(form.description ?? '').trim(),
        eligibility: String(form.eligibility ?? '').trim(),
        deadline: toLocalDateTime(form.deadline),
        status: String(form.status ?? 'ACTIVE').toUpperCase(),
      };

      await updateRecruiterJob(jobId, payload);
      if (!mountedRef.current) return;
      toast.success('Job updated successfully');
      navigate('/recruiter/manage-jobs');
    } catch (err) {
      if (!mountedRef.current || err?.status === 401) return;
      const msg = extractSectionError(err, 'Failed to update job');
      setError(msg);
      toast.error(msg);
    } finally {
      if (mountedRef.current) {
        setSaving(false);
      }
    }
  };

  if (fetching && !form.title) {
    return (
      <div className="mx-auto max-w-4xl space-y-6" role="status" aria-label="Loading job details">
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <Card className="p-6 space-y-4">
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {[1, 2, 3, 4, 5, 6].map((idx) => (
              <Skeleton key={idx} className="h-14 w-full" />
            ))}
          </div>
        </Card>
      </div>
    );
  }

  if (error && notFound) {
    return (
      <div className="mx-auto max-w-3xl">
        <Alert
          variant="danger"
          title="Job Not Found"
          action={
            <div className="flex gap-2">
              <Button variant="outline" size="sm" onClick={fetchJob}>
                Retry
              </Button>
              <Button variant="primary" size="sm" onClick={() => navigate('/recruiter/jobs')}>
                Back to Jobs
              </Button>
            </div>
          }
        >
          {error}
        </Alert>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Edit3 className="h-4 w-4" aria-hidden="true" />
            </span>
            {form.companyName ? (
              <span className="text-xs font-medium text-[#64748B]">{form.companyName}</span>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Edit Job
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Update role details, compensation range, deadline, or publication status.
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

      <form onSubmit={handleSubmit} noValidate aria-label="Edit job form" className="space-y-6">
        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Role &amp; Compensation</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              Changes take effect immediately after saving.
            </p>
          </div>

          <div className="mt-5 grid grid-cols-1 gap-4 md:grid-cols-2">
            <Input
              id="title"
              label={
                <>
                  Job Title <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.title}
              onChange={(e) => setField('title', e.target.value)}
              aria-label="Job title"
              required
              minLength={MIN_TITLE_LENGTH}
            />

            <Input
              id="location"
              label={
                <>
                  Location <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.location}
              onChange={(e) => setField('location', e.target.value)}
              aria-label="Location"
              required
            />

            <Input
              id="experience"
              label={
                <>
                  Experience <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.experience}
              onChange={(e) => setField('experience', e.target.value)}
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

            <Select
              id="status"
              label="Status"
              value={form.status}
              onChange={(e) => setField('status', e.target.value)}
              aria-label="Job status"
              className="min-h-[44px]"
            >
              {STATUS_OPTIONS.map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </Select>

            <Input
              id="salaryMin"
              type="number"
              min={1}
              label={
                <>
                  Salary Min (Annual INR) <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.salaryMin}
              onChange={(e) => setField('salaryMin', e.target.value)}
              aria-label="Salary min"
              required
            />

            <Input
              id="salaryMax"
              type="number"
              min={1}
              label={
                <>
                  Salary Max (Annual INR) <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.salaryMax}
              onChange={(e) => setField('salaryMax', e.target.value)}
              aria-label="Salary max"
              required
            />

            <div className="md:col-span-2">
              <Input
                id="deadline"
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
            </div>
          </div>
        </Card>

        <Card className="p-5 sm:p-6">
          <div className="border-b border-[#E2E8F0] pb-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Requirements &amp; Description</h2>
            <p className="mt-1 text-xs text-[#64748B]">
              Update required skills, role description, and candidate eligibility criteria.
            </p>
          </div>

          <div className="mt-5 space-y-4">
            <Input
              id="requiredSkills"
              label={
                <>
                  Required Skills <span className="text-[#DC2626]">*</span>
                </>
              }
              value={form.requiredSkills}
              onChange={(e) => setField('requiredSkills', e.target.value)}
              placeholder="React, Spring Boot, MySQL"
              aria-label="Required skills"
              required
            />

            <Textarea
              id="description"
              label={
                <>
                  Job Description <span className="text-[#DC2626]">*</span>
                </>
              }
              rows={5}
              value={form.description}
              onChange={(e) => setField('description', e.target.value)}
              aria-label="Job description"
              required
            />

            <Textarea
              id="eligibility"
              label="Eligibility & Qualifications"
              rows={3}
              value={form.eligibility}
              onChange={(e) => setField('eligibility', e.target.value)}
              aria-label="Eligibility"
            />
          </div>
        </Card>

        {validation ? <Alert variant="warning">{validation}</Alert> : null}

        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-end">
          <Button
            type="button"
            variant="outline"
            onClick={() => navigate('/recruiter/manage-jobs')}
            disabled={saving}
            aria-label="Cancel"
            className="min-h-[42px] w-full sm:w-auto"
          >
            Cancel
          </Button>

          <Button
            type="button"
            variant="outline"
            onClick={resetForm}
            disabled={saving || fetching}
            aria-label="Reset"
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
            aria-label="Save changes"
            className="min-h-[42px] w-full sm:w-auto"
          >
            {!saving ? <Save className="h-4 w-4" aria-hidden="true" /> : null}
            <span>{saving ? 'Saving...' : 'Save Changes'}</span>
          </Button>
        </div>
      </form>
    </div>
  );
};

export default React.memo(EditJob);
