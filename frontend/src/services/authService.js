import api from "../api/api";

/**
 * Auth Service
 * Central place for all public authentication API calls.
 */

/**
 * Request a password reset token for an email.
 *
 * POST /api/auth/forgot-password
 *
 * @param {string} email
 * @returns {Promise<Object>} { message }
 */
export const requestPasswordReset = async (email) => {
  const res = await api.post("/api/auth/forgot-password", { email });
  return res.data;
};

export const login = async (email, password) => {
  const res = await api.post("/api/auth/login", { email, password });
  return res.data;
};

/**
 * Reset a password using a token.
 *
 * POST /api/auth/reset-password
 *
 * @param {string} token
 * @param {string} newPassword
 * @returns {Promise<Object>} { message }
 */
export const resetPassword = async (token, newPassword) => {
  const res = await api.post("/api/auth/reset-password", { token, newPassword });
  return res.data;
};

/**
 * Verify a user email address with a single-use verification token.
 *
 * POST /api/auth/verify-email
 *
 * @param {string} token
 * @returns {Promise<Object>} { message, verified }
 */
export const verifyEmail = async (token) => {
  const res = await api.post("/api/auth/verify-email", { token });
  return res.data;
};

/**
 * Request a fresh verification email for an unverified account.
 *
 * POST /api/auth/resend-verification
 *
 * @param {string} email
 * @returns {Promise<Object>} { message }
 */
export const resendVerificationEmail = async (email) => {
  const res = await api.post("/api/auth/resend-verification", { email });
  return res.data;
};

/**
 * Request a 6-digit Mobile OTP for login/student registration.
 *
 * POST /api/auth/mobile/request-otp
 *
 * @param {string} phoneNumber
 * @returns {Promise<Object>} { message }
 */
export const requestMobileOtp = async (phoneNumber) => {
  const res = await api.post("/api/auth/mobile/request-otp", { phoneNumber });
  return res.data;
};

/**
 * Verify a 6-digit Mobile OTP and receive a JWT.
 *
 * POST /api/auth/mobile/verify-otp
 *
 * @param {string} phoneNumber
 * @param {string} otp
 * @returns {Promise<Object>} { token, role, message }
 */
export const verifyMobileOtp = async (phoneNumber, otp) => {
  const res = await api.post("/api/auth/mobile/verify-otp", { phoneNumber, otp });
  return res.data;
};

/**
 * Submit mandatory mobile number for an authenticated user completing Google onboarding.
 *
 * POST /api/auth/onboarding/mobile
 */
export const completePhoneOnboarding = async (phoneNumber) => {
  const onboardingToken = localStorage.getItem("onboardingToken");
  const res = await api.post(
    "/api/auth/onboarding/mobile",
    { phoneNumber },
    { headers: { Authorization: `Bearer ${onboardingToken || ""}` } }
  );
  return res.data;
};

export const verifyPhoneOnboardingOtp = async (phoneNumber, otp) => {
  const onboardingToken = localStorage.getItem("onboardingToken");
  const res = await api.post(
    "/api/auth/onboarding/mobile/verify-otp",
    { phoneNumber, otp },
    { headers: { Authorization: `Bearer ${onboardingToken || ""}` } }
  );
  return res.data;
};

/**
 * Fetch current authenticated user's mobile verification and onboarding status.
 *
 * GET /api/auth/account/phone-status
 */
export const getAccountPhoneStatus = async () => {
  const res = await api.get("/api/auth/account/phone-status");
  return res.data;
};

/**
 * Request an OTP to verify and link a mobile number on the signed-in account.
 *
 * POST /api/auth/account/phone/request-otp
 */
export const requestAccountPhoneOtp = async (phoneNumber) => {
  const res = await api.post("/api/auth/account/phone/request-otp", { phoneNumber });
  return res.data;
};

/**
 * Verify a phone-linking OTP and bind the number to the signed-in account.
 *
 * POST /api/auth/account/phone/verify-otp
 */
export const verifyAccountPhoneOtp = async (phoneNumber, otp) => {
  const res = await api.post("/api/auth/account/phone/verify-otp", { phoneNumber, otp });
  return res.data;
};

const authService = {
  login,
  requestPasswordReset,
  resetPassword,
  verifyEmail,
  resendVerificationEmail,
  requestMobileOtp,
  verifyMobileOtp,
  completePhoneOnboarding,
  verifyPhoneOnboardingOtp,
  getAccountPhoneStatus,
  requestAccountPhoneOtp,
  verifyAccountPhoneOtp,
};

export default authService;
