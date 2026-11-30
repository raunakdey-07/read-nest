import { expect, test } from '@playwright/test';
import { asDemo, asGuest, expectNoSideScroll } from './helpers';

test.describe('Demo mode (DEM)', () => {
  test('TC-DEM-001 · Demo tour has Student / Owner / Admin tabs', async ({ page }) => {
    await asGuest(page, '/demo');
    await expect(page.getByRole('heading', { name: /See what ReadNest can do/ })).toBeVisible();
    for (const t of ['Student', 'Library owner', 'Admin']) await expect(page.getByRole('button', { name: t, exact: true })).toBeVisible();
  });

  test('TC-DEM-002 · Start as student opens the app with the DEMO banner', async ({ page }) => {
    await asGuest(page, '/demo');
    await page.getByRole('button', { name: 'Start as student' }).click();
    await expect(page).toHaveURL(/\/c$/);
    await expect(page.getByText('DEMO', { exact: true })).toBeVisible();
  });

  test('TC-DEM-003 · Demo never calls the real backend', async ({ page }) => {
    const apiCalls: string[] = [];
    page.on('request', (r) => { if (/^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?\/api\//.test(r.url())) apiCalls.push(r.url()); });
    await asDemo(page, 'CONSUMER', '/c');
    await page.locator('.lc').first().click();
    await page.getByText('Select seats').first().click();
    await expect(page.getByRole('heading', { name: 'Choose your seat' })).toBeVisible();
    expect(apiCalls, 'no request reached /api').toEqual([]);
  });

  test('TC-DEM-007 · Switch role from the DEMO banner', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.locator('.demo-banner').getByRole('button', { name: 'Owner' }).click();
    await expect(page).toHaveURL(/\/o$/);
    await page.locator('.demo-banner').getByRole('button', { name: 'Admin' }).click();
    await expect(page).toHaveURL(/\/a$/);
  });

  test('TC-DEM-008 · Exit demo goes back to the welcome screen', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.locator('.demo-banner').getByRole('button', { name: 'Exit' }).click();
    await expect(page).toHaveURL(/\/welcome/);
    expect(await page.evaluate(() => sessionStorage.getItem('rn_demo_role'))).toBeNull();
  });

  test('TC-DEM-009 · Demo is only in its own tab', async ({ page, context }) => {
    await asDemo(page, 'CONSUMER', '/c');
    const other = await context.newPage();
    await other.goto('/welcome');
    await expect(other.getByText('DEMO', { exact: true })).toHaveCount(0);
  });
});

test.describe('Layout on a small phone (CMP, ACC)', () => {
  test.use({ viewport: { width: 360, height: 640 } });

  for (const [role, path] of [['CONSUMER', '/c'], ['CONSUMER', '/c/library/1/book'], ['LIBRARIAN', '/o'], ['ADMIN', '/a']] as const) {
    test(`TC-CMP-005 · No sideways scrolling at 360 px: ${path}`, async ({ page }) => {
      await asDemo(page, role, path);
      await page.waitForTimeout(500);
      await expectNoSideScroll(page);
    });
  }

  test('TC-ACC-001 · Keyboard: Tab reaches the login buttons with a visible focus', async ({ page }) => {
    await asGuest(page, '/welcome');
    await expect(page.getByRole('heading', { name: /Your seat/ })).toBeVisible();
    let reached = '';
    for (let i = 0; i < 15 && !/Log in as/.test(reached); i++) {
      await page.keyboard.press('Tab');
      reached = await page.evaluate(() => (document.activeElement as HTMLElement | null)?.innerText ?? '');
    }
    expect(reached, 'Tab reaches the login button').toMatch(/Log in as/);
    const outline = await page.evaluate(() => getComputedStyle(document.activeElement as Element).outlineStyle);
    expect(outline, 'focused element shows a focus ring').not.toBe('none');
  });

  test('TC-ACC-002 · Icon buttons have names for screen readers', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    const unnamed = await page.evaluate(() => [...document.querySelectorAll('button')]
      .filter((b) => b.offsetParent !== null && !(b.innerText.trim() || b.getAttribute('aria-label') || b.getAttribute('title')))
      .map((b) => b.outerHTML.slice(0, 80)));
    expect(unnamed, 'buttons without a name').toEqual([]);
  });
});
