import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  Download,
  FileCheck2,
  FileText,
  FileUp,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import api from '../../api/api';
import { deleteResume, getResumeBlobUrl } from '../../services/resumeService';
import { getStudentProfile } from '../../services/studentProfileService';
import Alert from '../../components/ui/Alert';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import Skeleton from '../../components/ui/Skeleton';
import { extractSectionError } from '../../utils/studentDashboardUtils';

const MAX_BYTES = 5 * 1024 * 1024; // 5 MB
const ALLOWED_MIME = ['application/pdf'];

const formatBytes = (bytes) => {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  const i = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
  const val = bytes / 1024 ** i;
  const precision = i === 0 ? 0 : 2;
  return `${val.toFixed(precision)} ${units[i]}`;
};

const ResumeUpload = () => {
  const fileInputRef = useRef(null);
  const mountedRef = useRef(true);

  const [profileLoading, setProfileLoading] = useState(true);
  const [statusError, setStatusError] = useState('');
  const [profileId, setProfileId] = useState(null);
  const [hasResume, setHasResume] = useState(false);

  const [selectedFile, setSelectedFile] = useState(null);
  const [isDragging, setIsDragging] = useState(false);
  const [validationError, setValidationError] = useState('');
  const [uploading, setUploading] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [downloading, setDownloading] = useState(false);
  const [successMessage, setSuccessMessage] = useState('');

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const canUpload = useMemo(
    () => Boolean(selectedFile) && !validationError && !uploading && !deleting,
    [selectedFile, validationError, uploading, deleting]
  );

  const loadResumeStatus = useCallback(async () => {
    setProfileLoading(true);
    setStatusError('');
    try {
      const profile = await getStudentProfile();
      if (!mountedRef.current) return;
      setProfileId(profile?.id ?? null);
      setHasResume(Boolean(profile?.resumeUrl && String(profile.resumeUrl).trim()));
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      setProfileId(null);
      setHasResume(false);
      setStatusError(
        extractSectionError(e, 'Unable to load your resume status right now. Please try again.')
      );
    } finally {
      if (mountedRef.current) {
        setProfileLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    loadResumeStatus();
  }, [loadResumeStatus]);

  const validateFile = (file) => {
    if (!file) return '';
    if (file.type && !ALLOWED_MIME.includes(file.type)) {
      return 'Only PDF files are allowed.';
    }
    if (file.name && !file.name.toLowerCase().endsWith('.pdf')) {
      return 'Only PDF files are allowed.';
    }
    if (file.size > MAX_BYTES) {
      return 'File size must be 5 MB or less.';
    }
    return '';
  };

  const setFileFromInput = (file) => {
    setValidationError('');
    setSuccessMessage('');
    const err = validateFile(file);
    setValidationError(err);
    setSelectedFile(err ? null : file);
  };

  const onBrowse = () => {
    fileInputRef.current?.click?.();
  };

  const onFileChange = (e) => {
    const file = e?.target?.files?.[0] ?? null;
    setFileFromInput(file);
    if (fileInputRef.current) fileInputRef.current.value = '';
  };

  const onDrop = (e) => {
    e.preventDefault();
    setIsDragging(false);
    const file = e?.dataTransfer?.files?.[0] ?? null;
    setFileFromInput(file);
  };

  const onDragOver = (e) => {
    e.preventDefault();
    if (!isDragging) setIsDragging(true);
  };

  const onDragLeave = (e) => {
    e.preventDefault();
    setIsDragging(false);
  };

  const onRemove = () => {
    setSelectedFile(null);
    setValidationError('');
    setSuccessMessage('');
    if (fileInputRef.current) fileInputRef.current.value = '';
  };

  const onUpload = async () => {
    if (!canUpload || !selectedFile) return;

    setUploading(true);
    setValidationError('');
    setSuccessMessage('');

    try {
      const formData = new FormData();
      formData.append('resume', selectedFile);

      const res = await api.post('/api/students/profile/resume', formData, {
        headers: {
          'Content-Type': 'multipart/form-data',
        },
      });

      const msg = res?.data?.message || 'Resume uploaded successfully.';
      if (!mountedRef.current) return;
      setSuccessMessage(msg);
      setHasResume(true);
      setSelectedFile(null);
      await loadResumeStatus();
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      setValidationError(extractSectionError(e, 'Failed to upload resume'));
    } finally {
      if (mountedRef.current) {
        setUploading(false);
      }
    }
  };

  const onViewResume = async () => {
    if (!profileId || downloading) return;
    setDownloading(true);
    setValidationError('');
    try {
      const blobUrl = await getResumeBlobUrl(profileId);
      if (!blobUrl) {
        setValidationError('Unable to open your current resume. Please try uploading again.');
        return;
      }
      window.open(blobUrl, '_blank', 'noopener,noreferrer');
      setTimeout(() => URL.revokeObjectURL(blobUrl), 60000);
    } catch {
      setValidationError('Failed to download resume.');
    } finally {
      if (mountedRef.current) {
        setDownloading(false);
      }
    }
  };

  const onDelete = async () => {
    if (deleting) return;
    const confirmed = window.confirm(
      'Are you sure you want to delete your resume? This cannot be undone.'
    );
    if (!confirmed) return;

    setDeleting(true);
    setValidationError('');
    setSuccessMessage('');

    try {
      await deleteResume();
      if (!mountedRef.current) return;
      setSuccessMessage('Resume deleted successfully.');
      setHasResume(false);
      setSelectedFile(null);
      if (fileInputRef.current) fileInputRef.current.value = '';
    } catch (e) {
      if (!mountedRef.current || e?.status === 401) return;
      setValidationError(extractSectionError(e, 'Failed to delete resume'));
    } finally {
      if (mountedRef.current) {
        setDeleting(false);
      }
    }
  };

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      {/* Page Header */}
      <header className="flex flex-col gap-4 rounded-[12px] border border-[#E2E8F0] bg-white p-5 shadow-[0_1px_2px_rgba(15,23,42,0.04)] sm:p-6 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
              <FileUp className="h-4 w-4" aria-hidden="true" />
            </span>
            {!profileLoading ? (
              statusError ? (
                <Badge variant="danger">
                  <FileCheck2 className="h-3 w-3" aria-hidden="true" />
                  <span>Status Unavailable</span>
                </Badge>
              ) : (
                <Badge variant={hasResume ? 'success' : 'warning'}>
                  <FileCheck2 className="h-3 w-3" aria-hidden="true" />
                  <span>{hasResume ? 'Resume on File' : 'No Resume Uploaded'}</span>
                </Badge>
              )
            ) : null}
          </div>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-[#0F172A] sm:text-3xl">
            Resume Upload
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Upload a PDF resume (max 5 MB) for recruiters reviewing your applications.
          </p>
        </div>

        <Link
          to="/profile"
          className="inline-flex min-h-[40px] w-full shrink-0 items-center justify-center gap-1.5 rounded-[10px] border border-[#E2E8F0] bg-white px-3.5 py-2 text-sm font-medium text-[#0F172A] transition-colors hover:bg-[#F8FAFC] sm:w-auto"
        >
          <ArrowLeft className="h-4 w-4 text-[#64748B]" aria-hidden="true" />
          <span>Back to Profile</span>
        </Link>
      </header>

      {/* Current Resume Status */}
      {profileLoading ? (
        <Skeleton className="h-20 w-full rounded-[12px]" />
      ) : statusError ? (
        <Alert
          variant="danger"
          title="Could not load resume status"
          action={
            <Button type="button" variant="outline" size="sm" onClick={loadResumeStatus}>
              Retry
            </Button>
          }
        >
          {statusError}
        </Alert>
      ) : hasResume ? (
        <Card className="p-5">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-[10px] border border-green-200 bg-green-50 text-[#16A34A]">
                <FileText className="h-5 w-5" aria-hidden="true" />
              </span>
              <div>
                <h2 className="text-sm font-semibold text-[#0F172A]">Active Resume Stored</h2>
                <p className="mt-0.5 text-xs text-[#64748B]">
                  Your current PDF resume is attached to your profile. Upload a new PDF below to
                  replace it.
                </p>
              </div>
            </div>

            <div className="flex shrink-0 flex-wrap items-center gap-2">
              {profileId ? (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  loading={downloading}
                  disabled={downloading || uploading || deleting}
                  onClick={onViewResume}
                >
                  {!downloading ? <Download className="h-4 w-4" aria-hidden="true" /> : null}
                  <span>{downloading ? 'Opening...' : 'View Resume'}</span>
                </Button>
              ) : null}

              <Button
                type="button"
                variant="danger"
                size="sm"
                loading={deleting}
                disabled={deleting || uploading}
                onClick={onDelete}
              >
                {!deleting ? <Trash2 className="h-4 w-4" aria-hidden="true" /> : null}
                <span>{deleting ? 'Deleting...' : 'Delete Resume'}</span>
              </Button>
            </div>
          </div>
        </Card>
      ) : (
        <Alert variant="information" title="No Resume Uploaded Yet">
          You have not uploaded a resume yet. Choose a PDF file below so recruiters can review your
          profile.
        </Alert>
      )}

      {/* Upload Dropzone Card */}
      <Card className="p-5 sm:p-6">
        <div
          onDrop={onDrop}
          onDragOver={onDragOver}
          onDragLeave={onDragLeave}
          role="group"
          aria-label="Resume file upload"
        >
          <button
            type="button"
            onClick={onBrowse}
            disabled={uploading || deleting}
            aria-label="Browse PDF resume"
            className={`w-full rounded-[12px] border-2 border-dashed px-6 py-10 text-center transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/30 disabled:cursor-not-allowed disabled:opacity-60 ${
              isDragging
                ? 'border-[#2563EB] bg-[#EFF6FF]'
                : 'border-[#CBD5E1] bg-[#F8FAFC] hover:border-[#2563EB]/60 hover:bg-[#EFF6FF]/40'
            }`}
          >
            <div className="mx-auto inline-flex h-12 w-12 items-center justify-center rounded-[12px] border border-blue-100 bg-white text-[#2563EB] shadow-sm">
              <Upload className="h-5 w-5" aria-hidden="true" />
            </div>
            <p className="mt-4 text-sm font-semibold text-[#0F172A]">
              Drag &amp; drop your PDF here, or click to browse
            </p>
            <p className="mt-1 text-xs text-[#64748B]">
              PDF format only &middot; Maximum file size 5 MB
            </p>
          </button>

          <input
            ref={fileInputRef}
            type="file"
            accept="application/pdf,.pdf"
            onChange={onFileChange}
            className="sr-only"
            aria-hidden="true"
            tabIndex={-1}
          />

          <div className="mt-4 space-y-3">
            {selectedFile ? (
              <div className="flex flex-col gap-3 rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-4 sm:flex-row sm:items-center sm:justify-between">
                <div className="flex min-w-0 items-center gap-3">
                  <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-[8px] border border-blue-100 bg-[#EFF6FF] text-[#2563EB]">
                    <FileText className="h-4 w-4" aria-hidden="true" />
                  </span>
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-[#0F172A]">
                      {selectedFile.name}
                    </p>
                    <p className="text-xs text-[#64748B]">Size: {formatBytes(selectedFile.size)}</p>
                  </div>
                </div>

                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={onRemove}
                  disabled={uploading}
                  aria-label="Remove resume"
                  className="shrink-0"
                >
                  <X className="h-4 w-4" aria-hidden="true" />
                  <span>Remove</span>
                </Button>
              </div>
            ) : null}

            {validationError ? <Alert variant="danger">{validationError}</Alert> : null}

            {uploading ? (
              <Alert variant="information" aria-busy="true">
                Uploading resume...
              </Alert>
            ) : null}

            {successMessage ? <Alert variant="success">{successMessage}</Alert> : null}
          </div>

          <div className="mt-5 flex flex-col gap-3 border-t border-[#E2E8F0] pt-4 sm:flex-row sm:items-center sm:justify-end">
            <Button
              type="button"
              variant="primary"
              loading={uploading}
              disabled={!canUpload}
              onClick={onUpload}
              className="min-h-[42px] w-full sm:w-auto"
            >
              {!uploading ? <FileUp className="h-4 w-4" aria-hidden="true" /> : null}
              <span>{uploading ? 'Uploading...' : 'Upload Resume'}</span>
            </Button>
          </div>
        </div>
      </Card>
    </div>
  );
};

export default React.memo(ResumeUpload);
