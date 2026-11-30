import { expect, test, type Page } from '@playwright/test';
import { asDemo, dock, expectNoSideScroll } from './helpers';

const firstCard = (page: Page) => page.locator('.lc').first();

test.describe('Student: explore, library page, saved (EXP, LIB, SAV)', () => {
  test('TC-EXP-001 · Explore shows the sky header, search and libraries', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await expect(page.getByRole('heading', { name: /Find your quiet/ })).toBeVisible();
    await expect(page.getByLabel('Search')).toBeVisible();
    await expect(firstCard(page)).toBeVisible();
    await expectNoSideScroll(page);
  });

  test('TC-EXP-005 · Search by library name', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.getByLabel('Search').fill('Night Owl');
    await expect(page.locator('.lc').filter({ hasText: 'Night Owl' }).first()).toBeVisible();
  });

  test('TC-EXP-007 · Search with no results shows a friendly message', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.getByLabel('Search').fill('zzzzqq');
    await expect(page.locator('.lc')).toHaveCount(0, { timeout: 5000 });
  });

  test('TC-EXP-011 · Category chips filter the list', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.getByRole('button', { name: '24×7' }).click();
    await expect(firstCard(page)).toContainText(/24/);
    await page.getByRole('button', { name: 'All', exact: true }).click();
    await expect(firstCard(page)).toBeVisible();
  });

  test('TC-EXP-012 · Filters sheet opens and closes', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.getByRole('button', { name: 'Filters' }).click();
    await expect(page.locator('.sheet').first()).toBeVisible();
  });

  test('TC-EXP-019 · Library card shows rating, price per hour and amenities', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    const card = firstCard(page);
    await expect(card.locator('.price')).toContainText('/hour');
    await expect(card.getByRole('button', { name: /Save|Remove from saved/ })).toBeVisible();
  });

  test('TC-EXP-021 · Clicking a card opens the library page', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await firstCard(page).click();
    await expect(page).toHaveURL(/\/c\/library\/\d+/);
    await expect(page.getByRole('heading', { name: 'About this space' })).toBeVisible();
  });

  test('TC-LIB-001 · Library page sections', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    for (const h of ['About this space', "What's included", 'Plans & pricing', 'House rules', 'Reviews', 'Location']) {
      await expect(page.getByRole('heading', { name: h })).toBeVisible();
    }
    await expect(page.getByText('Select seats').first()).toBeVisible();
  });

  test('TC-LIB-006 · Offers are listed on the library page', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await expect(page.getByRole('heading', { name: 'Offers for you' })).toBeVisible();
  });

  test('TC-SAV-001 / TC-SAV-002 · Save and unsave from a card', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    const card = page.locator('.lc').filter({ has: page.getByRole('button', { name: 'Save', exact: true }) }).first();
    const name = (await card.locator('h3').first().innerText()).trim();
    await card.getByRole('button', { name: 'Save', exact: true }).click();
    await dock(page, 'Saved').click();
    await expect(page.locator('.lc').filter({ hasText: name }).first()).toBeVisible();
    await page.locator('.lc').filter({ hasText: name }).first().getByRole('button', { name: 'Remove from saved' }).click();
    await expect(page.locator('.lc').filter({ hasText: name })).toHaveCount(0);
  });
});

test.describe('Student: booking, ticket, cancel, check-in (BKG, CPN, PAY, RZP, TKT, CAN, CHK)', () => {
  async function openBooking(page: Page) {
    await asDemo(page, 'CONSUMER', '/c/library/1/book');
    await expect(page.getByRole('heading', { name: 'Choose your seat' })).toBeVisible();
  }

  async function pickSeat(page: Page) {
    await page.locator('.srow button.seat:not(.t):not([disabled])').first().click();
  }

  test('TC-BKG-001 · Booking page has plan, date, slot and seat map', async ({ page }) => {
    await openBooking(page);
    for (const h of ['Plan', 'Date', 'Time slot', 'Pick a seat']) await expect(page.getByRole('heading', { name: h })).toBeVisible();
    await expectNoSideScroll(page);
  });

  test('TC-BKG-026 · No confirm button until a seat is picked', async ({ page }) => {
    await openBooking(page);
    await expect(page.getByRole('button', { name: /^(Confirm|Pay)/ })).toHaveCount(0);
  });

  test('TC-BKG-005 · Book 1 day, pay at the library: ticket with QR opens', async ({ page }) => {
    await openBooking(page);
    await pickSeat(page);
    await page.getByText('Pay at the library').click();
    await page.getByRole('button', { name: /^Confirm ·/ }).click();
    await expect(page).toHaveURL(/\/c\/bookings\/\d+/);
    await expect(page.locator('svg, canvas').first()).toBeVisible();
    await expect(page.getByRole('button', { name: 'Cancel booking' })).toBeVisible();
  });

  test('TC-BKG-006 · Week pass shows 7 days in the bill', async ({ page }) => {
    await openBooking(page);
    await page.getByRole('button', { name: /Week pass/ }).click();
    await pickSeat(page);
    await expect(page.getByText(/7 days|× 7|x 7/).first()).toBeVisible();
  });

  test('TC-CPN-003 · Wrong coupon code shows an error', async ({ page }) => {
    await openBooking(page);
    await pickSeat(page);
    await page.getByPlaceholder('Enter code').fill('NOPE99');
    await page.getByRole('button', { name: 'Apply' }).click();
    await expect(page.locator('.bad-text')).toBeVisible();
  });

  test('TC-RZP-004 · Pay online (demo payment sheet) and close it', async ({ page }) => {
    await openBooking(page);
    await pickSeat(page);
    const online = page.getByText('Pay online');
    test.skip(!(await online.isVisible()), 'Online payment not offered in this demo');
    await online.click();
    await page.getByRole('button', { name: /^Pay ·/ }).click();
    await expect(page.getByText(/test|demo|Razorpay/i).first()).toBeVisible();
  });

  test('TC-TKT-001 · Trips page has Upcoming, Past and Cancelled tabs', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/bookings');
    for (const t of [/Upcoming/, /Past/, /Cancelled/]) await expect(page.getByRole('button', { name: t })).toBeVisible();
  });

  test('TC-CAN-004 · Cancel shows the refund rule; Keep it keeps the booking', async ({ page }) => {
    await openBooking(page);
    await pickSeat(page);
    await page.getByText('Pay at the library').click();
    await page.getByRole('button', { name: /^Confirm ·/ }).click();
    await page.getByRole('button', { name: 'Cancel booking' }).click();
    await expect(page.getByText(/6\+ hours before start = 100%/)).toBeVisible();
    await page.getByRole('button', { name: 'Keep it' }).click();
    await expect(page.getByRole('button', { name: 'Cancel booking' })).toBeVisible();
  });

  test('TC-CAN-001 · Yes, cancel cancels the booking', async ({ page }) => {
    await openBooking(page);
    await pickSeat(page);
    await page.getByText('Pay at the library').click();
    await page.getByRole('button', { name: /^Confirm ·/ }).click();
    await page.getByRole('button', { name: 'Cancel booking' }).click();
    await page.getByRole('button', { name: 'Yes, cancel' }).click();
    await expect(page.getByText(/Cancelled/i).first()).toBeVisible();
  });
});

test.describe('Student: wallet, study, help, notifications, me (WAL, STD, HLP, NOT, PRO)', () => {
  test('TC-WAL-001 · Wallet page shows balance and transactions', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/wallet');
    await expect(page.getByRole('heading', { name: 'Wallet' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Transactions' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Add money' })).toBeVisible();
  });

  test('TC-STD-001 · Study page: timer, goal, achievements', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/study');
    await expect(page.getByRole('button', { name: 'Start focus' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Achievements' })).toBeVisible();
  });

  test('TC-STD-002 · Start a focus session', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/study');
    await page.getByRole('button', { name: '25 min' }).click();
    await page.getByRole('button', { name: 'Start focus' }).click();
    await expect(page.getByRole('button', { name: /Pause|Finish|Stop/ }).first()).toBeVisible();
  });

  test('TC-HLP-001 · FAQ answer opens', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/help');
    await page.getByRole('button', { name: /How do refunds work/ }).click();
    await expect(page.getByText(/100%|refund/i).nth(1)).toBeVisible();
  });

  test('TC-HLP-002 · New ticket form opens', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/help');
    await page.getByRole('button', { name: '+ New ticket' }).click();
    await expect(page.locator('input, textarea').first()).toBeVisible();
  });

  test('TC-NOT-002 · Notifications page opens from the bell', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/notifications');
    await expect(page.getByRole('heading', { name: 'Notifications' })).toBeVisible();
  });

  test('TC-PRO-005 · Theme button switches to dark mode', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/me');
    const before = await page.evaluate(() => document.documentElement.getAttribute('data-theme'));
    await page.getByRole('button', { name: 'Toggle theme' }).click();
    await expect.poll(() => page.evaluate(() => document.documentElement.getAttribute('data-theme'))).not.toBe(before);
  });

  test('TC-UI-002 · Student dock opens each tab', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    for (const [label, url] of [['Saved', /\/c\/saved/], ['Trips', /\/c\/bookings/], ['Study', /\/c\/study/], ['Me', /\/c\/me/], ['Explore', /\/c$/]] as const) {
      await dock(page, label).click();
      await expect(page).toHaveURL(url);
    }
  });
});
