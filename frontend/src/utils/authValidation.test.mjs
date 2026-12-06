import test from 'node:test';
import assert from 'node:assert/strict';
import {
  extractAuthErrorMessage,
  normalizePhoneNumber,
  validateMobilePhone,
} from './authValidation.js';

test('normalizes formatted Indian mobile numbers into canonical +91 E.164', () => {
  assert.equal(normalizePhoneNumber('+91 9876543210'), '+919876543210');
  assert.equal(normalizePhoneNumber('98765-43210'), '+919876543210');
  assert.equal(normalizePhoneNumber('(+91) 98765-43210'), '+919876543210');
  assert.equal(normalizePhoneNumber('9876543210'), '+919876543210');
  assert.equal(normalizePhoneNumber('919876543210'), '+919876543210');
});

test('does not silently route non-Indian 10-digit numbers to +91 and rejects malformed phones', () => {
  assert.equal(normalizePhoneNumber('4155552671'), '');
  assert.equal(normalizePhoneNumber('0123456789'), '');
  assert.equal(normalizePhoneNumber('123'), '');
  assert.equal(normalizePhoneNumber('+91 1234567890'), '');
  assert.equal(normalizePhoneNumber('abc'), '');
  assert.equal(normalizePhoneNumber('+1 (415) 555-2671'), '+14155552671');

  assert.notEqual(validateMobilePhone('4155552671'), '');
  assert.notEqual(validateMobilePhone(''), '');
  assert.equal(validateMobilePhone('(+91) 98765-43210'), '');
});

test('extracts field-level 400 validation errors as well as 401/403/429/503 responses', () => {
  const err400 = {
    status: 400,
    message: 'Request failed with status code 400',
    details: { phoneNumber: 'Invalid phone number format.' },
  };
  assert.equal(extractAuthErrorMessage(err400), 'Invalid phone number format.');

  const err401 = {
    status: 401,
    details: { error: 'Invalid OTP code. 2 attempt(s) remaining.' },
  };
  assert.equal(extractAuthErrorMessage(err401), 'Invalid OTP code. 2 attempt(s) remaining.');

  const err429 = {
    status: 429,
    retryAfterSeconds: 45,
    details: { error: 'Please wait before retrying.' },
  };
  assert.equal(
    extractAuthErrorMessage(err429),
    'Please wait before retrying. Please wait 45s before trying again.'
  );

  const err503 = {
    status: 503,
    details: { error: 'Unable to dispatch verification code right now. Please try again later.' },
  };
  assert.equal(
    extractAuthErrorMessage(err503),
    'Unable to dispatch verification code right now. Please try again later.'
  );
});
