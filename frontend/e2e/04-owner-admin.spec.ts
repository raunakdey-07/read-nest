import { expect, test } from '@playwright/test';
import { asDemo, dock, expectNoSideScroll } from './helpers';

test.describe('Owner app (OHM, SEA, OBK, DQR, ERN, OFR, CLS)', () => {
  test('TC-OHM-002 · Owner home with stats and quick links', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o');
    await expect(page.getByRole('heading', { name: 'Run your library' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Arriving today' })).toBeVisible();
    for (const q of ['Live seats', 'Check in', 'Desk QR', 'Pricing', 'Offers']) await expect(page.getByText(q, { exact: true }).first()).toBeVisible();
    await expectNoSideScroll(page);
  });

  test('TC-SEA-010 · Seat layout with zones and slot switch', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/seats');
    await expect(page.getByRole('heading', { name: 'Seat layout' })).toBeVisible();
    await page.getByRole('button', { name: 'Evening' }).click();
    await expect(page.getByRole('heading', { name: 'Silent hall' })).toBeVisible();
  });

  test('TC-OBK-001 · Bookings with check-in and mark paid buttons', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/bookings');
    await expect(page.getByRole('heading', { name: 'Bookings' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Mark paid' }).first()).toBeVisible();
  });

  test('TC-OBK-006 · Mark paid', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/bookings');
    await expect(page.getByRole('button', { name: 'Mark paid' }).first()).toBeVisible();
    const before = await page.getByRole('button', { name: 'Mark paid' }).count();
    await page.getByRole('button', { name: 'Mark paid' }).first().click();
    await expect(page.getByRole('button', { name: 'Mark paid' })).toHaveCount(before - 1);
  });

  test('TC-DQR-001 · Desk QR poster', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/checkin-qr');
    await expect(page.getByRole('heading', { name: 'Desk check-in QR' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Print poster' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'New code' })).toBeVisible();
  });

  test('TC-ERN-001 · Earnings page', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/earnings');
    await expect(page.getByRole('heading', { name: 'Weekly settlements' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Bank account' })).toBeVisible();
  });

  test('TC-OFR-001 · Offers page lists coupons and has New coupon', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/offers');
    await expect(page.getByRole('heading', { name: 'Your coupons' })).toBeVisible();
    await expect(page.getByRole('button', { name: '+ New coupon' })).toBeVisible();
  });

  test('TC-CLS-001 · Closed days page', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/closures');
    await expect(page.getByRole('heading', { name: 'Closed days' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Close this day' })).toBeVisible();
  });

  test('TC-UI-002 · Owner dock opens each tab', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o');
    for (const [label, url] of [['Seats', /\/o\/seats/], ['Bookings', /\/o\/bookings/], ['Earnings', /\/o\/earnings/], ['More', /\/o\/more/], ['Home', /\/o$/]] as const) {
      await dock(page, label).click();
      await expect(page).toHaveURL(url);
    }
  });
});

test.describe('Admin app (ADH, APR, USR, MNY, RSK, RPT)', () => {
  test('TC-ADH-001 · Platform overview', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a');
    await expect(page.getByRole('heading', { name: 'Platform overview' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Last 30 days' })).toBeVisible();
  });

  test('TC-APR-001 · Approvals list with status tabs', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/approvals');
    for (const t of ['Pending', 'Approved', 'Rejected', 'Suspended']) await expect(page.getByRole('button', { name: t, exact: true })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Approve' }).first()).toBeVisible();
  });

  test('TC-APR-005 · Approve the waiting library', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/approvals');
    const docsOk = page.getByRole('button', { name: 'Documents OK' }).first();
    if (await docsOk.isVisible()) await docsOk.click();
    await page.getByRole('button', { name: 'Approve' }).first().click();
    await expect(page.getByRole('button', { name: 'Suspend' }).first()).toBeVisible();   // approved libraries can be suspended
  });

  test('TC-USR-001 · Users list with role filter', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/users');
    await expect(page.getByRole('heading', { name: 'Users' })).toBeVisible();
    await page.getByRole('button', { name: 'Librarian', exact: true }).click();
    await expect(page.getByRole('button', { name: /Block|Unblock/ }).first()).toBeVisible();
  });

  test('TC-MNY-005 · Refunds and transactions', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/money');
    await expect(page.getByRole('button', { name: /Refunds/ })).toBeVisible();
    await page.getByRole('button', { name: 'Transactions' }).click();
    await page.getByRole('button', { name: 'Commission' }).click();
  });

  test('TC-RSK-007 · Mark an alert handled', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/risk');
    await expect(page.getByRole('button', { name: 'Mark handled' }).first()).toBeVisible();
    await page.getByRole('button', { name: 'Mark handled' }).first().click();
    const note = page.locator('textarea, input[type="text"]').last();
    if (await note.isVisible()) {
      await note.fill('Called the owner');
      await page.getByRole('button', { name: /Save|Done|Mark/ }).last().click();
    }
    await expect(page.getByText(/handled|Actioned|Called the owner/i).first()).toBeVisible();
  });

  test('TC-RPT-001 · Reports section is listed', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/more');
    await expect(page.getByRole('heading', { name: /Reports/ })).toBeVisible();
  });
});
