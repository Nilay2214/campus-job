import { initializeApp, getApps, getApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider } from 'firebase/auth';

const PLACEHOLDER_MARKERS = [
  'demo-api-key',
  'demo.firebaseapp.com',
  'demo-project',
  'demo.appspot.com',
  'your-firebase-',
  'your-project',
  'your-messaging-sender-id',
  'placeholder',
];

const readEnv = (value) => (typeof value === 'string' ? value.trim() : '');

const isPlaceholder = (value) => {
  if (!value) return true;
  const lower = value.toLowerCase();
  return PLACEHOLDER_MARKERS.some((marker) => lower.includes(marker));
};

const rawConfig = {
  apiKey: readEnv(import.meta.env.VITE_FIREBASE_API_KEY),
  authDomain: readEnv(import.meta.env.VITE_FIREBASE_AUTH_DOMAIN),
  projectId:
    readEnv(import.meta.env.VITE_FIREBASE_PROJECT_ID) ||
    (readEnv(import.meta.env.VITE_FIREBASE_AUTH_DOMAIN) &&
    !isPlaceholder(readEnv(import.meta.env.VITE_FIREBASE_AUTH_DOMAIN))
      ? readEnv(import.meta.env.VITE_FIREBASE_AUTH_DOMAIN).split('.')[0]
      : ''),
  storageBucket: readEnv(import.meta.env.VITE_FIREBASE_STORAGE_BUCKET),
  messagingSenderId: readEnv(import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID),
  appId: readEnv(import.meta.env.VITE_FIREBASE_APP_ID),
};

const REQUIRED_ENV_MAP = [
  ['VITE_FIREBASE_API_KEY', rawConfig.apiKey],
  ['VITE_FIREBASE_AUTH_DOMAIN', rawConfig.authDomain],
  ['VITE_FIREBASE_PROJECT_ID', rawConfig.projectId],
  ['VITE_FIREBASE_STORAGE_BUCKET', rawConfig.storageBucket],
  ['VITE_FIREBASE_MESSAGING_SENDER_ID', rawConfig.messagingSenderId],
  ['VITE_FIREBASE_APP_ID', rawConfig.appId],
];

const missingKeys = REQUIRED_ENV_MAP.filter(([, val]) => isPlaceholder(val)).map(([key]) => key);

export const isFirebaseConfigured = missingKeys.length === 0;

if (!isFirebaseConfigured && import.meta.env.PROD) {
  console.error(
    `[CampusJobs] Missing or placeholder Firebase configuration for: ${missingKeys.join(', ')}. Google Sign-In is disabled.`
  );
}

// Never fall back to hardcoded demo credentials; only initialize Firebase when real config is supplied.
const app = isFirebaseConfigured
  ? getApps().length > 0
    ? getApp()
    : initializeApp(rawConfig)
  : null;

export const firebaseAuth = app ? getAuth(app) : null;
export const googleProvider = app ? new GoogleAuthProvider() : null;

export default app;
