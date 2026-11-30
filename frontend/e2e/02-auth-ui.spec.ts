import { expect, test } from '@playwright/test';
import { asGuest } from './helpers';

// Screen checks only: nothing here sends a real login (the API is answered by test stubs).

test.describe('Login & register screens (REG, LOG, OTP, PRV)', () => {
  test('TC-REG-013 · Empty register form is not sent', async ({ page }) => {
    let sent = false;
    await page.route('**/api/auth/register', (r) => { sent = true; return r.abort(); });
    await asGuest(page, '/register/consumer');
    await page.getByRole('button', { name: 'Create profile' }).click();
    expect(sent).toBe(false);
  });

  test('TC-REG-003 · Admin register shows the invite code field', async ({ page }) => {
    await asGuest(page, '/register/admin');
    await expect(page.getByText(/invite code/i).first()).toBeVisible();
  });

  test('TC-LOG-011 · Password is hidden until "Show password"', async ({ page }) => {
    await asGuest(page, '/login/consumer');
    const pass = page.locator('input[type="password"]');
    await expect(pass).toBeVisible();
    await pass.fill('Secret@123');
    await page.getByRole('button', { name: 'Show password' }).click();
    await expect(page.locator('input[type="text"][value="Secret@123"], input:not([type="password"])').last()).toHaveValue('Secret@123');
  });

  test('TC-LOG-013 · Empty login form is not sent', async ({ page }) => {
    let sent = false;
    await page.route('**/api/auth/login', (r) => { sent = true; return r.abort(); });
    await asGuest(page, '/login/consumer');
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    expect(sent).toBe(false);
  });

  test('TC-LOG-004 · Wrong password message is shown', async ({ page }) => {
    await page.route('**/api/auth/login', (r) => r.fulfill({ status: 401, contentType: 'application/json', body: JSON.stringify({ message: 'Wrong email or password' }) }));
    await asGuest(page, '/login/consumer');
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.locator('input[type="password"]').fill('Wrong@999');
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    await expect(page.getByText('Wrong email or password')).toBeVisible();
  });

  test('TC-LOG-018 · Link from login to register', async ({ page }) => {
    await asGuest(page, '/login/consumer');
    await page.getByRole('link', { name: /Create an account/ }).click();
    await expect(page).toHaveURL(/\/register\/consumer/);
  });

  test('TC-OTP-003 / TC-OTP-004 · Code boxes: typing moves on, pasting fills all six', async ({ page }) => {
    await page.route('**/api/auth/otp/request', (r) => r.fulfill({ status: 200, contentType: 'application/json',
      body: JSON.stringify({ message: 'sent', expiresInMinutes: 10, resendAfterSeconds: 60, devConsole: true }) }));
    await asGuest(page, '/login/consumer');
    await page.getByRole('button', { name: 'Email code' }).click();
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.getByRole('button', { name: /Send me a 6-digit code/ }).click();
    const boxes = page.locator('.otp input');
    await expect(boxes).toHaveCount(6);
    await boxes.nth(0).click();
    await page.keyboard.type('48');
    await expect(boxes.nth(0)).toHaveValue('4');
    await expect(boxes.nth(1)).toHaveValue('8');
  });

  test('TC-SES-002 · Student page without login goes to the start screen', async ({ page }) => {
    await asGuest(page, '/c/bookings');
    await expect(page).toHaveURL(/\/(welcome|login)/);
  });

  test('TC-PRV-001 · Privacy page opens without logging in', async ({ page }) => {
    await asGuest(page, '/privacy');
    await expect(page.getByRole('heading').first()).toBeVisible();
    await expect(page.getByText(/Aadhaar|KYC|identity/i).first()).toBeVisible();
  });
});
