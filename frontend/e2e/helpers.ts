import { expect, type Page } from '@playwright/test';

export type Role = 'CONSUMER' | 'LIBRARIAN' | 'ADMIN';

/**
 * Open a page in DEMO MODE as a role. Demo mode runs a fake server inside the browser tab:
 * no backend is needed and nothing reaches your real database.
 */
export async function asDemo(page: Page, role: Role, path: string) {
  await page.addInitScript(([r]) => {
    if (sessionStorage.getItem('rn_e2e_ready')) return;   // only on the first page load of the test
    sessionStorage.setItem('rn_e2e_ready', '1');
    sessionStorage.setItem('rn_demo_role', r);
    sessionStorage.setItem('rn_demo_token', 'demo-' + r.toLowerCase());
    localStorage.setItem('rn_onb', '1');   // intro already seen
  }, [role]);
  await page.goto(path);
  await expect(page.getByText('DEMO', { exact: true })).toBeVisible();
}

/** Open a page as a visitor who is not logged in. intro: true = first visit (intro not seen yet). */
export async function asGuest(page: Page, path: string, opts: { intro?: boolean } = {}) {
  await page.addInitScript(([showIntro]) => {
    if (sessionStorage.getItem('rn_e2e_ready')) return;   // only on the first page load of the test
    sessionStorage.setItem('rn_e2e_ready', '1');
    if (showIntro) localStorage.removeItem('rn_onb');
    else localStorage.setItem('rn_onb', '1');
  }, [!!opts.intro]);
  await page.goto(path);
}

/** Bottom dock link by its label. */
export function dock(page: Page, label: string) {
  return page.locator('nav').getByRole('link', { name: label, exact: true });
}

/** The page must not scroll sideways (phone layout check). */
export async function expectNoSideScroll(page: Page) {
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
  expect(overflow, 'page is wider than the screen').toBeLessThanOrEqual(1);
}
