import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import { authApi } from '../api/auth';
import { logoutOnServer, setOnUnauthorized, tokenStore } from '../api/client';
import type { Profile, RegisterRequest, Role } from '../types';

interface AuthState {
  user: Profile | null;
  ready: boolean; // false while we check a saved token on startup
  login: (role: Role, email: string, password: string) => Promise<Profile>;
  loginWithCode: (role: Role, email: string, code: string) => Promise<Profile>;
  register: (req: RegisterRequest) => Promise<Profile>;
  logout: () => void;
  setUser: (p: Profile) => void;
}

const AuthContext = createContext<AuthState | null>(null);

/** Wrap the app in this so every page can call useAuth() to know who is logged in. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Profile | null>(null);
  const [ready, setReady] = useState(false);

  const logout = useCallback(() => {
    void logoutOnServer();   // the "stay logged in" cookie stops working too
    tokenStore.remove();
    setUser(null);
  }, []);

  // On startup: if a token is saved, ask the server who we are
  useEffect(() => {
    setOnUnauthorized(logout);
    if (!tokenStore.get()) {
      setReady(true);
      return;
    }
    authApi
      .me()
      .then(setUser)
      .catch(() => tokenStore.remove())
      .finally(() => setReady(true));
  }, [logout]);

  const login = async (role: Role, email: string, password: string) => {
    const res = await authApi.login(role, email, password);
    tokenStore.set(res.token);
    setUser(res.user);
    return res.user;
  };

  const loginWithCode = async (role: Role, email: string, code: string) => {
    const res = await authApi.otpLogin(role, email, code);
    tokenStore.set(res.token);
    setUser(res.user);
    return res.user;
  };

  const register = async (req: RegisterRequest) => {
    const res = await authApi.register(req);
    tokenStore.set(res.token);
    setUser(res.user);
    return res.user;
  };

  return (
    <AuthContext.Provider value={{ user, ready, login, loginWithCode, register, logout, setUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}
