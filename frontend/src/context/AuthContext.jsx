import React, { createContext, useContext, useState, useEffect, useCallback, useMemo } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { toast } from 'react-toastify';

const AuthContext = createContext(null);

const SESSION_EXPIRED_MESSAGE =
  'Your session has expired or is no longer valid. Please sign in again.';

const isTokenStructurallyValid = (rawToken) => {
  if (!rawToken || typeof rawToken !== 'string') return false;
  const parts = rawToken.split('.');
  if (parts.length !== 3) return false;
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const payload = JSON.parse(atob(padded));
    if (typeof payload?.exp === 'number' && payload.exp * 1000 <= Date.now()) {
      return false;
    }
    return Boolean(payload?.sub);
  } catch {
    return false;
  }
};

const clearStoredAuth = () => {
  try {
    localStorage.removeItem('token');
    localStorage.removeItem('role');
    localStorage.removeItem('user');
    localStorage.removeItem('onboardingToken');
  } catch {
    // storage unavailable
  }
};

export const AuthProvider = ({ children }) => {
  const navigate = useNavigate();
  const location = useLocation();

  const [token, setToken] = useState(() => {
    try {
      const savedToken = localStorage.getItem('token');
      if (savedToken && isTokenStructurallyValid(savedToken)) {
        return savedToken;
      }
      if (savedToken) {
        clearStoredAuth();
      }
      return null;
    } catch {
      return null;
    }
  });

  const [role, setRole] = useState(() => {
    try {
      const savedToken = localStorage.getItem('token');
      if (!savedToken || !isTokenStructurallyValid(savedToken)) {
        return null;
      }
      return localStorage.getItem('role') || null;
    } catch {
      return null;
    }
  });

  const [user, setUser] = useState(() => {
    try {
      const savedToken = localStorage.getItem('token');
      if (!savedToken || !isTokenStructurallyValid(savedToken)) {
        return null;
      }
      const savedUser = localStorage.getItem('user');
      return savedUser ? JSON.parse(savedUser) : null;
    } catch {
      return null;
    }
  });

  const login = useCallback((newToken, newRole, newUser = null) => {
    if (!newToken || !newRole) {
      return;
    }
    try {
      localStorage.setItem('token', newToken);
      localStorage.setItem('role', newRole);
      if (newUser) {
        localStorage.setItem('user', JSON.stringify(newUser));
      } else {
        localStorage.setItem('user', JSON.stringify({ role: newRole }));
      }
    } catch {
      // storage unavailable
    }
    setToken(newToken);
    setRole(newRole);
    setUser(newUser || { role: newRole });
  }, []);

  const logout = useCallback(() => {
    clearStoredAuth();
    setToken(null);
    setRole(null);
    setUser(null);
  }, []);

  const updateUser = useCallback((patch) => {
    setUser((prev) => {
      const next = { ...(prev || {}), ...(patch || {}) };
      try {
        localStorage.setItem('user', JSON.stringify(next));
      } catch {
        // storage unavailable
      }
      return next;
    });
  }, []);

  useEffect(() => {
    const handleUnauthorized = (event) => {
      logout();
      const message = event?.detail?.message || SESSION_EXPIRED_MESSAGE;
      toast.info(message, { toastId: 'session-expired' });
      if (location.pathname !== '/login') {
        navigate('/login', { replace: true });
      }
    };

    const handleOnboardingRequired = () => {
      updateUser({ requiresPhoneOnboarding: true });
      if (location.pathname !== '/onboarding/mobile') {
        navigate('/onboarding/mobile', { replace: true });
      }
    };

    const handleStorageChange = (e) => {
      if (e.key === 'token' || e.key === 'role' || e.key === 'user') {
        const storedToken = localStorage.getItem('token');
        if (!storedToken || !isTokenStructurallyValid(storedToken)) {
          setToken(null);
          setRole(null);
          setUser(null);
          return;
        }
        const storedRole = localStorage.getItem('role');
        const storedUser = localStorage.getItem('user');
        setToken(storedToken);
        setRole(storedRole);
        try {
          setUser(storedUser ? JSON.parse(storedUser) : null);
        } catch {
          setUser(null);
        }
      }
    };

    window.addEventListener('auth:unauthorized', handleUnauthorized);
    window.addEventListener('auth:onboarding-required', handleOnboardingRequired);
    window.addEventListener('storage', handleStorageChange);

    return () => {
      window.removeEventListener('auth:unauthorized', handleUnauthorized);
      window.removeEventListener('auth:onboarding-required', handleOnboardingRequired);
      window.removeEventListener('storage', handleStorageChange);
    };
  }, [logout, updateUser, navigate, location.pathname]);

  const value = useMemo(
    () => ({
      token,
      role,
      user,
      isAuthenticated: Boolean(token),
      login,
      logout,
      updateUser,
    }),
    [token, role, user, login, logout, updateUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};

export default AuthContext;
