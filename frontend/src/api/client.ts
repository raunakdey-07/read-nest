import axios, { type InternalAxiosRequestConfig } from 'axios';

export const TOKEN_KEY = 'rn_token';
export const DEMO_KEY = 'rn_demo_role';

/** Demo mode lives only in this browser tab (sessionStorage), so it never touches your real login. */
export const isDemo = () => {
  try {
    return !!sessionStorage.getItem(DEMO_KEY);
  } catch {
    return false;
  }
};

/** Where the login token is kept: localStorage normally, sessionStorage in demo mode. */
export const tokenStore = {
  get: () => (isDemo() ? sessionStorage.getItem('rn_demo_token') : localStorage.getItem(TOKEN_KEY)),
  set: (t: string) => (isDemo() ? sessionStorage.setItem('rn_demo_token', t) : localStorage.setItem(TOKEN_KEY, t)),
  remove: () => (isDemo() ? sessionStorage.removeItem('rn_demo_token') : localStorage.removeItem(TOKEN_KEY)),
};

/** One axios instance for the whole app. Every request goes to /api (proxied to Spring Boot). */
export const api = axios.create({ baseURL: '/api' });

// Attach the login token to every request automatically
api.interceptors.request.use((config) => {
  const token = tokenStore.get();
  if (token) config.headers.set('Authorization', `Bearer ${token}`);
  return config;
});

// If the server says 401 (token expired / invalid), log the user out
let onUnauthorized: (() => void) | null = null;
export const setOnUnauthorized = (fn: () => void) => {
  onUnauthorized = fn;
};

/**
 * Login tokens are short-lived on the server (15 minutes). When one runs out, the app quietly asks
 * POST /api/auth/refresh for a new one; the browser sends the HttpOnly "stay logged in" cookie by itself.
 * Only one refresh runs at a time, also across open tabs (they share the saved token).
 */
let refreshing: Promise<string | null> | null = null;

export function refreshLogin(usedToken: string | null): Promise<string | null> {
  if (isDemo()) return Promise.resolve(null);
  if (!refreshing) {
    const run = async (): Promise<string | null> => {
      const now = tokenStore.get();
      if (now && now !== usedToken) return now;   // another tab already refreshed
      try {
        const r = await axios.post<{ token: string }>('/api/auth/refresh', null, { withCredentials: true });
        tokenStore.set(r.data.token);
        return r.data.token;
      } catch {
        return null;
      }
    };
    const locks = (navigator as Navigator & { locks?: { request: <T>(name: string, cb: () => Promise<T>) => Promise<T> } }).locks;
    refreshing = (locks ? locks.request('rn-refresh', run) : run()).finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
}

type RetryConfig = InternalAxiosRequestConfig & { _retried?: boolean };

api.interceptors.response.use(
  (res) => res,
  async (error) => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      const cfg = error.config as RetryConfig | undefined;
      const isAuthCall = String(cfg?.url ?? '').startsWith('/auth/');
      if (cfg && !cfg._retried && !isAuthCall && !isDemo()) {
        cfg._retried = true;
        const used = String(cfg.headers?.get?.('Authorization') ?? '').replace(/^Bearer /, '') || null;
        const token = await refreshLogin(used);
        if (token) {
          cfg.headers.set('Authorization', `Bearer ${token}`);
          return api(cfg);   // the same request again, now with the new token
        }
      }
      if (onUnauthorized && !isAuthCall) onUnauthorized();
    }
    return Promise.reject(error);
  },
);

/** Ends the login on the server too (the refresh cookie stops working). Never throws. */
export async function logoutOnServer(): Promise<void> {
  if (isDemo()) return;
  try {
    await axios.post('/api/auth/logout', null, { withCredentials: true });
  } catch {
    /* offline: the token is removed locally anyway */
  }
}

/** Turns any error into the message our Java GlobalExceptionHandler sent. */
export function errMsg(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const data = e.response?.data as { message?: string } | undefined;
    if (data?.message) return data.message;
    if (!e.response) return 'Cannot reach the server. Is the backend running?';
    return e.message;
  }
  return e instanceof Error ? e.message : String(e);
}
