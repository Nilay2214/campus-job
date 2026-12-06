const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_ALLOWED_CHARS = /^[+0-9\s\-()]+$/;
const CANONICAL_E164 = /^\+[1-9]\d{7,14}$/;
const INDIAN_MOBILE_10 = /^[6-9]\d{9}$/;
const INDIAN_MOBILE_12 = /^91[6-9]\d{9}$/;
const CANONICAL_INDIAN_MOBILE = /^\+91[6-9]\d{9}$/;

export const PHONE_FORMAT_ERROR =
  'Please enter a valid 10-digit Indian mobile number or international E.164 format (e.g. +91 9876543210).';

export const normalizePhoneNumber = (value) => {
  const trimmed = (value || '').trim();
  if (!trimmed || !PHONE_ALLOWED_CHARS.test(trimmed)) {
    return '';
  }
  const stripped = trimmed.replace(/[\s\-()]/g, '');
  if (!stripped) {
    return '';
  }
  const plusIndex = stripped.indexOf('+');
  if (plusIndex > 0 || (plusIndex === 0 && stripped.indexOf('+', 1) >= 0)) {
    return '';
  }

  let canonical = '';
  if (stripped.startsWith('+')) {
    canonical = stripped;
  } else if (INDIAN_MOBILE_10.test(stripped)) {
    canonical = `+91${stripped}`;
  } else if (INDIAN_MOBILE_12.test(stripped)) {
    canonical = `+${stripped}`;
  } else {
    return '';
  }

  if (!CANONICAL_E164.test(canonical)) {
    return '';
  }
  if (canonical.startsWith('+91') && !CANONICAL_INDIAN_MOBILE.test(canonical)) {
    return '';
  }
  return canonical;
};

export const validateMobilePhone = (value) => {
  const trimmed = (value || '').trim();
  if (!trimmed) return 'Mobile number is required.';
  if (!normalizePhoneNumber(trimmed)) return PHONE_FORMAT_ERROR;
  return '';
};

export const utf8ByteLength = (str) => new TextEncoder().encode(str || '').length;

export const validateEmail = (value) => {
  const trimmed = (value || '').trim();
  if (!trimmed) return 'Email address is required.';
  if (!EMAIL_PATTERN.test(trimmed)) return 'Please enter a valid email address.';
  return '';
};

export const maskEmailForDisplay = (email) => {
  const trimmed = (email || '').trim();
  const atIndex = trimmed.indexOf('@');
  if (atIndex < 0) return '';
  const local = trimmed.slice(0, atIndex);
  const domain = trimmed.slice(atIndex);
  if (local.length <= 2) return `***${domain}`;
  return `${local.slice(0, 2)}***${domain}`;
};

export const validatePasswordRules = (password = '') => {
  const byteLength = utf8ByteLength(password);
  const hasContent = Boolean(password.trim());
  const minLengthOk = hasContent && password.length >= 8;
  const maxBytesOk = byteLength <= 72;

  let strengthScore = 0;
  if (minLengthOk) strengthScore += 1;
  if (/[A-Z]/.test(password) && /[a-z]/.test(password)) strengthScore += 1;
  if (/\d/.test(password)) strengthScore += 1;
  if (/[^A-Za-z0-9]/.test(password) || password.length >= 12) strengthScore += 1;

  const strengthLabels = ['Too short', 'Weak', 'Fair', 'Good', 'Strong'];
  const strengthLabel = !password
    ? 'Empty'
    : !minLengthOk
    ? 'Too short'
    : !maxBytesOk
    ? 'Too long'
    : strengthLabels[strengthScore] || 'Fair';

  return {
    byteLength,
    minLengthOk,
    maxBytesOk,
    isValid: minLengthOk && maxBytesOk,
    strengthScore: minLengthOk && maxBytesOk ? strengthScore : 0,
    strengthLabel,
  };
};

const extractFirstFieldValidationError = (data) => {
  if (!data || typeof data !== 'object' || Array.isArray(data)) return '';
  const first = Object.values(data).find((val) => typeof val === 'string' && val.trim());
  return first ? first.trim() : '';
};

export const extractAuthErrorMessage = (error, fallback = 'Something went wrong. Please try again.') => {
  const status = error?.status ?? error?.response?.status;
  const fieldValidationMsg =
    status === 400 ? extractFirstFieldValidationError(error?.details ?? error?.response?.data) : '';
  const rawMessage =
    error?.details?.error ||
    error?.details?.message ||
    error?.response?.data?.error ||
    error?.response?.data?.message ||
    fieldValidationMsg ||
    error?.message ||
    fallback;

  if (status === 429) {
    if (error?.retryAfterSeconds && !String(rawMessage).toLowerCase().includes('second')) {
      return `${rawMessage} Please wait ${error.retryAfterSeconds}s before trying again.`;
    }
    return rawMessage || 'Too many requests. Please wait a moment and try again.';
  }

  if (status === 503) {
    return (
      error?.details?.message ||
      error?.details?.error ||
      error?.message ||
      'This service is temporarily unavailable. Please try again shortly.'
    );
  }

  return rawMessage;
};
