import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { toast } from 'react-toastify';
import {
  Building2,
  ExternalLink,
  Globe,
  MapPin,
  PlusCircle,
  RotateCcw,
  Save,
  Trash2,
} from 'lucide-react';
import companyService from '../../services/companyService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Skeleton from '../../components/ui/Skeleton';
import Textarea from '../../components/ui/Textarea';
import PhoneVerificationCard from '../../components/auth/PhoneVerificationCard';
import { extractSectionError } from '../../utils/recruiterDashboardUtils';

const isValidUrl = (value) => {
  if (!value) return true;
  try {
    const u = new URL(String(value).trim());
    return u.protocol === 'http:' || u.protocol === 'https:';
  } catch {
    return false;
  }
};

const CompanyProfile = () => {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [companies, setCompanies] = useState([]);
  const [selectedId, setSelectedId] = useState(null);
  const [isAddingNew, setIsAddingNew] = useState(false);
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [logoLoadFailed, setLogoLoadFailed] = useState(false);

  const mountedRef = useRef(true);
  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    if (!confirmDeleteOpen || deleting) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') setConfirmDeleteOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [confirmDeleteOpen, deleting]);

  const company = useMemo(() => {
    if (isAddingNew) return null;
    if (!companies.length) return null;
    return companies.find((c) => String(c.id) === String(selectedId)) ?? companies[0];
  }, [companies, selectedId, isAddingNew]);

  const loadCompany = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await companyService.getMyCompanies();
      if (!mountedRef.current) return;
      const list = Array.isArray(data) ? data : [];
      setCompanies(list);
      setIsAddingNew(false);
      setSelectedId((prev) => {
        if (prev != null && list.some((c) => String(c.id) === String(prev))) return prev;
        return list[0]?.id ?? null;
      });
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      const msg = extractSectionError(e, 'Failed to load company');
      setError(msg);
      setCompanies([]);
      setSelectedId(null);
    } finally {
      if (mountedRef.current) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    loadCompany();
  }, [loadCompany]);

  const initialValues = useMemo(
    () => ({
      name: company?.name ?? '',
      industry: company?.industry ?? '',
      website: company?.website ?? '',
      location: company?.location ?? '',
      description: company?.description ?? '',
      logo: company?.logo ?? '',
    }),
    [company]
  );

  const [form, setForm] = useState(initialValues);

  useEffect(() => {
    setForm(initialValues);
    setLogoLoadFailed(false);
  }, [initialValues]);

  // Declared unconditionally at top before early returns to preserve React hook ordering
  const logoInitials = useMemo(() => {
    const name = String(form?.name ?? '').trim();
    const parts = name.split(/\s+/).filter(Boolean);
    const first = parts[0]?.[0] ?? '';
    const second = parts.length > 1 ? parts[1]?.[0] ?? '' : parts[0]?.[1] ?? '';
    return `${first}${second}`.toUpperCase() || 'CO';
  }, [form?.name]);

  const setField = (key, value) => {
    setError('');
    if (key === 'logo') setLogoLoadFailed(false);
    setForm((prev) => ({ ...prev, [key]: value }));
  };

  const validation = useMemo(() => {
    const name = String(form?.name ?? '').trim();
    if (!name) return 'Company Name is required.';
    const website = String(form?.website ?? '').trim();
    if (website && !isValidUrl(website)) {
      return 'Company Website must be a valid URL (http:// or https://).';
    }
    const logo = String(form?.logo ?? '').trim();
    if (logo && !isValidUrl(logo)) {
      return 'Logo URL must be a valid URL (http:// or https://).';
    }
    return '';
  }, [form]);

  const canSubmit = !loading && !saving && !deleting && !validation;

  const handleReset = () => {
    setForm(initialValues);
    setError('');
    setLogoLoadFailed(false);
    toast.info('Changes reset');
  };

  const handleStartAddCompany = () => {
    setError('');
    setIsAddingNew(true);
    setLogoLoadFailed(false);
  };

  const handleSelectCompany = (nextId) => {
    setError('');
    setIsAddingNew(false);
    setSelectedId(nextId);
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
        name: String(form?.name ?? '').trim(),
        industry: String(form?.industry ?? '').trim(),
        website: String(form?.website ?? '').trim(),
        location: String(form?.location ?? '').trim(),
        description: String(form?.description ?? '').trim(),
        logo: String(form?.logo ?? '').trim(),
      };

      if (company?.id) {
        const updated = await companyService.updateCompany(company.id, payload);
        if (!mountedRef.current) return;
        const savedCompany = updated ?? { ...company, ...payload };
        setCompanies((prev) =>
          prev.map((c) => (String(c.id) === String(company.id) ? savedCompany : c))
        );
        toast.success('Company profile updated');
      } else {
        const created = await companyService.createCompany(payload);
        if (!mountedRef.current) return;
        const savedCompany = created ?? { ...payload, id: null };
        setIsAddingNew(false);
        setCompanies((prev) => [...prev, savedCompany]);
        if (savedCompany?.id != null) {
          setSelectedId(savedCompany.id);
        }
        toast.success('Company profile created');
      }
    } catch (err) {
      if (!mountedRef.current || err?.status === 401) return;
      const msg = extractSectionError(err, 'Failed to save company profile');
      setError(msg);
      toast.error(msg);
    } finally {
      if (mountedRef.current) {
        setSaving(false);
      }
    }
  };

  const handleConfirmDelete = async () => {
    if (!company?.id || deleting) return;
    setDeleting(true);
    setError('');
    try {
      await companyService.deleteCompany(company.id);
      if (!mountedRef.current) return;
      const remaining = companies.filter((c) => String(c.id) !== String(company.id));
      setCompanies(remaining);
      setSelectedId(remaining[0]?.id ?? null);
      setIsAddingNew(false);
      setConfirmDeleteOpen(false);
      toast.success('Company deleted');
    } catch (err) {
      if (!mountedRef.current || err?.status === 401) return;
      const msg = extractSectionError(err, 'Failed to delete company');
      setError(msg);
      setConfirmDeleteOpen(false);
      toast.error(msg);
    } finally {
      if (mountedRef.current) {
        setDeleting(false);
      }
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-6xl space-y-6" role="status" aria-label="Loading company profile">
        <h1 className="sr-only">Company Profile</h1>
        <Skeleton className="h-24 w-full rounded-[12px]" />
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <Skeleton className="h-72 w-full rounded-[12px] lg:col-span-5" />
          <Skeleton className="h-96 w-full rounded-[12px] lg:col-span-7" />
        </div>
      </div>
    );
  }

  if (error && !company && !form.name) {
    return (
      <div className="mx-auto max-w-3xl">
        <h1 className="sr-only">Company Profile</h1>
        <Alert
          variant="danger"
          title="Error loading company profile"
          action={
            <Button variant="outline" size="sm" onClick={loadCompany}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      </div>
    );
  }

  const safeWebsite =
    form?.website && isValidUrl(form.website) ? String(form.website).trim() : null;
  const safeLogoUrl =
    form?.logo && isValidUrl(form.logo) && !logoLoadFailed ? String(form.logo).trim() : null;

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      {/* Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 lg:flex-row lg:items-center lg:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <Building2 className="h-4 w-4" aria-hidden="true" />
            </span>
            <Badge variant={company?.id ? 'success' : 'warning'}>
              {company?.id ? 'Profile Active' : 'New Organization'}
            </Badge>
            {companies.length > 0 ? (
              <Badge variant="neutral">
                {companies.length} {companies.length === 1 ? 'Company' : 'Companies'}
              </Badge>
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Company Profile
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            View and update your organization details visible on campus job listings.
          </p>
        </div>

        {companies.length > 0 ? (
          <div className="flex flex-col gap-2.5 sm:flex-row sm:items-end">
            {companies.length > 1 || isAddingNew ? (
              <div className="min-w-[210px]">
                <Select
                  id="company-selector"
                  label="Selected Organization"
                  value={isAddingNew ? '' : String(company?.id ?? '')}
                  onChange={(e) => {
                    if (e.target.value) handleSelectCompany(e.target.value);
                  }}
                  aria-label="Select organization"
                  className="min-h-[42px]"
                >
                  {isAddingNew ? <option value="">New Organization (Unsaved)</option> : null}
                  {companies.map((c) => (
                    <option key={c.id} value={String(c.id)}>
                      {c.name}
                    </option>
                  ))}
                </Select>
              </div>
            ) : null}

            <Button
              type="button"
              variant={isAddingNew ? 'secondary' : 'outline'}
              onClick={handleStartAddCompany}
              disabled={saving || deleting || isAddingNew}
              className="min-h-[42px] shrink-0"
            >
              <PlusCircle className="h-4 w-4" aria-hidden="true" />
              <span>Add Company</span>
            </Button>
          </div>
        ) : null}
      </header>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Live Preview Card */}
        <div className="min-w-0 lg:col-span-5">
          <Card className="p-5 sm:p-6">
            <div className="flex items-start gap-4 border-b border-[#E2E8F0] pb-5">
              {safeLogoUrl ? (
                <img
                  src={safeLogoUrl}
                  alt={`${form?.name || 'Company'} logo`}
                  onError={() => setLogoLoadFailed(true)}
                  className="h-14 w-14 shrink-0 rounded-[12px] border border-[#E2E8F0] bg-white object-cover"
                />
              ) : (
                <div
                  className="grid h-14 w-14 shrink-0 place-items-center rounded-[12px] border border-blue-100 bg-[#EFF6FF] text-sm font-bold text-[#2563EB]"
                  aria-label="Company logo placeholder"
                >
                  {logoInitials}
                </div>
              )}
              <div className="min-w-0 flex-1">
                <p className="text-xs font-medium uppercase tracking-wider text-[#64748B]">
                  Employer Preview
                </p>
                <h2 className="mt-1 truncate text-lg font-semibold text-[#0F172A]">
                  {form?.name || 'Company Name'}
                </h2>
                <p className="mt-0.5 text-sm text-[#64748B]">
                  {form?.industry || 'Industry not specified'}
                </p>
              </div>
            </div>

            <div className="mt-5 space-y-3 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 text-sm">
              <div className="flex items-center gap-2 text-[#0F172A]">
                <MapPin className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                <span>{form?.location || 'Location not specified'}</span>
              </div>

              <div className="flex items-center gap-2">
                <Globe className="h-4 w-4 shrink-0 text-[#64748B]" aria-hidden="true" />
                {safeWebsite ? (
                  <a
                    href={safeWebsite}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex min-w-0 items-center gap-1 font-medium text-[#2563EB] hover:text-[#1D4ED8]"
                  >
                    <span className="truncate">{safeWebsite}</span>
                    <ExternalLink className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  </a>
                ) : (
                  <span className="text-[#64748B]">Website not specified</span>
                )}
              </div>
            </div>

            <div className="mt-5">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-[#64748B]">
                About Organization
              </h3>
              <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-[#0F172A]">
                {form?.description || 'No organization description added yet.'}
              </p>
            </div>
          </Card>
        </div>

        {/* Edit / Create Form */}
        <div className="min-w-0 lg:col-span-7">
          <Card className="p-5 sm:p-6">
            {error ? (
              <Alert variant="danger" className="mb-5">
                {error}
              </Alert>
            ) : null}

            <form onSubmit={handleSubmit} noValidate aria-label="Edit company profile" className="space-y-4">
              <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                <div className="md:col-span-2">
                  <Input
                    id="name"
                    label={
                      <>
                        Company Name <span className="text-[#DC2626]">*</span>
                      </>
                    }
                    value={form?.name ?? ''}
                    onChange={(e) => setField('name', e.target.value)}
                    aria-label="Company name"
                    required
                  />
                </div>

                <Input
                  id="industry"
                  label="Industry"
                  value={form?.industry ?? ''}
                  onChange={(e) => setField('industry', e.target.value)}
                  placeholder="Information Technology"
                  aria-label="Industry"
                />

                <Input
                  id="website"
                  type="url"
                  label="Company Website"
                  value={form?.website ?? ''}
                  onChange={(e) => setField('website', e.target.value)}
                  placeholder="https://company.com"
                  aria-label="Company website"
                />

                <div className="md:col-span-2">
                  <Input
                    id="location"
                    label="Headquarters / Location"
                    value={form?.location ?? ''}
                    onChange={(e) => setField('location', e.target.value)}
                    placeholder="Bengaluru, India"
                    aria-label="Headquarters"
                  />
                </div>

                <div className="md:col-span-2">
                  <Input
                    id="logo"
                    type="url"
                    label="Logo URL"
                    value={form?.logo ?? ''}
                    onChange={(e) => setField('logo', e.target.value)}
                    placeholder="https://company.com/logo.png"
                    aria-label="Company logo URL"
                  />
                </div>

                <div className="md:col-span-2">
                  <Textarea
                    id="description"
                    label="Description"
                    rows={5}
                    value={form?.description ?? ''}
                    onChange={(e) => setField('description', e.target.value)}
                    placeholder="About your company..."
                    aria-label="Company description"
                  />
                </div>
              </div>

              {validation ? <Alert variant="warning">{validation}</Alert> : null}

              <div className="flex flex-col-reverse gap-3 border-t border-[#E2E8F0] pt-4 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  {company?.id ? (
                    <Button
                      type="button"
                      variant="danger"
                      onClick={() => setConfirmDeleteOpen(true)}
                      disabled={saving || deleting}
                      className="min-h-[42px] w-full sm:w-auto"
                    >
                      <Trash2 className="h-4 w-4" aria-hidden="true" />
                      <span>Delete Company</span>
                    </Button>
                  ) : isAddingNew && companies.length > 0 ? (
                    <Button
                      type="button"
                      variant="outline"
                      onClick={() => {
                        setIsAddingNew(false);
                        setError('');
                      }}
                      disabled={saving || deleting}
                      className="min-h-[42px] w-full sm:w-auto"
                    >
                      Cancel New
                    </Button>
                  ) : null}
                </div>

                <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center">
                  <Button
                    type="button"
                    variant="outline"
                    onClick={handleReset}
                    disabled={saving || deleting}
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
                    aria-label="Save Changes"
                    className="min-h-[42px] w-full sm:w-auto"
                  >
                    {!saving ? <Save className="h-4 w-4" aria-hidden="true" /> : null}
                    <span>
                      {saving ? 'Saving...' : company?.id ? 'Update Company' : 'Create Company'}
                    </span>
                  </Button>
                </div>
              </div>
            </form>
          </Card>
        </div>
      </div>

      <PhoneVerificationCard />

      {confirmDeleteOpen && company?.id ? (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-company-title"
          aria-describedby="delete-company-description"
        >
          <div className="w-full max-w-md rounded-[12px] border border-[#E2E8F0] bg-white p-6 shadow-xl">
            <h2 id="delete-company-title" className="text-lg font-semibold text-[#0F172A]">
              Delete Company?
            </h2>
            <p
              id="delete-company-description"
              className="mt-2 text-sm leading-6 text-[#64748B]"
            >
              Are you sure you want to delete{' '}
              <span className="font-semibold text-[#0F172A]">{company.name}</span>? This cannot be
              undone. Companies with active or historical job postings cannot be deleted until their
              jobs are removed.
            </p>
            <div className="mt-6 flex flex-col-reverse gap-2.5 sm:flex-row sm:justify-end">
              <Button
                type="button"
                variant="outline"
                onClick={() => setConfirmDeleteOpen(false)}
                disabled={deleting}
              >
                Cancel
              </Button>
              <Button
                type="button"
                variant="danger"
                loading={deleting}
                disabled={deleting}
                onClick={handleConfirmDelete}
              >
                {deleting ? 'Deleting...' : 'Confirm Delete'}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
};

export default React.memo(CompanyProfile);
