import { expect, test, type Page } from '@playwright/test';
import { asGuest } from './helpers';

/**
 * Separate apps per role. Playwright starts them next to the all-in-one app (see playwright.config.ts):
 *   student app  http://localhost:5176  (5173 on a normal day; 5173 is taken by the all-in-one app during tests)
 *   owner app    http://localhost:5174
 *   admin app    http://localhost:5175
 * Like the other browser tests they run in demo mode or as a guest, so no backend is needed.
 */
const STUDENT = process.env.E2E_STUDENT_URL ?? 'http://localhost:5176';
const OWNER = process.env.E2E_OWNER_URL ?? 'http://localhost:5174';
const ADMIN = process.env.E2E_ADMIN_URL ?? 'http://localhost:5175';

async function loggedInAs(page: Page, role: string, url: string) {
  await page.addInitScript(([r]) => {
    if (sessionStorage.getItem('rn_e2e_ready')) return;
    sessionStorage.setItem('rn_e2e_ready', '1');
    sessionStorage.setItem('rn_demo_role', r);
    sessionStorage.setItem('rn_demo_token', 'demo-' + r.toLowerCase());
    localStorage.setItem('rn_onb', '1');
  }, [role]);
  await page.goto(url);
}

test.describe('Separate apps per role (PORT)', () => {
  test('TC-PORT-009 · Owner app: welcome shows only the owner option and a link to the student app', async ({ page }) => {
    await asGuest(page, OWNER + '/welcome');
    await expect(page.getByRole('link', { name: /Log in as owner/ })).toBeVisible();
    await expect(page.getByRole('tab')).toHaveCount(0);   // no Student / Owner / Admin switch
    await expect(page.getByText(/Log in as (student|admin)/)).toHaveCount(0);
    const other = page.getByRole('link', { name: /Open the student app/ });
    await expect(other).toHaveAttribute('href', /^https?:\/\//);
    await expect(page).toHaveTitle('ReadNest for Library Owners');
  });

  test('TC-PORT-010 · Owner app has no student or admin pages', async ({ page }) => {
    await asGuest(page, OWNER + '/c/wallet');
    await expect(page).toHaveURL(/\/welcome$/);
    await page.goto(OWNER + '/a/approvals');
    await expect(page).toHaveURL(/\/welcome$/);
  });

  test('TC-PORT-011 · Owner app: student and admin login addresses open the owner login', async ({ page }) => {
    await asGuest(page, OWNER + '/login/admin');
    await expect(page).toHaveURL(/\/login\/librarian$/);
    await page.goto(OWNER + '/login/consumer');
    await expect(page).toHaveURL(/\/login\/librarian$/);
    await expect(page.getByRole('button', { name: 'Student', exact: true })).toHaveCount(0);
    await page.goto(OWNER + '/register/admin');
    await expect(page).toHaveURL(/\/register\/librarian$/);
  });

  test('TC-PORT-012 · Owner app: the demo offers only the owner role and opens owner screens', async ({ page }) => {
    await asGuest(page, OWNER + '/demo');
    await expect(page.getByRole('button', { name: /Start as owner|Start as library owner/i })).toBeVisible();
    await expect(page.getByRole('button', { name: /Start as student/i })).toHaveCount(0);
    await page.getByRole('button', { name: /Start as owner|Start as library owner/i }).click();
    await expect(page).toHaveURL(/\/o(\/)?$/);
    await expect(page.getByText('DEMO', { exact: true })).toBeVisible();
  });

  test('TC-PORT-013 · Admin app: opens straight on the admin login, no student or owner pages', async ({ page }) => {
    await asGuest(page, ADMIN + '/');
    await expect(page).toHaveURL(/\/login\/admin$/);
    await expect(page).toHaveTitle('ReadNest Admin');
    await page.goto(ADMIN + '/o/kyc');
    await expect(page).toHaveURL(/\/login\/admin$/);
    await page.goto(ADMIN + '/register/consumer');
    await expect(page).toHaveURL(/\/register\/admin$/);
    await page.goto(ADMIN + '/demo');
    await expect(page.getByRole('button', { name: /Start as student|Start as owner/i })).toHaveCount(0);
    await page.getByRole('button', { name: /Start as admin/i }).click();
    await expect(page).toHaveURL(/\/a(\/)?$/);
  });

  test('TC-PORT-014 · Student app: only the student option, owner pages missing, link to the owner app', async ({ page }) => {
    await asGuest(page, STUDENT + '/welcome');
    await expect(page.getByRole('link', { name: /Log in as student/ })).toBeVisible();
    await expect(page.getByRole('tab')).toHaveCount(0);
    await expect(page.getByRole('link', { name: /Open the owner app/ })).toBeVisible();
    await expect(page.getByText(/admin/i)).toHaveCount(0);   // the student app does not advertise the admin app
    await page.goto(STUDENT + '/register/librarian');
    await expect(page).toHaveURL(/\/register\/consumer$/);
  });

  test('TC-PORT-015 · A student account in the owner app is sent to the student app', async ({ page }) => {
    await loggedInAs(page, 'CONSUMER', OWNER + '/');
    await expect(page.getByRole('heading', { name: /This is ReadNest for Library Owners/ })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Open the student app' })).toBeVisible();
    await page.getByRole('button', { name: 'Log out' }).click();
    await expect(page).toHaveURL(/\/welcome$/);
  });

  test('TC-PORT-016 · An owner account in the admin app cannot open admin pages', async ({ page }) => {
    await loggedInAs(page, 'LIBRARIAN', ADMIN + '/a');
    await expect(page.getByRole('heading', { name: /This is ReadNest Admin/ })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Open the library owner app' })).toBeVisible();
  });

  test('TC-PORT-021 · Owner app: leaving the demo goes back to the owner welcome screen', async ({ page }) => {
    await asGuest(page, OWNER + '/demo');
    await page.getByRole('button', { name: /Start as owner|Start as library owner/i }).click();
    await expect(page.getByText('DEMO', { exact: true })).toBeVisible();
    await page.goto(OWNER + '/demo');
    await page.getByRole('button', { name: 'Exit demo' }).click();
    await expect(page).toHaveURL(/\/welcome$/);
    await expect(page.getByRole('link', { name: /Log in as owner/ })).toBeVisible();
  });

  test('TC-PORT-022 · Admin app: sign-up asks for the admin invite code', async ({ page }) => {
    await asGuest(page, ADMIN + '/register/admin');
    await expect(page.getByText('Admin invite code')).toBeVisible();
    await expect(page.getByPlaceholder('Ask the platform owner for the code')).toBeVisible();
  });

  test('TC-PORT-023 · The privacy notice opens in every app', async ({ page }) => {
    for (const url of [STUDENT, OWNER, ADMIN]) {
      await asGuest(page, url + '/privacy');
      await expect(page).toHaveURL(/\/privacy$/);
      await expect(page.getByRole('heading').first()).toBeVisible();
    }
  });

  test('TC-PORT-024 · Owner app: an unknown address opens the owner welcome, not the student one', async ({ page }) => {
    await asGuest(page, OWNER + '/this-page-does-not-exist');
    await expect(page).toHaveURL(/\/welcome$/);
    await expect(page.getByRole('link', { name: /Log in as owner/ })).toBeVisible();
    await expect(page.getByText(/Log in as student/)).toHaveCount(0);
  });
});
