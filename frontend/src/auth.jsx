import { createContext, useContext, useState } from 'react';
import { api, storeAuth, clearAuth, getStoredUser } from './api.js';

const AuthContext = createContext(null);

export function roleHome(role) {
  if (role === 'ADMIN') return '/admin/dashboard';
  if (role === 'AGENT') return '/agent/dashboard';
  return '/chat';
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(getStoredUser());

  const login = async (email, password) => {
    const data = await api.post('/api/auth/login', { email, password });
    storeAuth(data.token, data.user);
    setUser(data.user);
    return data.user;
  };

  const logout = () => {
    clearAuth();
    setUser(null);
  };

  return <AuthContext.Provider value={{ user, login, logout }}>{children}</AuthContext.Provider>;
}

export const useAuth = () => useContext(AuthContext);
