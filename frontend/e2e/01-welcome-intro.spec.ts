import { expect, test } from '@playwright/test';
import { asGuest, expectNoSideScroll } from './helpers';

test.describe('Intro tour & welcome screen (INT)', () => {
  test('TC-INT-001 · Intro shows automatically on the first visit', async ({ page }) => {
    await asGuest(page, '/welcome', { intro: true });
    await expect(page.locator('.tl-pct')).toBeVisible();                 // loader with % counter
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7', { timeout: 6000 });
  });

  test('TC-INT-002 · Loader can be skipped with a tap', async ({ page }) => {
    await asGuest(page, '/welcome', { intro: true });
    await page.locator('.tl').click();
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7');
  });

  test('TC-INT-003 · Next goes through all 7 slides; last button says Let\'s begin', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('button', { name: /Watch the intro again/ }).click();
    await page.locator('.tl').click();
    for (let i = 1; i <= 6; i++) {
      await expect(page.locator('.tour-top .cnt')).toHaveText(`${i} / 7`);
      await expect(page.locator('.tchip')).toHaveCount(3);
      await page.locator('.tour-btns .next').click();
    }
    await expect(page.locator('.tour-top .cnt')).toHaveText('7 / 7');
    await expect(page.locator('.tour-btns .next')).toContainText("Let's begin");
  });

  test('TC-INT-004 · Back is disabled on slide 1 and works later', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('button', { name: /Watch the intro again/ }).click();
    await page.locator('.tl').click();
    await expect(page.locator('.tour-btns .back')).toBeDisabled();
    await page.locator('.tour-btns .next').click();
    await page.locator('.tour-btns .back').click();
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7');
  });

  test('TC-INT-005 · Clicking a dot opens that slide', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('button', { name: /Watch the intro again/ }).click();
    await page.locator('.tl').click();
    await page.getByRole('button', { name: 'Slide 5' }).click();
    await expect(page.locator('.tour-top .cnt')).toHaveText('5 / 7');
    await expect(page.locator('.tdots button.on')).toHaveCount(1);
  });

  test('TC-INT-006 · Skip closes the intro and it does not come back', async ({ page }) => {
    await asGuest(page, '/welcome', { intro: true });
    await page.locator('.tl').click();
    await page.getByRole('button', { name: 'Skip' }).click();
    await expect(page.getByRole('heading', { name: /Your seat/ })).toBeVisible();
    expect(await page.evaluate(() => localStorage.getItem('rn_onb'))).toBe('1');
  });

  test('TC-INT-007 · Let\'s begin finishes the intro', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('button', { name: /Watch the intro again/ }).click();
    await page.locator('.tl').click();
    await page.getByRole('button', { name: 'Slide 7' }).click();
    await page.locator('.tour-btns .next').click();
    await expect(page.locator('.glass-frame')).toBeVisible();
  });

  test('TC-INT-008 · Arrow keys and Esc control the tour', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('button', { name: /Watch the intro again/ }).click();
    await page.locator('.tl').click();
    await page.keyboard.press('ArrowRight');
    await expect(page.locator('.tour-top .cnt')).toHaveText('2 / 7');
    await page.keyboard.press('ArrowLeft');
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7');
    await page.keyboard.press('Escape');
    await expect(page.locator('.glass-frame')).toBeVisible();
  });

  test('TC-INT-010 · Watch the intro again from the welcome screen', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.locator('.gf-links').getByRole('button', { name: 'Intro' }).click();
    await expect(page.locator('.tl, .tour').first()).toBeVisible();
  });

  test('TC-INT-014 · Welcome screen layout', async ({ page }) => {
    await asGuest(page, '/welcome');
    await expect(page.getByRole('heading', { name: /Your seat/ })).toBeVisible();
    for (const t of ['Student', 'Owner', 'Admin']) await expect(page.getByRole('tab', { name: t })).toBeVisible();
    await expect(page.getByText('New here? Try the demo')).toBeVisible();
    await expectNoSideScroll(page);
  });

  test('TC-INT-015 · Role tabs change the login button', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('tab', { name: 'Owner' }).click();
    await expect(page.getByRole('link', { name: /Log in as owner/ })).toBeVisible();
    await page.getByRole('tab', { name: 'Admin' }).click();
    await expect(page.getByRole('link', { name: /Log in as admin/ })).toBeVisible();
  });

  test('TC-INT-016 · Log in button opens the right login page', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('tab', { name: 'Owner' }).click();
    await page.getByRole('link', { name: /Log in as owner/ }).click();
    await expect(page).toHaveURL(/\/login\/librarian/);
  });

  test('TC-INT-017 · Create account opens the right register page', async ({ page }) => {
    await asGuest(page, '/welcome');
    await page.getByRole('tab', { name: 'Admin' }).click();
    await page.getByRole('link', { name: 'Create account' }).click();
    await expect(page).toHaveURL(/\/register\/admin/);
  });
});
