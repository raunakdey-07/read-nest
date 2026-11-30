/// <reference types="vitest" />
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

/**
 * One codebase, four apps (see src/appRole.ts):
 *   npm run dev           all roles in one app   http://localhost:5173   (used by the tests)
 *   npm run dev:student   students               http://localhost:5173
 *   npm run dev:owner     library owners         http://localhost:5174
 *   npm run dev:admin     admins                 http://localhost:5175
 *   npm run dev:apps      student + owner + admin together
 * Requests to /api/... are forwarded to Spring Boot: 8080 for students and owners,
 * 8082 (the admin port) for the admin app, so the browser never has CORS problems.
 */
const PORTS: Record<string, number> = { student: 5173, owner: 5174, admin: 5175 };

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const api = env.API_TARGET || 'http://localhost:8080';
  const adminApi = env.ADMIN_API_TARGET || 'http://localhost:8082';
  const role = PORTS[mode] ? mode : 'all';

  const proxy: Record<string, string> =
    role === 'admin'
      ? { '/api': adminApi }                                // the admin app talks only to the admin port
      : role === 'all'
        ? { '/api/admin': adminApi, '/api': api }           // all-in-one: admin calls still go to the admin port
        : { '/api': api };                                  // student and owner apps

  return {
    plugins: [react()],
    server: { port: PORTS[mode] ?? 5173, strictPort: role !== 'all', proxy },
    preview: { port: PORTS[mode] ?? 4173, proxy },
    build: { outDir: role === 'all' ? 'dist' : `dist/${role}`, emptyOutDir: true },
    // unit tests (npm test) live next to the code in src/; browser tests in e2e/ run with Playwright
    test: {
      include: ['src/**/*.test.ts'],
      // results are also saved for the test report (npm run test:report)
      reporters: ['default', 'junit'],
      outputFile: { junit: 'unit-results/unit-results.xml' },   // own folder: Playwright clears test-results
    },
  };
});
