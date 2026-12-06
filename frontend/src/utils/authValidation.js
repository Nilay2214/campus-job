const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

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

export const extractAuthErrorMessage = (error, fallback = 'Something went wrong. Please try again.') => {
  const status = error?.status ?? error?.response?.status;
  const rawMessage =
    error?.message ||
    error?.details?.error ||
    error?.details?.message ||
    error?.response?.data?.error ||
    error?.response?.data?.message ||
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
