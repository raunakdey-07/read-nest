import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests (real browser). They run in DEMO MODE, so they need no backend
 * and never touch your real data. Each test name starts with its ID from the test-case sheet.
 *
 *   npx playwright install chromium     (once)
 *   npm run test:e2e                    (all)
 *   npx playwright test -g "TC-BKG-005" (one test)
 *   npx playwright test --ui            (pick and run tests one by one in a window)
 *
 * The dev servers (npm run dev, plus the owner/admin/student apps) are started automatically if they are not already running.
 */
const external = process.env.E2E_BASE_URL;

export default defineConfig({
  testDir: './e2e',
  // keep Playwright's own files in a subfolder: it empties this folder on every run,
  // and the unit-test results (now in unit-results/, a folder Playwright never clears) must survive for the report
  outputDir: './test-results/e2e-output',
  timeout: 30_000,
  fullyParallel: true,
  // one automatic retry: the first run of the dev servers compiles pages on demand and can be slow;
  // a test that passes on the retry shows as passed (Playwright's own report marks it "flaky")
  retries: process.env.CI ? 2 : 1,
  expect: { timeout: 10_000 },
  reporter: [
    ['list'],
    ['html', { open: 'never', outputFolder: 'test-results/e2e-report' }],
    ['json', { outputFile: 'test-results/e2e-results.json' }],
    ['junit', { outputFile: 'test-results/e2e-results.xml' }],
  ],
  use: {
    baseURL: external ?? 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'phone', use: { ...devices['Pixel 7'] } },
  ],
  // the all-in-one app (5173) for most tests, plus the separate role apps for 07-role-apps.spec.ts
  webServer: external
    ? undefined
    : [
        { command: 'npm run dev', url: 'http://localhost:5173', reuseExistingServer: true, timeout: 120_000 },
        { command: 'npm run dev:owner', url: 'http://localhost:5174', reuseExistingServer: true, timeout: 120_000 },
        { command: 'npm run dev:admin', url: 'http://localhost:5175', reuseExistingServer: true, timeout: 120_000 },
        { command: 'npx vite --mode student --port 5176', url: 'http://localhost:5176', reuseExistingServer: true, timeout: 120_000 },
      ],
});
