
import axios from 'axios';

// ============================================================
// API BASE URL
// Production: Render backend
// Development: Local Spring Boot backend
// ============================================================

const DEFAULT_API_BASE_URL = import.meta.env.PROD
  ? 'https://campus-job-veqq.onrender.com'
  : 'http://localhost:8080';

const rawBaseUrl = (import.meta.env.VITE_API_BASE_URL || DEFAULT_API_BASE_URL).trim();
// Strip trailing slashes and any inadvertent trailing /api since service endpoints already specify /api
const API_BASE_URL = rawBaseUrl.replace(/\/+$/, '').replace(/\/api$/, '');

// ============================================================
// CENTRALIZED AXIOS INSTANCE
// ============================================================

const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 90000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

// ============================================================
// SAFE TOKEN HELPERS
// ============================================================

const safeGetToken = () => {
  try {
    return localStorage.getItem('token');
  } catch {
    return null;
  }
};

const safeClearAuth = () => {
  try {
    localStorage.removeItem('token');
    localStorage.removeItem('role');
    localStorage.removeItem('user');
    localStorage.removeItem('onboardingToken');
  } catch {
    // Ignore localStorage errors
  }
};

// ============================================================
// REQUEST INTERCEPTOR
// Attach the JWT token when available (excluding public auth endpoints)
// ============================================================

api.interceptors.request.use(
  (config) => {
    const isPublicAuthEndpoint = config.url && (
      config.url.startsWith('/api/auth/') ||
      config.url.startsWith('api/auth/')
    );

    if (!isPublicAuthEndpoint) {
      const token = safeGetToken();
      if (token) {
        config.headers = config.headers ?? {};
        config.headers.Authorization = `Bearer ${token}`;
      }
    }

    return config;
  },
  (error) => Promise.reject(error)
);

// ============================================================
// RESPONSE INTERCEPTOR
// Normalize errors and handle unauthorized requests
// ============================================================

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    const requestUrl = error?.config?.url || '';

    // Handle expired, disabled, or revoked JWT tokens.
    // Let login/auth pages handle their own 401 responses.
    let sessionExpiredMessage = null;
    if (status === 401) {
      if (!requestUrl.includes('/api/auth/')) {
        safeClearAuth();
        sessionExpiredMessage =
          'Your session has expired or is no longer valid. Please sign in again.';

        try {
          if (typeof window !== 'undefined') {
            window.dispatchEvent(
              new CustomEvent('auth:unauthorized', {
                detail: { message: sessionExpiredMessage },
              })
            );
          }
        } catch {
          // Ignore browser event errors
        }
      }
    }

    if (
      status === 403 &&
      error?.response?.data?.code === 'PHONE_ONBOARDING_REQUIRED' &&
      !requestUrl.includes('/api/auth/')
    ) {
      try {
        if (typeof window !== 'undefined') {
          window.dispatchEvent(new CustomEvent('auth:onboarding-required'));
        }
      } catch {
        // Ignore browser event errors
      }
    }

    const retryAfterRaw =
      error?.response?.data?.retryAfterSeconds ??
      error?.response?.headers?.['retry-after'] ??
      error?.response?.headers?.['Retry-After'];
    const parsedRetryAfter = retryAfterRaw != null ? Number.parseInt(retryAfterRaw, 10) : NaN;
    const retryAfterSeconds = Number.isFinite(parsedRetryAfter) && parsedRetryAfter > 0 ? parsedRetryAfter : undefined;

    const rawData = error?.response?.data;
    const firstFieldError =
      status === 400 && rawData && typeof rawData === 'object' && !Array.isArray(rawData)
        ? Object.values(rawData).find((v) => typeof v === 'string' && v.trim())
        : null;

    // Use a useful message when the server is unreachable or session was revoked.
    let message =
      sessionExpiredMessage ||
      rawData?.error ||
      rawData?.message ||
      firstFieldError ||
      error?.message ||
      'Request failed';

    if (status === 429 && retryAfterSeconds && !String(message).toLowerCase().includes('second')) {
      message = `${message} (Retry in ${retryAfterSeconds}s.)`;
    }

    if (!error.response && error.code === 'ECONNABORTED') {
      message =
        'The server took too long to respond. Please wait a moment and try again.';
    } else if (!error.response) {
      message =
        'Network Error: Unable to reach the server. Please check your connection and try again.';
    }

    const normalizedError = {
      success: false,
      message,
      status: status ?? 0,
      code: error?.code,
      retryAfterSeconds,
      details: error?.response?.data ?? undefined,
      response: error?.response,
    };

    return Promise.reject(normalizedError);
  }
);

export default api;
