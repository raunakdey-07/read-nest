/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** student | owner | admin, or empty for the all-in-one app (see appRole.ts) */
  readonly VITE_APP_ROLE?: string;
  /** Web addresses of the three apps once deployed, e.g. https://readnest-owner.onrender.com */
  readonly VITE_STUDENT_URL?: string;
  readonly VITE_OWNER_URL?: string;
  readonly VITE_ADMIN_URL?: string;
}
