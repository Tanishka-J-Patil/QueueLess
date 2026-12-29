import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import api, { clearAuth, getStoredToken, getStoredUser, setUnauthorizedHandler, storeAuth } from '../services/api.js';

const AuthContext = createContext(null);

export function roleHome(role) {
  switch (role) {
    case 'PATIENT': return '/patient';
    case 'RECEPTIONIST': return '/receptionist';
    case 'DOCTOR': return '/doctor';
    case 'ADMIN': return '/admin';
    default: return '/';
  }
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(getStoredToken);
  const [user, setUser] = useState(getStoredUser);
  const [loading, setLoading] = useState(Boolean(getStoredToken()));

  const logout = useCallback(() => {
    clearAuth();
    setToken(null);
    setUser(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setToken(null);
      setUser(null);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  useEffect(() => {
    if (!token) {
      setLoading(false);
      return;
    }
    let active = true;
    api.get('/api/auth/me')
      .then((res) => {
        if (!active) return;
        setUser(res.data);
        storeAuth(token, res.data);
      })
      .catch(() => {
        if (!active) return;
        logout();
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [token, logout]);

  const login = useCallback(async (email, password) => {
    const res = await api.post('/api/auth/login', { email, password });
    storeAuth(res.data.token, res.data.user);
    setToken(res.data.token);
    setUser(res.data.user);
    return res.data.user;
  }, []);

  const register = useCallback(async (payload) => {
    const res = await api.post('/api/auth/register', payload);
    storeAuth(res.data.token, res.data.user);
    setToken(res.data.token);
    setUser(res.data.user);
    return res.data.user;
  }, []);

  return (
    <AuthContext.Provider value={{ token, user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
