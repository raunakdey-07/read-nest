import type { Role } from './types';

/**
 * Which app this build is. One codebase, four ways to run it:
 *   all      every role in one app (npm run dev, port 5173; used by the tests)
 *   student  students only        (npm run dev:student, port 5173)
 *   owner    library owners only  (npm run dev:owner,   port 5174)
 *   admin    admins only          (npm run dev:admin,   port 5175; its API calls go to the admin port 8082)
 * Chosen by VITE_APP_ROLE in .env.student / .env.owner / .env.admin (vite --mode student ...).
 * In the cloud each one is its own web address (see DEPLOY.md).
 */
export type AppKind = 'all' | 'student' | 'owner' | 'admin';

export function parseApp(raw: string | undefined): AppKind {
  const v = (raw ?? '').trim().toLowerCase();
  return v === 'student' || v === 'owner' || v === 'admin' ? v : 'all';
}

export const APP: AppKind = parseApp(import.meta.env.VITE_APP_ROLE);

const ROLE_OF: Record<Exclude<AppKind, 'all'>, Role> = { student: 'CONSUMER', owner: 'LIBRARIAN', admin: 'ADMIN' };
export const SLUG_OF: Record<Role, string> = { CONSUMER: 'consumer', LIBRARIAN: 'librarian', ADMIN: 'admin' };

/** The roles this app serves, in the order they are shown. */
export function appRoles(app: AppKind = APP): Role[] {
  return app === 'all' ? ['CONSUMER', 'LIBRARIAN', 'ADMIN'] : [ROLE_OF[app]];
}

export function servesRole(role: Role, app: AppKind = APP): boolean {
  return appRoles(app).includes(role);
}

/** The app for a role, e.g. LIBRARIAN -> owner. */
export function appFor(role: Role): Exclude<AppKind, 'all'> {
  return role === 'CONSUMER' ? 'student' : role === 'LIBRARIAN' ? 'owner' : 'admin';
}

const DEFAULT_URL: Record<Exclude<AppKind, 'all'>, string> = {
  student: 'http://localhost:5173',
  owner: 'http://localhost:5174',
  admin: 'http://localhost:5175',
};

/** Web address of the app for a role. Set VITE_STUDENT_URL / VITE_OWNER_URL / VITE_ADMIN_URL when you deploy. */
export function appUrl(role: Role, env: Record<string, string | undefined> = import.meta.env): string {
  const app = appFor(role);
  const key = app === 'student' ? 'VITE_STUDENT_URL' : app === 'owner' ? 'VITE_OWNER_URL' : 'VITE_ADMIN_URL';
  return (env[key] || DEFAULT_URL[app]).replace(/\/+$/, '');
}

export const APP_TITLE: Record<AppKind, string> = {
  all: 'ReadNest',
  student: 'ReadNest',
  owner: 'ReadNest for Library Owners',
  admin: 'ReadNest Admin',
};
