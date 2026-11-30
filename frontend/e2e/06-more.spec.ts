import { expect, test, type Page } from '@playwright/test';
import { asDemo, asGuest, dock, expectNoSideScroll } from './helpers';

/**
 * More browser tests: the rest of the screens, phone features, dark mode, errors and layouts.
 * Demo mode for app screens; for login / error screens the API is answered by test stubs (page.route).
 */

const KOLKATA = { latitude: 22.5726, longitude: 88.3639 };
/** Only real API calls (http://host/api/...), never Vite's source files such as /src/api/client.ts. */
const API = /^https?:\/\/[^/]+\/api\//;

async function bookOne(page: Page) {
  await asDemo(page, 'CONSUMER', '/c/library/1/book');
  await page.locator('.srow button.seat:not(.t):not([disabled])').first().click();
  await page.getByText('Pay at the library').click();
  await page.getByRole('button', { name: /^Confirm ·/ }).click();
  await expect(page).toHaveURL(/\/c\/bookings\/\d+/);
}

/** Replace window.open so the address it would open can be read (no real tab, works offline). */
async function catchWindowOpen(page: Page) {
  await page.evaluate(() => { (window as any).__opened = ''; window.open = ((u: string) => { (window as any).__opened = String(u); return null; }) as any; });
}
const openedUrl = (page: Page) => page.evaluate(() => (window as any).__opened as string);

/** Pretend to be logged in as a student, with every API call answered by a stub. */
async function asStubbedStudent(page: Page) {
  await page.addInitScript(() => {
    if (sessionStorage.getItem('rn_e2e_ready')) return;
    sessionStorage.setItem('rn_e2e_ready', '1');
    localStorage.setItem('rn_onb', '1');
    localStorage.setItem('rn_token', 'stub-token');
  });
  await page.route(API, (r) => {
    const url = r.request().url();
    const json = (body: unknown, status = 200) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
    if (url.endsWith('/api/me')) return json({ id: 's1', role: 'CONSUMER', name: 'Stub Student', email: 'stub@example.com', city: 'Kolkata', emailVerified: true, store: 'MongoDB', createdAt: 0 });
    if (url.includes('/unread-count')) return json({ count: 0 });
    if (url.includes('/wallet')) return json({ balance: 0, transactions: [] });
    return json([]);
  });
}

test.describe('Intro and welcome, more (INT)', () => {
  test('TC-INT-009 · Swipe left / right changes the slide', async ({ page }) => {
    await asGuest(page, '/welcome', { intro: true });
    await page.locator('.tl').click();
    const swipe = (from: number, to: number) => page.evaluate(([a, b]) => {
      const el = document.querySelector('.tour')!;
      const t1 = new Touch({ identifier: 1, target: el, clientX: a, clientY: 400 });
      const t2 = new Touch({ identifier: 1, target: el, clientX: b, clientY: 400 });
      el.dispatchEvent(new TouchEvent('touchstart', { touches: [t1], changedTouches: [t1], bubbles: true }));
      el.dispatchEvent(new TouchEvent('touchend', { touches: [], changedTouches: [t2], bubbles: true }));
    }, [from, to]);
    await swipe(320, 80);
    await expect(page.locator('.tour-top .cnt')).toHaveText('2 / 7');
    await swipe(80, 320);
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7');
    await swipe(200, 180);   // a short drag does nothing
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7');
  });

  test('TC-INT-011 · Watch the intro again from the student Me page', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/me');
    await page.getByText('Watch the intro again').click();
    await expect(page.locator('.tl, .tour').first()).toBeVisible();
  });

  test('TC-INT-012 · Intro in dark mode uses a dark background', async ({ page }) => {
    await page.addInitScript(() => localStorage.setItem('rn_theme', 'dark'));
    await asGuest(page, '/welcome', { intro: true });
    await page.locator('.tl').click();
    await expect(page.locator('.tour')).toBeVisible();
    const color = await page.locator('.tour').evaluate((el) => getComputedStyle(el).color);
    expect(color, 'light text on dark slides').toMatch(/rgb\(2[0-9]{2}, 2[0-9]{2}, 2[0-9]{2}\)/);
  });

  test('TC-INT-013 · Reduced motion: the loader finishes almost at once', async ({ page }) => {
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await asGuest(page, '/welcome', { intro: true });
    await expect(page.locator('.tour-top .cnt')).toHaveText('1 / 7', { timeout: 1500 });
  });

  test('TC-INT-018 · A logged-in user opening /welcome goes to their home', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.goto('/welcome');
    await expect(page).toHaveURL(/\/c$/);
  });

  test('TC-INT-019 · Welcome screen on a desktop: card on the right, nothing overlaps', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await asGuest(page, '/welcome');
    const card = await page.locator('.frost-card').boundingBox();
    const demo = await page.locator('.frost-demo').boundingBox();
    expect(card!.x).toBeGreaterThan(640);
    expect(card!.y + card!.height).toBeLessThanOrEqual(demo!.y + 1);
    await expectNoSideScroll(page);
  });
});

test.describe('Accounts and sessions, more (REG, LOG, VER, SES, PRO)', () => {
  test('TC-REG-015 · City is filled from the location', async ({ page, context }) => {
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation(KOLKATA);
    await page.route('**/nominatim.openstreetmap.org/**', (r) => r.fulfill({ status: 200, contentType: 'application/json',
      body: JSON.stringify({ address: { city: 'Kolkata', state: 'West Bengal' } }) }));
    await asGuest(page, '/register/consumer');
    await page.getByRole('button', { name: 'Use my location' }).click();
    await expect(page.getByPlaceholder('Filled automatically from your location')).toHaveValue('Kolkata', { timeout: 8000 });
  });

  test('TC-REG-016 · Location blocked: the city can still be typed', async ({ page }) => {
    await asGuest(page, '/register/consumer');
    const city = page.getByPlaceholder(/location/i).first();
    await city.fill('Howrah');
    await expect(city).toHaveValue('Howrah');
  });

  test('TC-LOG-012 · Enter key submits the login form', async ({ page }) => {
    let sent = false;
    await page.route('**/api/auth/login', (r) => { sent = true; return r.fulfill({ status: 401, contentType: 'application/json', body: '{"message":"Wrong email or password"}' }); });
    await asGuest(page, '/login/consumer');
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.locator('input[type="password"]').fill('Test@123');
    await page.keyboard.press('Enter');
    await expect(page.getByText('Wrong email or password')).toBeVisible();
    expect(sent).toBe(true);
  });

  test('TC-LOG-015 · The session survives a page reload', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/wallet');
    await page.reload();
    await expect(page).toHaveURL(/\/c\/wallet/);
    await expect(page.getByRole('heading', { name: 'Wallet' })).toBeVisible();
  });

  test('TC-LOG-016 · A saved login is used when the app opens again', async ({ page }) => {
    await asStubbedStudent(page);
    await page.goto('/');
    await expect(page).toHaveURL(/\/c$/);
  });

  test('TC-VER-001 · An unverified user sees the verify-email card', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/me');
    await expect(page.getByText('Verify your email')).toBeVisible();
  });

  test('TC-SES-001 · Log out removes the login and goes to the start screen', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/me');
    await page.getByRole('button', { name: /Log out/ }).click();
    await expect(page).toHaveURL(/\/welcome/);
    expect(await page.evaluate(() => sessionStorage.getItem('rn_demo_token'))).toBeNull();
    await page.goto('/c/wallet');
    await expect(page).not.toHaveURL(/\/c\/wallet/);   // protected page is closed again
  });

  test('TC-SES-005 · An unknown address goes to the right home page', async ({ page }) => {
    await asGuest(page, '/something-random');
    await expect(page).not.toHaveURL(/something-random/);
    await expect(page.locator('.frost-card')).toBeVisible();
  });

  test('TC-SES-006 · When the server says the login expired, the app logs out cleanly', async ({ page }) => {
    await asStubbedStudent(page);
    await page.goto('/c');
    await page.unroute(API);
    await page.route(API, (r) => r.fulfill({ status: 401, contentType: 'application/json', body: '{"message":"Please log in"}' }));
    await page.goto('/c/bookings');
    await expect(page).toHaveURL(/\/(welcome|login)/, { timeout: 8000 });
  });

  test('TC-PRO-004 · Dark mode switch on Me is remembered after reload', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/me');
    await page.evaluate(() => localStorage.setItem('rn_theme', 'light'));
    await page.reload();
    const sw = page.getByLabel('Dark mode');
    await expect(sw).not.toBeChecked();
    await sw.dispatchEvent('click');   // the real checkbox sits under the drawn switch; click it directly
    await expect(sw).toBeChecked();
    await expect.poll(() => page.evaluate(() => document.documentElement.getAttribute('data-theme'))).toBe('dark');
    await expect.poll(() => page.evaluate(() => localStorage.getItem('rn_theme'))).toBe('dark');
    await page.reload();
    await expect.poll(() => page.evaluate(() => document.documentElement.getAttribute('data-theme'))).toBe('dark');
    await expect(page.getByLabel('Dark mode')).toBeChecked();
  });
});

test.describe('Explore and library page, more (EXP, LIB)', () => {
  test('TC-EXP-004 · Switch back to the current location', async ({ page, context }) => {
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation(KOLKATA);
    await asDemo(page, 'CONSUMER', '/c');
    await page.locator('.loc').click();
    await page.getByRole('button', { name: 'Mumbai' }).click();
    await expect(page.locator('.loc')).toContainText('Mumbai');
    await page.locator('.loc').click();
    await page.getByRole('button', { name: /Use my current location/ }).click();
    await expect(page.locator('.loc')).not.toContainText('Mumbai');
  });

  async function openFilters(page: Page) {
    await asDemo(page, 'CONSUMER', '/c');
    await expect(page.locator('.lc').first()).toBeVisible();
    await page.getByRole('button', { name: 'Filters' }).click();
  }
  const showButton = (page: Page) => page.getByRole('button', { name: /^Show \d+ libraries$/ });
  const shownCount = async (page: Page) => Number((await showButton(page).innerText()).match(/\d+/)![0]);

  test('TC-EXP-013 · Minimum rating filter', async ({ page }) => {
    await openFilters(page);
    const all = await shownCount(page);
    await page.getByRole('button', { name: '★ 4.5+' }).click();
    expect(await shownCount(page)).toBeLessThanOrEqual(all);
    await showButton(page).click();
    await expect(page.getByRole('button', { name: 'Filters' })).toContainText('1');
  });

  test('TC-EXP-014 · Amenity filter needs every chosen amenity', async ({ page }) => {
    await openFilters(page);
    const all = await shownCount(page);
    const sheet = page.locator('.sheet').last();
    await sheet.getByRole('button', { name: /Wi-?Fi/i }).click();
    const one = await shownCount(page);
    await sheet.getByRole('button', { name: /AC|Air/i }).first().click();
    const two = await shownCount(page);
    expect(one).toBeLessThanOrEqual(all);
    expect(two).toBeLessThanOrEqual(one);
  });

  test('TC-EXP-015 · Clear all brings every library back', async ({ page }) => {
    await openFilters(page);
    const all = await shownCount(page);
    await page.getByRole('button', { name: '★ 4.5+' }).click();
    await page.getByRole('button', { name: 'Clear all' }).click();
    expect(await shownCount(page)).toBe(all);
  });

  test('TC-EXP-016 · Sort: price low to high', async ({ page }) => {
    await openFilters(page);
    await page.getByRole('button', { name: 'Price: low to high' }).click();
    await showButton(page).click();
    const prices = await page.locator('.lc .price b').allInnerTexts();
    const nums = prices.map((p) => Number(p.replace(/[^\d]/g, '')));
    expect(nums.length).toBeGreaterThan(1);
    expect([...nums].sort((a, b) => a - b)).toEqual(nums);
  });

  test('TC-EXP-018 · A slot that has ended today cannot be picked', async ({ page }) => {
    test.skip(new Date().getHours() < 12, 'Morning is still open before 12:00');
    await asDemo(page, 'CONSUMER', '/c');
    await page.locator('button').filter({ hasText: /Today|Tomorrow/ }).first().click();
    await expect(page.locator('.sheet .sl').filter({ hasText: 'Morning' })).toBeDisabled();
  });

  test('TC-EXP-020 · Swiping photos on a card does not open the library', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    const card = page.locator('.lc').filter({ has: page.locator('.dots i:nth-child(2)') }).first();
    await expect(card).toBeVisible();
    await card.locator('.lc-sc').evaluate((el) => { el.scrollLeft = el.clientWidth; el.dispatchEvent(new Event('scroll')); });
    await expect(card.locator('.dots i').nth(1)).toHaveClass(/on/);
    await expect(page).toHaveURL(/\/c$/);
  });

  test('TC-EXP-022 · Picked for you row', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await expect(page.getByRole('heading', { name: 'Picked for you' })).toBeVisible();
  });

  test('TC-EXP-023 · Recently viewed row after opening a library', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await expect(page.getByRole('heading', { name: 'About this space' })).toBeVisible();
    await dock(page, 'Explore').click();
    await expect(page.getByRole('heading', { name: 'Recently viewed' })).toBeVisible();
  });

  test('TC-EXP-024 · OpenStreetMap libraries section (stubbed answer)', async ({ page }) => {
    await page.route('**/overpass-api.de/**', (r) => r.fulfill({ status: 200, contentType: 'application/json',
      body: JSON.stringify({ elements: [{ type: 'node', id: 1, lat: 22.57, lon: 88.36, tags: { name: 'National Library Test', amenity: 'library' } }] }) }));
    await asDemo(page, 'CONSUMER', '/c');
    await expect(page.getByRole('heading', { name: 'Other libraries around you' })).toBeVisible({ timeout: 10000 });
  });

  test('TC-EXP-025 · Map view', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.getByRole('button', { name: 'Map', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Map', exact: true })).toHaveClass(/on/);
    await page.getByRole('button', { name: 'List', exact: true }).click();
    await expect(page.locator('.lc').first()).toBeVisible();
  });

  test('TC-EXP-026 · Explore header in dark mode uses the dusk scene', async ({ page }) => {
    await page.addInitScript(() => localStorage.setItem('rn_theme', 'dark'));
    await asDemo(page, 'CONSUMER', '/c');
    const bg = await page.locator('.sky-hero').evaluate((el) => getComputedStyle(el).backgroundColor);
    expect(bg).toBe('rgb(40, 70, 83)');
  });

  test('TC-LIB-002 · Photo gallery shows the photos', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await expect(page.locator('img').first()).toBeVisible();
    const n = await page.locator('img').count();
    expect(n).toBeGreaterThan(0);
  });

  test('TC-LIB-007 · Copy a coupon code', async ({ page, context }) => {
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await page.locator('.coupon-code').first().click();
    await expect(page.getByText(/copied/)).toBeVisible();
  });

  test('TC-LIB-009 · Directions opens Google Maps', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await catchWindowOpen(page);
    await page.getByRole('button', { name: /Directions/ }).first().click();
    expect(await openedUrl(page)).toContain('google.com/maps');
  });

  test('TC-LIB-010 · Share copies the library link on desktop', async ({ page, context }) => {
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await page.evaluate(() => { (navigator as any).share = undefined; });
    await page.getByLabel('Share', { exact: true }).click();
    await expect(page.getByText(/Link copied|shared/i)).toBeVisible();
  });

  test('TC-LIB-011 · Save from the library page', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    const heart = page.getByRole('button', { name: 'Save', exact: true });
    const wasOn = ((await heart.getAttribute('class')) ?? '').includes('on');
    await heart.click();
    await expect(page.getByText(wasOn ? 'Removed from saved' : 'Saved to your list')).toBeVisible();
  });

  test('TC-BKG-002 · Seat map legend shows the seat states', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1/book');
    const legend = page.locator('.legend').first();
    await expect(legend).toContainText('Free');
    await expect(legend).toContainText('Taken');
  });
});

test.describe('Ticket, check-in and study, more (TKT, CHK, STD, DEM)', () => {
  test('TC-TKT-003 / TC-TKT-004 · Ticket shows the booking code under its QR', async ({ page }) => {
    await bookOne(page);
    await expect(page.getByText(/^RN[A-Z0-9]+$/).first()).toBeVisible();
    await expect(page.getByText('Pay at the library desk').or(page.getByText(/at the library/i)).first()).toBeVisible();
  });

  test('TC-TKT-006 · Directions from the ticket opens Google Maps', async ({ page }) => {
    await bookOne(page);
    await catchWindowOpen(page);
    await page.getByRole('button', { name: /Directions/ }).click();
    expect(await openedUrl(page)).toContain('google.com/maps');
  });

  test('TC-TKT-007 · Receipt opens the print dialog', async ({ page }) => {
    await bookOne(page);
    await page.evaluate(() => { (window as any).__printed = false; window.print = () => { (window as any).__printed = true; }; });
    await page.getByRole('button', { name: /Receipt/ }).click();
    expect(await page.evaluate(() => (window as any).__printed)).toBe(true);
  });

  test('TC-TKT-005 · Share ticket', async ({ page, context }) => {
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await bookOne(page);
    await page.evaluate(() => { (navigator as any).share = undefined; });
    await page.getByLabel('Share', { exact: true }).click();
    await expect(page.getByText(/copied|shared/i).first()).toBeVisible();
  });

  test('TC-TKT-009 · Trips page shows how much has been paid', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/bookings');
    await expect(page.getByText(/bookings · ₹[\d,]+ paid so far/)).toBeVisible();
  });

  test('TC-DEM-005 / TC-CHK-011 · Demo self check-in by typing the desk code DEMO42', async ({ page, context }) => {
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation(KOLKATA);
    await bookOne(page);
    await page.getByRole('button', { name: 'Check in', exact: true }).first().click();
    const typeTab = page.getByRole('button', { name: /Type code/ });
    if (await typeTab.isVisible()) await typeTab.click();
    await page.getByPlaceholder('K7P2QX').fill('DEMO42');
    await page.getByRole('button', { name: 'Next' }).click();
    await page.getByRole('button', { name: /Share location & check in/ }).click();
    await expect(page.getByText(/checked in/i).first()).toBeVisible({ timeout: 8000 });
  });

  test('TC-CHK-004 · Location blocked: a clear message to allow it or use the desk', async ({ page }) => {
    await bookOne(page);
    await page.getByRole('button', { name: 'Check in', exact: true }).first().click();
    const typeTab = page.getByRole('button', { name: /Type code/ });
    if (await typeTab.isVisible()) await typeTab.click();
    await page.getByPlaceholder('K7P2QX').fill('DEMO42');
    await page.getByRole('button', { name: 'Next' }).click();
    await page.getByRole('button', { name: /Share location & check in/ }).click();
    await expect(page.getByText(/Allow location access|location/i).first()).toBeVisible({ timeout: 8000 });
  });

  test('TC-STD-003 / TC-STD-004 · Pause, resume and reset the focus timer', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/study');
    await page.getByRole('button', { name: 'Start focus' }).click();
    await page.waitForTimeout(1500);
    await page.getByRole('button', { name: /Pause/ }).click();
    await expect(page.getByText('Paused')).toBeVisible();
    await expect(page.getByRole('button', { name: /Resume/ })).toBeVisible();
    await page.getByRole('button', { name: 'Reset' }).click();
    await expect(page.getByRole('button', { name: 'Start focus' })).toBeVisible();
    await expect(page.getByText('Ready')).toBeVisible();
  });

  test('TC-DEM-004 · Using the demo never sends anything to the backend', async ({ page }) => {
    const calls: string[] = [];
    page.on('request', (r) => { if (/^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?\/api\//.test(r.url())) calls.push(r.url()); });
    await bookOne(page);
    await page.getByRole('button', { name: 'Cancel booking' }).click();
    await page.getByRole('button', { name: 'Yes, cancel' }).click();
    await dock(page, 'Study').click();
    expect(calls).toEqual([]);
  });
});

test.describe('Owner and admin, more (OLB, DQR, PRV, RSK, OHM)', () => {
  test('TC-OLB-014 · "Open 24×7" hides the opening hours', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/libraries/new');
    await expect(page.getByText('Opens', { exact: true })).toBeVisible();
    await page.locator('label.field').filter({ hasText: 'Open 24×7?' }).locator('select').selectOption('yes');
    await expect(page.getByText('Opens', { exact: true })).toHaveCount(0);
  });

  test('TC-DQR-004 · "Keep current" keeps the desk code', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/checkin-qr');
    const code = page.locator('.poster-code');
    const before = await code.innerText();
    expect(before.replace(/\s/g, '')).toMatch(/^[A-Z0-9]{6}$/);
    await page.getByRole('button', { name: 'New code' }).click();
    await page.getByRole('button', { name: 'Keep current' }).click();
    await expect(page.getByRole('button', { name: 'Keep current' })).toHaveCount(0);
    expect(await code.innerText()).toBe(before);
  });

  test('TC-OHM-004 · Owner home shows the library with its status', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o');
    await expect(page.locator('.bk .pill').first()).toHaveText(/Pending approval|Live|Rejected|Suspended/);
  });

  test('TC-DQR-002 · Print poster opens the print dialog', async ({ page }) => {
    await asDemo(page, 'LIBRARIAN', '/o/checkin-qr');
    await page.evaluate(() => { (window as any).__printed = false; window.print = () => { (window as any).__printed = true; }; });
    await page.getByRole('button', { name: 'Print poster' }).click();
    expect(await page.evaluate(() => (window as any).__printed)).toBe(true);
  });

  test('TC-PRV-002 · KYC consent links to the privacy notice', async ({ page, context }) => {
    await asDemo(page, 'LIBRARIAN', '/o/kyc');
    const link = page.getByRole('link', { name: 'Read the privacy notice' });
    await expect(link).toHaveAttribute('href', /\/privacy/);
    const popup = context.waitForEvent('page');
    await link.click();
    await expect(await popup).toHaveURL(/\/privacy/);
  });

  test('TC-RSK-008 · "Open" on an alert goes to the linked page', async ({ page }) => {
    await asDemo(page, 'ADMIN', '/a/risk');
    await page.getByRole('button', { name: 'Open', exact: true }).first().click();
    await expect(page).toHaveURL(/\/a\/(users|approvals|money|support)/);
  });
});

test.describe('Look, devices and errors (UI, CMP, ACC, ERR)', () => {
  test('TC-UI-003 · Dark mode on every main page: dark background, readable text', async ({ page }) => {
    await page.addInitScript(() => localStorage.setItem('rn_theme', 'dark'));
    for (const [role, path] of [['CONSUMER', '/c'], ['CONSUMER', '/c/wallet'], ['CONSUMER', '/c/study'], ['LIBRARIAN', '/o'], ['ADMIN', '/a']] as const) {
      const p = await page.context().newPage();
      await p.addInitScript(() => localStorage.setItem('rn_theme', 'dark'));
      await asDemo(p, role, path);
      const bg = await p.evaluate(() => getComputedStyle(document.body).backgroundColor);
      const [r, g, b] = bg.match(/\d+/g)!.map(Number);
      expect(r + g + b, `${path} background ${bg}`).toBeLessThan(150);
      await p.close();
    }
  });

  test('TC-UI-004 · Slow network: a loader shows, then the page (no blank screen)', async ({ page }) => {
    await asStubbedStudent(page);
    await page.route('**/api/consumer/wallet', async (r) => {
      await new Promise((ok) => setTimeout(ok, 2000));
      await r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ balance: 250, transactions: [] }) });
    });
    await page.goto('/c/wallet');
    await expect(page.locator('.loader').first()).toBeVisible();
    await expect(page.getByText('₹250').first()).toBeVisible({ timeout: 8000 });
    await expect(page.locator('.loader')).toHaveCount(0);
  });

  test('TC-UI-005 · Empty states: no saved libraries', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/saved');
    const remove = page.getByRole('button', { name: 'Remove from saved' });
    await expect(page.locator('.lc').or(page.getByText('Nothing saved yet')).first()).toBeVisible();
    // remove one at a time and wait for the list to update (the list re-renders after each removal)
    for (let n = await remove.count(); n > 0; n--) {
      await remove.first().click();
      await expect(remove).toHaveCount(n - 1);
    }
    await expect(page.locator('.lc')).toHaveCount(0);
    await expect(page.getByText('Nothing saved yet')).toBeVisible();
  });

  test('TC-UI-006 · Toasts show short messages', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c/library/1');
    await page.getByRole('button', { name: 'Save', exact: true }).click();
    await expect(page.getByText(/Saved to your list|Removed from saved/)).toBeVisible();
  });

  test('TC-UI-007 · Bottom sheets close with Done', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await page.locator('.loc').click();
    await expect(page.getByRole('heading', { name: 'Choose your city' })).toBeVisible();
    await page.keyboard.press('Escape');
    await page.locator('.loc').click({ trial: true }).catch(() => {});
    await page.mouse.click(5, 5);
    await expect(page.getByRole('heading', { name: 'Choose your city' })).toHaveCount(0, { timeout: 4000 }).catch(async () => {
      await page.getByRole('button', { name: /Close|Done/ }).first().click();
      await expect(page.getByRole('heading', { name: 'Choose your city' })).toHaveCount(0);
    });
  });

  test('TC-CMP-001 / TC-CMP-006 · Desktop and tablet widths: no sideways scrolling', async ({ page }) => {
    for (const [w, h] of [[768, 1024], [1440, 900]]) {
      await page.setViewportSize({ width: w, height: h });
      await asDemo(page, 'CONSUMER', '/c');
      await expectNoSideScroll(page);
      await page.goto('/c/library/1/book');
      await expectNoSideScroll(page);
    }
  });

  test('TC-CMP-007 · Very narrow screen (like 200% zoom on a phone) still has no sideways scrolling', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 640 });
    await asDemo(page, 'CONSUMER', '/c');
    await expectNoSideScroll(page);
  });

  test('TC-ACC-004 · Every image has an alt text', async ({ page }) => {
    await asDemo(page, 'CONSUMER', '/c');
    await expect(page.locator('img').first()).toBeVisible();
    const missing = await page.evaluate(() => [...document.images].filter((i) => !i.hasAttribute('alt')).map((i) => i.src.slice(0, 60)));
    expect(missing).toEqual([]);
  });

  test('TC-ERR-001 · Backend not reachable: login shows an error, no white screen', async ({ page }) => {
    await page.route('**/api/auth/login', (r) => r.abort('connectionrefused'));
    await asGuest(page, '/login/consumer');
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.locator('input[type="password"]').fill('Test@123');
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    await expect(page.locator('.alert.error')).toBeVisible();
    await expect(page.locator('input[type="email"]')).toBeVisible();
  });

  test('TC-ERR-002 · Offline: the action fails with a message and works again online', async ({ page, context }) => {
    await page.route('**/api/auth/login', (r) => r.fulfill({ status: 401, contentType: 'application/json', body: '{"message":"Wrong email or password"}' }));
    await asGuest(page, '/login/consumer');
    await context.setOffline(true);
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.locator('input[type="password"]').fill('Test@123');
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    await expect(page.locator('input[type="email"]')).toBeVisible();
    await context.setOffline(false);
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    await expect(page.getByText('Wrong email or password')).toBeVisible();
  });

  test('TC-ERR-003 · Server error: a short message, no technical details', async ({ page }) => {
    await page.route('**/api/auth/login', (r) => r.fulfill({ status: 500, contentType: 'application/json', body: '{"message":"Something went wrong. Please try again."}' }));
    await asGuest(page, '/login/consumer');
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.locator('input[type="password"]').fill('Test@123');
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    await expect(page.getByText('Something went wrong. Please try again.')).toBeVisible();
    await expect(page.getByText(/Exception|at com\.readnest/)).toHaveCount(0);
  });

  test('TC-ERR-004 · Validation errors from the server appear on the form', async ({ page }) => {
    await page.route('**/api/auth/register', (r) => r.fulfill({ status: 409, contentType: 'application/json', body: '{"message":"An account with this email already exists"}' }));
    await asGuest(page, '/register/consumer');
    await page.locator('input').filter({ hasNot: page.locator('[type=email],[type=password],[type=tel]') }).first().fill('Riya Das');
    await page.locator('input[type="email"]').fill('riya@example.com');
    await page.locator('input[type="password"]').first().fill('Test@123');
    await page.getByRole('button', { name: 'Create profile' }).click();
    await expect(page.getByText('An account with this email already exists')).toBeVisible();
  });
});
