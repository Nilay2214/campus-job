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

const authService = {
  requestPasswordReset,
  resetPassword,
  verifyEmail,
  resendVerificationEmail,
};

export default authService;
