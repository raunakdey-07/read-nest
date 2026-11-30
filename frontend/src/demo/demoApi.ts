/**
 * DEMO MODE - a pretend server that lives only in this browser tab.
 *
 * When demo mode is on, every API call is answered here from sample data instead of being sent to
 * Spring Boot. Nothing reaches your SQLite or MongoDB databases, and everything resets when the tab
 * is closed or you press "Exit demo". Actions (booking, cancelling, adding wallet money, checking in)
 * change this in-memory sample data so the screens behave like the real app.
 */
import type { AxiosAdapter, InternalAxiosRequestConfig } from 'axios';
import { api, DEMO_KEY, isDemo } from '../api/client';
import type { Role } from '../types';

const now = Date.now();
const day = (o: number) => {
  const d = new Date(now + o * 864e5);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};
const SLOT: Record<string, { label: string; start: number; end: number; hours: number }> = {
  MORNING: { label: 'Morning', start: 6, end: 12, hours: 6 },
  AFTERNOON: { label: 'Afternoon', start: 12, end: 17, hours: 5 },
  EVENING: { label: 'Evening', start: 17, end: 22, hours: 5 },
  FULL_DAY: { label: 'Full day', start: 6, end: 22, hours: 16 },
};

// ---------------------------------------------------------------- sample libraries
const LIBS = [
  { id: 1, name: 'Sample: The Quiet Corner', address: 'Salt Lake, Sector V', price: 60, open24: false, am: ['wifi', 'ac', 'power', 'silent', 'locker'], rating: 4.8, reviews: 3, dist: 1.2 },
  { id: 2, name: 'Sample: Study Nest Hub', address: 'Park Street', price: 35, open24: false, am: ['wifi', 'silent', 'water', 'cctv'], rating: 4.5, reviews: 2, dist: 2.6 },
  { id: 3, name: 'Sample: Night Owl 24×7', address: 'Jadavpur', price: 50, open24: true, am: ['wifi', 'ac', 'power', 'coffee', 'cctv'], rating: 4.6, reviews: 2, dist: 4.1 },
];
const library = (l: (typeof LIBS)[number], status = 'APPROVED') => ({
  id: l.id, name: l.name, description: 'This is sample data for the demo. A calm study space with comfortable desks, strict silence rules and fast Wi-Fi.',
  address: l.address, city: 'Kolkata', lat: 22.5726 + l.id * 0.008, lng: 88.3639 + l.id * 0.009, pricePerHour: l.price,
  openTime: '06:00', closeTime: '22:00', open24x7: l.open24, amenities: l.am, phone: '+91 90000 00000', status, rejectReason: null,
  distanceKm: l.dist, totalSeats: 28, ownerId: 100 + l.id, ownerName: 'Demo Owner', media: [], coverUrl: null,
  tourUrl: null, upiId: 'demo@upi', hasUpiQr: false, kycStatus: 'VERIFIED', weekDiscount: 10, monthDiscount: 20,
  rules: 'Keep phones on silent\nNo food at the desks (tea corner is fine)\nCarry your booking QR or code',
  rating: l.rating, reviewCount: l.reviews, seatTypes: ['CUBICLE', 'POWER', 'STANDARD', 'WOMEN'],
  peakPercent: l.id === 1 ? 10 : 0, peakSlot: 'EVENING', weekendPercent: l.id === 1 ? 5 : 0, commissionPercent: 10, boost: l.id === 1 ? 1 : 0,
  zones: ['Silent hall', 'Reading room', 'Private cubicles'],
});
const pending = { ...library({ id: 4, name: 'Sample: New Leaf Library (waiting)', address: 'Dum Dum', price: 40, open24: false, am: ['wifi', 'ac'], rating: 0, reviews: 0, dist: 6 }, 'PENDING'), rating: null, reviewCount: 0, kycStatus: 'SUBMITTED' };

// ---------------------------------------------------------------- mutable demo state
interface DemoBooking { [k: string]: any }
const state = {
  favourites: [1] as number[],
  wallet: 600,
  walletTx: [{ id: 't0', type: 'TOPUP', amount: 600, balanceAfter: 600, note: 'Added money (demo)', bookingCode: null, createdAt: now - 864e5 }] as any[],
  bookings: [] as DemoBooking[],
  sessions: [
    { id: 's1', minutes: 50, label: 'Physics', date: day(0), createdAt: now - 4e6 },
    { id: 's2', minutes: 45, label: 'UPSC prelims', date: day(-1), createdAt: now - 9e7 },
  ] as any[],
  goal: 120,
  notifications: [
    { id: 'n1', title: 'Welcome to the ReadNest demo 👋', body: 'Everything here is sample data. Try booking a seat!', link: null, read: false, createdAt: now - 6e4 },
  ] as any[],
  tickets: [] as any[],
  offers: [{ id: 1, code: 'DEMO20', title: 'Demo offer - 20% off', percent: 20, maxDiscount: 300, minAmount: 0, active: true, validUntil: day(30), usedCount: 3, expired: false }] as any[],
  closures: [{ id: 1, date: day(5), reason: 'Holiday (sample)' }] as any[],
  reviews: [
    { id: 'r1', libraryId: 1, libraryName: LIBS[0].name, consumerName: 'Riya (sample)', rating: 5, text: 'Very quiet and the AC works well. Perfect for exam prep.', reply: 'Thank you! See you again 🙏', repliedAt: now - 2e8, createdAt: now - 5e8 },
    { id: 'r2', libraryId: 1, libraryName: LIBS[0].name, consumerName: 'Arjun (sample)', rating: 4, text: 'Good Wi-Fi, clean desks. Gets busy in the evening.', reply: null, createdAt: now - 9e8 },
    { id: 'r3', libraryId: 1, libraryName: LIBS[0].name, consumerName: 'Sneha (sample)', rating: 5, text: 'Friendly staff and the lockers are handy.', reply: null, createdAt: now - 12e8 },
  ] as any[],
  settings: { commissionPercent: 10, walletCashbackPercent: 2 },
  alertsDone: [] as string[],
  seatsOff: new Set<number>(),
};

let nextId = 1000;
const code = () => 'RNDEMO' + String(nextId++).slice(-2);

function mkBooking(o: Partial<DemoBooking>): DemoBooking {
  const lib = LIBS.find((l) => l.id === (o.libraryId ?? 1))!;
  const slot = SLOT[o.slot ?? 'EVENING'];
  return {
    id: nextId++, code: code(), libraryId: lib.id, libraryName: lib.name, libraryAddress: `${lib.address}, Kolkata`,
    lat: 22.58, lng: 88.37, seatId: 3, seatLabel: 'B3', date: day(0), endDate: day(0), slot: 'EVENING', slotLabel: slot.label,
    startHour: slot.start, endHour: slot.end, amount: 270, status: 'CONFIRMED', paymentMode: 'PAY_AT_LIBRARY', createdAt: Date.now(),
    checkedInAt: null, refundAmount: null, consumerName: 'Demo Student', paid: false, libraryUpiId: null, days: 1,
    baseAmount: 270, discount: 0, couponCode: null, reviewed: false, libraryPhone: '+91 90000 00000', ...o,
  };
}
state.bookings.push(
  mkBooking({ date: day(1), endDate: day(1) }),
  mkBooking({ libraryId: 2, status: 'COMPLETED', date: day(-3), endDate: day(-3), paid: true, amount: 175, baseAmount: 175 }),
  mkBooking({ libraryId: 3, status: 'CHECKED_IN', consumerName: 'Riya (sample)', paid: true, paymentMode: 'WALLET' }),
  mkBooking({ consumerName: 'Arjun (sample)', seatLabel: 'A4', seatId: 4 }),
);

// seats: 3 zones like a real library
function seats() {
  const out: any[] = [];
  let id = 1;
  const plan: [string, string, string, number][] = [['Silent hall', 'A', 'STANDARD', 6], ['Silent hall', 'B', 'STANDARD', 6], ['Reading room', 'C', 'STANDARD', 6], ['Reading room', 'W', 'WOMEN', 4], ['Private cubicles', 'E', 'CUBICLE', 4]];
  for (const [zone, row, type, n] of plan) {
    for (let c = 1; c <= n; c++) {
      const t = type === 'STANDARD' && (c === 1 || c === n) ? 'POWER' : type;
      out.push({ id, label: row + c, type: t, priceMultiplier: t === 'CUBICLE' ? 1.5 : t === 'POWER' ? 1.1 : 1, active: !state.seatsOff.has(id), zone });
      id++;
    }
  }
  return out;
}
const takenIds = () => new Set(state.bookings.filter((b) => b.status === 'CONFIRMED' || b.status === 'CHECKED_IN').map((b) => b.seatId).concat([7, 15, 21]));

const price = (libId: number, seatId: number, slot: string) => {
  const lib = LIBS.find((l) => l.id === libId) ?? LIBS[0];
  const seat = seats().find((s) => s.id === seatId) ?? { priceMultiplier: 1 };
  let p = lib.price * SLOT[slot].hours * seat.priceMultiplier;
  if (slot === 'FULL_DAY') p *= 0.8;
  if (libId === 1 && slot === 'EVENING') p *= 1.1;
  return Math.round(p);
};
function quote(b: any) {
  const days = b.days ?? 1;
  const perDay = price(b.libraryId, b.seatId, b.slot);
  const gross = perDay * days;
  const planPercent = days === 30 ? 20 : days === 7 ? 10 : 0;
  const planDiscount = Math.round((gross * planPercent) / 100);
  const offer = state.offers.find((o) => o.active && o.code === String(b.couponCode ?? '').toUpperCase());
  const couponError = b.couponCode && !offer ? 'This coupon code is not valid here (try DEMO20)' : null;
  const couponDiscount = offer ? Math.min(offer.maxDiscount || 1e9, Math.round(((gross - planDiscount) * offer.percent) / 100)) : 0;
  const end = new Date(b.date + 'T00:00');
  end.setDate(end.getDate() + days - 1);
  return { perDay, days, gross, planPercent, planDiscount, couponCode: offer?.code ?? null, couponDiscount, couponError,
    total: gross - planDiscount - couponDiscount, endDate: `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}-${String(end.getDate()).padStart(2, '0')}` };
}
const notify = (title: string, body: string, link: string | null = null) =>
  state.notifications.unshift({ id: 'n' + nextId++, title, body, link, read: false, createdAt: Date.now() });
const walletMove = (type: string, amount: number, note: string, bookingCode: string | null) => {
  state.wallet += amount;
  state.walletTx.unshift({ id: 't' + nextId++, type, amount, balanceAfter: state.wallet, note, bookingCode, createdAt: Date.now() });
};

// ---------------------------------------------------------------- profile per role
const PROFILE: Record<Role, any> = {
  CONSUMER: { id: 'demo-student', role: 'CONSUMER', name: 'Demo Student', email: 'student@demo.readnest', city: 'Kolkata', lat: 22.5726, lng: 88.3639, createdAt: now, store: 'MongoDB', emailVerified: false },
  LIBRARIAN: { id: '101', role: 'LIBRARIAN', name: 'Demo Owner', email: 'owner@demo.readnest', city: 'Kolkata', lat: 22.5726, lng: 88.3639, createdAt: now, store: 'SQLite' },
  ADMIN: { id: '1', role: 'ADMIN', name: 'Demo Admin', email: 'admin@demo.readnest', city: 'Kolkata', createdAt: now, store: 'SQLite' },
};
const role = (): Role => (sessionStorage.getItem(DEMO_KEY) as Role) || 'CONSUMER';

// ---------------------------------------------------------------- router
type Handler = (m: RegExpMatchArray, body: any, params: any) => unknown;
const routes: [string, RegExp, Handler][] = [];
const on = (method: string, path: string, h: Handler) =>
  routes.push([method, new RegExp('^' + path.replace(/:\w+/g, '([^/]+)') + '$'), h]);

on('GET', '/me', () => PROFILE[role()]);
on('PUT', '/me', (_m, b) => Object.assign(PROFILE[role()], b));
on('GET', '/health', () => ({ status: 'UP', demo: true }));

// libraries (public)
on('GET', '/libraries/nearby', (_m, _b, p) => {
  const q = String(p.q ?? '').trim().toLowerCase();
  return LIBS.map((l) => library(l)).filter((l) => !q || `${l.name} ${l.address} ${l.city}`.toLowerCase().includes(q));
});
on('GET', '/libraries/(\\d+)', (m) => library(LIBS.find((l) => l.id === +m[1]) ?? LIBS[0]));
on('GET', '/libraries/(\\d+)/reviews', (m) => state.reviews.filter((r) => r.libraryId === +m[1] || +m[1] !== 1 && r.libraryId === 1).slice(0, +m[1] === 1 ? 9 : 2));
on('GET', '/libraries/(\\d+)/offers', () => state.offers.filter((o) => o.active));
on('GET', '/libraries/(\\d+)/closures', () => state.closures);
on('GET', '/libraries/(\\d+)/live', () => {
  const t = takenIds();
  const z: Record<string, { zone: string; total: number; free: number }> = {};
  for (const s of seats()) {
    if (!s.active) continue;
    z[s.zone] ??= { zone: s.zone, total: 0, free: 0 };
    z[s.zone].total++;
    if (!t.has(s.id)) z[s.zone].free++;
  }
  return Object.values(z);
});
on('GET', '/libraries/(\\d+)/availability', () => {
  const t = takenIds();
  return seats().map((s) => ({ ...s, booked: !s.active || t.has(s.id) }));
});

// student
on('GET', '/consumer/favourites/ids', () => state.favourites);
on('GET', '/consumer/favourites', () => LIBS.filter((l) => state.favourites.includes(l.id)).map((l) => library(l)));
on('POST', '/consumer/favourites/(\\d+)', (m) => {
  const id = +m[1];
  state.favourites = state.favourites.includes(id) ? state.favourites.filter((x) => x !== id) : [...state.favourites, id];
  return state.favourites;
});
on('POST', '/bookings/quote', (_m, b) => quote(b));
on('POST', '/bookings', (_m, b) => {
  const q = quote(b);
  if (q.couponError) throw err(400, q.couponError);
  const seat = seats().find((s) => s.id === b.seatId);
  const slot = SLOT[b.slot];
  const bk = mkBooking({ libraryId: b.libraryId, seatId: b.seatId, seatLabel: seat?.label ?? '?', date: b.date, endDate: q.endDate,
    slot: b.slot, slotLabel: slot.label, startHour: slot.start, endHour: slot.end, amount: q.total, baseAmount: q.gross,
    discount: q.planDiscount + q.couponDiscount, couponCode: q.couponCode, days: q.days, paymentMode: b.paymentMode });
  if (b.paymentMode === 'WALLET') {
    if (state.wallet < q.total) throw err(400, 'Not enough money in your demo wallet. Add money first.');
    walletMove('PAYMENT', -q.total, `Seat ${bk.seatLabel} (demo)`, bk.code);
    bk.paid = true;
    walletMove('CASHBACK', Math.floor(q.total * 0.02), '2% cashback', bk.code);
  }
  state.bookings.unshift(bk);
  notify('Booking confirmed ✅', `${bk.libraryName} — Seat ${bk.seatLabel} · ${bk.slotLabel}`, `/c/bookings/${bk.id}`);
  return bk;
});
on('GET', '/bookings/mine', () => state.bookings.filter((b) => b.consumerName === 'Demo Student'));
on('POST', '/bookings/(\\d+)/cancel', (m) => {
  const b = find(+m[1]);
  b.status = 'CANCELLED';
  const refund = b.paid ? b.amount : 0;
  b.refundAmount = refund;
  if (refund && b.paymentMode === 'WALLET') walletMove('REFUND', refund, `Refund for seat ${b.seatLabel}`, b.code);
  return { booking: b, refundPercent: 100, refundAmount: refund };
});
on('POST', '/bookings/(\\d+)/self-check-in', (m, b) => {
  if (!String(b.code ?? '').toUpperCase().includes('DEMO42')) throw err(400, "That isn't this library's check-in code. In the demo, type DEMO42.");
  return Object.assign(find(+m[1]), { status: 'CHECKED_IN', checkedInAt: Date.now() });
});

// payments (Razorpay is simulated in the demo)
const pendingPay = new Map<string, { purpose: 'BOOKING' | 'WALLET'; bookingId?: number; amount: number }>();
const checkout = (orderId: string, amount: number, description: string) => ({
  keyId: 'rzp_test_demo', orderId, amountPaise: amount * 100, currency: 'INR', name: 'ReadNest', description,
  prefillName: 'Demo Student', prefillEmail: 'student@demo.readnest', testMode: true,
});
on('GET', '/payments/config', () => ({ enabled: true, testMode: true, keyId: 'rzp_test_demo', holdMinutes: 20 }));
on('POST', '/payments/booking/(\\d+)', (m) => {
  const b = find(+m[1]);
  const id = 'order_demo_' + nextId++;
  pendingPay.set(id, { purpose: 'BOOKING', bookingId: b.id, amount: b.amount });
  return checkout(id, b.amount, `${b.libraryName} · seat ${b.seatLabel}`);
});
on('POST', '/payments/wallet', (_m, b) => {
  const id = 'order_demo_' + nextId++;
  pendingPay.set(id, { purpose: 'WALLET', amount: b.amount });
  return checkout(id, b.amount, 'Add money to ReadNest wallet');
});
on('POST', '/payments/verify', (_m, b) => {
  const p = pendingPay.get(b.orderId);
  if (!p) throw err(404, 'Payment not found');
  pendingPay.delete(b.orderId);
  if (p.purpose === 'WALLET') walletMove('TOPUP', p.amount, 'Added money (demo Razorpay)', null);
  else Object.assign(find(p.bookingId!), { paid: true });
  return { purpose: p.purpose, bookingId: p.bookingId ?? null, amount: p.amount, walletBalance: state.wallet };
});

// email codes
on('POST', '/me/verify-email', () => ({ message: 'Demo: type any 6 digits', expiresInMinutes: 10, resendAfterSeconds: 60, devConsole: false }));
on('POST', '/me/verify-email/confirm', () => Object.assign(PROFILE[role()], { emailVerified: true }));

// desk QR poster
on('GET', '/owner/libraries/(\\d+)/checkin-code', () => ({ code: 'DEMO42', qrPayload: 'READNEST-CHECKIN:1:DEMO42', libraryName: LIBS[0].name }));
on('POST', '/owner/libraries/(\\d+)/checkin-code/rotate', () => ({ code: 'DEMO42', qrPayload: 'READNEST-CHECKIN:1:DEMO42', libraryName: LIBS[0].name }));
on('POST', '/bookings/(\\d+)/review', (m, b) => {
  const bk = find(+m[1]);
  bk.reviewed = true;
  const r = { id: 'r' + nextId++, libraryId: bk.libraryId, libraryName: bk.libraryName, consumerName: 'Demo Student', rating: b.rating, text: b.text, reply: null, createdAt: Date.now() };
  state.reviews.unshift(r);
  return r;
});
on('GET', '/consumer/wallet', () => ({ balance: state.wallet, transactions: state.walletTx }));
on('POST', '/consumer/wallet/topup', (_m, b) => {
  walletMove('TOPUP', b.amount, 'Added money (demo - no real money)', null);
  return { balance: state.wallet, transactions: state.walletTx };
});
const study = () => {
  const byDay: Record<string, number> = {};
  for (const s of state.sessions) byDay[s.date] = (byDay[s.date] ?? 0) + s.minutes;
  let streak = 0;
  for (let i = byDay[day(0)] ? 0 : 1; byDay[day(-i)]; i++) streak++;
  const total = state.sessions.reduce((a, s) => a + s.minutes, 0);
  const ach = [['first-booking', 'First seat', 'cal', true], ['first-visit', 'Showed up', 'check', true], ['regular', 'Regular', 'award', false],
    ['early-bird', 'Early bird', 'sun', false], ['committed', 'Committed', 'flame', state.bookings.some((b) => b.days > 1)],
    ['explorer', 'Explorer', 'nav', true], ['critic', 'Helpful critic', 'star', state.reviews.some((r) => r.consumerName === 'Demo Student')],
    ['focus-10h', 'Deep focus', 'clock', total >= 600], ['goal', 'Goal crusher', 'zap', Object.values(byDay).some((v) => v >= state.goal)], ['streak-7', '7-day streak', 'flame', streak >= 7]];
  return { goalMinutes: state.goal, todayMinutes: byDay[day(0)] ?? 0, streakDays: streak, totalMinutes: total, totalSessions: state.sessions.length,
    week: [6, 5, 4, 3, 2, 1, 0].map((i) => ({ date: day(-i), minutes: byDay[day(-i)] ?? 0 })), recent: state.sessions.slice(0, 10),
    achievements: ach.map(([key, title, icon, unlocked]) => ({ key, title, detail: 'Keep going to unlock', icon, unlocked })) };
};
on('GET', '/consumer/study', study);
on('POST', '/consumer/study/sessions', (_m, b) => {
  state.sessions.unshift({ id: 's' + nextId++, minutes: b.minutes, label: b.label, date: day(0), createdAt: Date.now() });
  return study();
});
on('PUT', '/consumer/study/goal', (_m, b) => ((state.goal = b.minutes), study()));
on('GET', '/consumer/tickets', () => state.tickets);
on('POST', '/consumer/tickets', (_m, b) => {
  const t = { id: 'k' + nextId++, consumerId: 'demo', consumerName: 'Demo Student', category: b.category, subject: b.subject, bookingCode: b.bookingCode ?? null,
    status: 'OPEN', messages: [{ from: 'CONSUMER', name: 'Demo Student', text: b.text, at: Date.now() }, { from: 'ADMIN', name: 'ReadNest support (demo)', text: 'Thanks! In the real app an admin replies here.', at: Date.now() }], createdAt: Date.now(), updatedAt: Date.now() };
  state.tickets.unshift(t);
  return t;
});
on('POST', '/consumer/tickets/([^/]+)/messages', (m, b) => {
  const t = state.tickets.find((x) => x.id === m[1]);
  t.messages.push({ from: 'CONSUMER', name: 'Demo Student', text: b.text, at: Date.now() });
  return t;
});

// notifications (all roles)
on('GET', '/notifications', () => state.notifications);
on('GET', '/notifications/unread-count', () => ({ count: state.notifications.filter((n) => !n.read).length }));
on('POST', '/notifications/read-all', () => (state.notifications.forEach((n) => (n.read = true)), { ok: true }));

// owner
const ownerLib = () => library(LIBS[0]);
const ownerBookings = () => state.bookings.filter((b) => b.libraryId === 1 || b.consumerName !== 'Demo Student');
on('GET', '/owner/libraries', () => [ownerLib()]);
on('GET', '/owner/libraries/(\\d+)', () => ownerLib());
on('PUT', '/owner/libraries/(\\d+)', (_m, b) => ({ ...ownerLib(), ...b }));
on('POST', '/owner/libraries', (_m, b) => ({ ...ownerLib(), ...b }));
on('GET', '/owner/libraries/(\\d+)/seats', () => seats().map((s) => ({ ...s, booked: false })));
on('POST', '/owner/libraries/(\\d+)/seats/(generate|bulk|delete)', () => seats().map((s) => ({ ...s, booked: false })));
on('PATCH', '/owner/seats/(\\d+)', (m, b) => {
  if (b.active === false) state.seatsOff.add(+m[1]);
  else state.seatsOff.delete(+m[1]);
  return seats().find((s) => s.id === +m[1]);
});
on('GET', '/owner/libraries/(\\d+)/occupancy', () => {
  const held = new Map(ownerBookings().filter((b) => b.status === 'CONFIRMED' || b.status === 'CHECKED_IN').map((b) => [b.seatId, b]));
  held.set(7, mkBooking({ seatId: 7, consumerName: 'Ishaan (sample)' }));
  held.set(15, mkBooking({ seatId: 15, consumerName: 'Meera (sample)', status: 'CHECKED_IN' }));
  return seats().map((s) => {
    const b = held.get(s.id);
    return { ...s, status: !s.active ? 'OFF' : !b ? 'FREE' : b.status === 'CHECKED_IN' ? 'CHECKED_IN' : 'BOOKED', consumerName: b?.consumerName ?? null, code: b?.code ?? null, slotLabel: b?.slotLabel ?? null };
  });
});
on('GET', '/owner/bookings', () => ownerBookings());
on('POST', '/owner/bookings/([^/]+)/check-in', (m) => Object.assign(byCode(m[1]), { status: 'CHECKED_IN', checkedInAt: Date.now() }));
on('POST', '/owner/bookings/([^/]+)/check-out', (m) => Object.assign(byCode(m[1]), { status: 'COMPLETED' }));
on('POST', '/owner/bookings/([^/]+)/mark-paid', (m) => Object.assign(byCode(m[1]), { paid: true }));
on('GET', '/owner/stats', () => ({ libraries: 1, approvedLibraries: 1, totalSeats: 28, bookingsToday: 14, checkedInNow: 6, revenueToday: 3420, occupancyPercent: 50, rating: 4.8, reviewCount: 3 }));
on('GET', '/owner/kyc', () => ({ ownerId: 101, status: 'VERIFIED', fullNameOnId: 'Demo Owner', aadhaarMasked: 'XXXX XXXX 1234', panNumber: 'ABCDE1234F', upiId: 'demo@upi', hasAadhaarFile: true, hasPanFile: true, hasUpiQr: true, submittedAt: now, verifiedAt: now }));
on('POST', '/owner/kyc', () => { throw err(400, 'Uploads are switched off in the demo. Log in to your real account to submit documents.'); });
on('POST', '/owner/libraries/(\\d+)/media', () => { throw err(400, 'Uploads are switched off in the demo.'); });
on('GET', '/owner/offers', () => state.offers);
on('POST', '/owner/offers', (_m, b) => {
  const o = { id: nextId++, ...b, code: String(b.code).toUpperCase(), usedCount: 0, expired: false };
  state.offers.unshift(o);
  return o;
});
on('PUT', '/owner/offers/(\\d+)', (m, b) => Object.assign(state.offers.find((o) => o.id === +m[1]), b));
on('DELETE', '/owner/offers/(\\d+)', (m) => ((state.offers = state.offers.filter((o) => o.id !== +m[1])), {}));
on('GET', '/owner/reviews', () => state.reviews);
on('POST', '/owner/reviews/([^/]+)/reply', (m, b) => Object.assign(state.reviews.find((r) => r.id === m[1]), { reply: b.text, repliedAt: Date.now() }));
on('GET', '/owner/libraries/(\\d+)/closures', () => state.closures);
on('POST', '/owner/libraries/(\\d+)/closures', (_m, b) => {
  const c = { id: nextId++, date: b.date, reason: b.reason || 'Closed' };
  state.closures.push(c);
  return c;
});
on('DELETE', '/owner/closures/(\\d+)', (m) => ((state.closures = state.closures.filter((c) => c.id !== +m[1])), {}));
const bank = { holderName: 'Demo Owner', bankName: 'Sample Bank', ifsc: 'SBIN0001234', accountMasked: 'XXXX XXXX 4821', saved: true };
on('GET', '/owner/bank', () => bank);
on('PUT', '/owner/bank', (_m, b) => Object.assign(bank, { holderName: b.holderName, bankName: b.bankName, ifsc: b.ifsc, accountMasked: 'XXXX XXXX ' + String(b.accountNumber).slice(-4) }));
on('GET', '/owner/earnings', () => ({
  commissionPercent: state.settings.commissionPercent, grossPaid: 48210, collectedByYou: 39400, collectedByReadNest: 8810, commission: 4821, netEarnings: 43389,
  unpaidAmount: 1890, refundsDue: 0, nextPayout: 2140, nextPayoutDate: day(5),
  weeks: [0, 1, 2, 3, 4].map((i) => ({ weekStart: day(-7 * i - 2), weekEnd: day(-7 * i + 4), bookings: 60 - i * 7, collectedByYou: 9800 - i * 900, collectedByReadNest: 2400 - i * 300, commission: 1220 - i * 120, payout: 1180 - i * 180, status: i ? 'SETTLED' : 'THIS_WEEK' })),
  bank,
}));
on('GET', '/owner/insights', () => ({
  daily: Array.from({ length: 14 }, (_, i) => ({ date: day(i - 13), bookings: [8, 11, 9, 14, 16, 12, 7, 10, 13, 15, 18, 14, 9, 14][i], revenue: [2100, 2900, 2400, 3600, 4200, 3100, 1800, 2600, 3300, 3900, 4700, 3600, 2300, 3420][i] })),
  bySlot: [{ label: 'Evening', value: 84 }, { label: 'Morning', value: 51 }, { label: 'Full day', value: 22 }, { label: 'Afternoon', value: 19 }],
  byPlan: [{ label: 'Single day', value: 150 }, { label: 'Week pass', value: 19 }, { label: 'Month pass', value: 7 }],
  zones: [{ zone: 'Silent hall', seats: 12, bookedToday: 9, percent: 75 }, { zone: 'Reading room', seats: 10, bookedToday: 4, percent: 40 }, { zone: 'Private cubicles', seats: 4, bookedToday: 4, percent: 100 }],
  checkInRate: 88, cancelRate: 9, uniqueStudents: 112, repeatStudents: 47, rating: 4.8, reviewCount: 3,
  tips: ['Evening is your busiest slot. Try +10% peak pricing for it in Pricing.', 'Private cubicles sell out — consider adding more.'],
}));

// admin
on('GET', '/admin/stats', () => ({ consumers: 1284, librarians: 46, admins: 2, librariesApproved: 38, librariesPending: 1, librariesRejected: 2, bookings: 9120, revenue: 1843000, openTickets: state.tickets.length || 2 }));
on('GET', '/admin/libraries', (_m, _b, p) => (p?.status === 'PENDING' ? [pending] : p?.status ? LIBS.map((l) => library(l)).filter((l) => l.status === p.status) : [pending, ...LIBS.map((l) => library(l))]));
on('POST', '/admin/libraries/(\\d+)/(approve|reject|suspend)', (m) => {
  const st = { approve: 'APPROVED', reject: 'REJECTED', suspend: 'SUSPENDED' }[m[2] as 'approve'];
  if (+m[1] === 4) pending.status = st;
  return +m[1] === 4 ? pending : { ...library(LIBS.find((l) => l.id === +m[1]) ?? LIBS[0]), status: st };
});
on('GET', '/admin/kyc/(\\d+)', (m) => ({ ownerId: +m[1], status: 'SUBMITTED', fullNameOnId: 'Sample Owner', aadhaarMasked: 'XXXX XXXX 9876', panNumber: 'ABCDE1234F', upiId: 'sample@upi', hasAadhaarFile: false, hasPanFile: false, hasUpiQr: false, submittedAt: now }));
on('POST', '/admin/kyc/(\\d+)/(verify|reject)', (m) => ({ ownerId: +m[1], status: m[2] === 'verify' ? 'VERIFIED' : 'REJECTED', hasAadhaarFile: false, hasPanFile: false, hasUpiQr: false }));
on('GET', '/admin/users', () => [
  { id: 'demo-student', role: 'CONSUMER', name: 'Demo Student', email: 'student@demo.readnest', city: 'Kolkata', active: true, createdAt: now, store: 'MongoDB' },
  { id: 's2', role: 'CONSUMER', name: 'Riya (sample)', email: 'riya@demo.readnest', city: 'Kolkata', active: true, createdAt: now - 9e8, store: 'MongoDB' },
  { id: '101', role: 'LIBRARIAN', name: 'Demo Owner', email: 'owner@demo.readnest', city: 'Kolkata', active: true, createdAt: now - 2e9, store: 'SQLite' },
  { id: '1', role: 'ADMIN', name: 'Demo Admin', email: 'admin@demo.readnest', city: 'Kolkata', active: true, createdAt: now - 3e9, store: 'SQLite' },
]);
on('PATCH', '/admin/users/(\\w+)/([^/]+)/active', () => ({ ok: true }));
on('GET', '/admin/tickets', () => state.tickets.length ? state.tickets : [{ id: 'k1', consumerId: 's2', consumerName: 'Riya (sample)', consumerEmail: 'riya@demo.readnest', category: 'REFUND', subject: 'Refund not received (sample)', bookingCode: 'RNDEMO01', libraryName: LIBS[1].name, status: 'OPEN', messages: [{ from: 'CONSUMER', name: 'Riya (sample)', text: 'I cancelled 8 hours before but have not got my refund.', at: now - 3e6 }], createdAt: now - 3e6, updatedAt: now - 3e6 }]);
on('POST', '/admin/tickets/([^/]+)/reply', (m, b) => ({ id: m[1], consumerId: 's2', consumerName: 'Riya (sample)', category: 'REFUND', subject: 'Refund not received (sample)', status: b.status ?? 'IN_PROGRESS', messages: [{ from: 'ADMIN', name: 'ReadNest support', text: b.text || 'Resolved', at: Date.now() }], createdAt: now, updatedAt: Date.now() }));
on('GET', '/admin/settings', () => state.settings);
on('PUT', '/admin/settings', (_m, b) => Object.assign(state.settings, b));
on('PATCH', '/admin/libraries/(\\d+)/(commission|boost)', (m) => library(LIBS.find((l) => l.id === +m[1]) ?? LIBS[0]));
const tx = (i: number, o: any = {}) => ({ bookingId: i, code: 'RNDEMO' + (10 + i), libraryName: LIBS[i % 3].name, studentName: ['Riya (sample)', 'Arjun (sample)', 'Sneha (sample)'][i % 3], date: day(-i), days: 1, amount: 180 + i * 15, commission: 18 + i, paymentMode: ['WALLET', 'PAY_AT_LIBRARY', 'UPI_QR'][i % 3], paid: true, status: 'COMPLETED', refundAmount: null, refundedAt: null, createdAt: now - i * 5e6, ...o });
let refunds = [tx(9, { status: 'CANCELLED', paymentMode: 'UPI_QR', refundAmount: 270, commission: 0 })];
on('GET', '/admin/transactions', () => Array.from({ length: 12 }, (_, i) => tx(i + 1)));
on('GET', '/admin/refunds', () => refunds);
on('POST', '/admin/refunds/(\\d+)/done', (m) => {
  const r = refunds.find((x) => x.bookingId === +m[1]);
  refunds = refunds.filter((x) => x.bookingId !== +m[1]);
  return { ...r, refundedAt: Date.now() };
});
const ALERTS = [
  { key: 'a1', severity: 'HIGH', type: 'Library', title: 'Sample: Study Nest Hub has 4 completed visits never marked paid', detail: 'Students checked in and out, but no payment was recorded.', link: '/a/approvals' },
  { key: 'a2', severity: 'MEDIUM', type: 'Student', title: 'Sample student cancelled 5 bookings', detail: 'In the last 30 days. Could be holding seats and releasing them late.', link: '/a/users' },
  { key: 'a3', severity: 'MEDIUM', type: 'Student', title: 'Sample student did not show up 3 times', detail: 'Booked seats that other students could have used.', link: '/a/users' },
];
on('GET', '/admin/alerts', () => ALERTS.map((a) => ({ ...a, actioned: state.alertsDone.includes(a.key), actionNote: state.alertsDone.includes(a.key) ? 'Demo Admin: reviewed' : null })));
on('POST', '/admin/alerts/action', (_m, b) => (state.alertsDone.push(b.key), { ok: true }));
on('GET', '/admin/ranking', () => LIBS.map((l, i) => ({ libraryId: l.id, name: l.name, city: 'Kolkata', rating: l.rating, reviews: l.reviews, bookings30: 120 - i * 30, checkInRate: 92 - i * 5, boost: i === 0 ? 1 : 0, commissionPercent: state.settings.commissionPercent, score: 88 - i * 9 })));
on('GET', '/admin/analytics', () => ({
  daily: Array.from({ length: 30 }, (_, i) => ({ date: day(i - 29), bookings: 40 + ((i * 13) % 35), gross: 9000 + ((i * 1700) % 7000), commission: 900 + ((i * 170) % 700) })),
  gross30: 412000, commission30: 41200, bookings30: 1680, newStudents30: 214,
  byCity: [{ label: 'Kolkata', value: 920 }, { label: 'Delhi', value: 410 }, { label: 'Bengaluru', value: 350 }],
  bySlot: [{ label: 'Evening', value: 720 }, { label: 'Morning', value: 510 }, { label: 'Full day', value: 300 }, { label: 'Afternoon', value: 150 }],
  byPayment: [{ label: 'At the desk', value: 900 }, { label: 'Wallet', value: 480 }, { label: 'UPI QR', value: 300 }],
  byPlan: [{ label: 'Single day', value: 1400 }, { label: 'Week pass', value: 210 }, { label: 'Month pass', value: 70 }],
}));
on('GET', '/admin/reports/(\\w+)', (m) => `report,${m[1]}\nThis is a demo report,sample data only\n`);

// ---------------------------------------------------------------- helpers + adapter
function find(id: number) {
  const b = state.bookings.find((x) => x.id === id);
  if (!b) throw err(404, 'Booking not found');
  return b;
}
function byCode(c: string) {
  const b = state.bookings.find((x) => x.code === decodeURIComponent(c).toUpperCase());
  if (!b) throw err(404, `No booking with code ${decodeURIComponent(c)} (try one from the list below)`);
  return b;
}
function err(status: number, message: string) {
  return Object.assign(new Error(message), { demoStatus: status });
}

const demoAdapter: AxiosAdapter = async (config: InternalAxiosRequestConfig) => {
  const method = (config.method ?? 'get').toUpperCase();
  const path = (config.url ?? '').replace(/^\/api/, '').split('?')[0];
  let body: any = config.data;
  if (typeof body === 'string') {
    try {
      body = JSON.parse(body);
    } catch {
      /* not JSON */
    }
  }
  await new Promise((r) => setTimeout(r, 120)); // feel like a real network call
  for (const [m, re, h] of routes) {
    const match = m === method ? path.match(re) : null;
    if (!match) continue;
    try {
      return { data: h(match, body ?? {}, config.params ?? {}), status: 200, statusText: 'OK', headers: {}, config };
    } catch (e: any) {
      const status = e.demoStatus ?? 500;
      const response = { data: { message: e.message }, status, statusText: 'Error', headers: {}, config };
      return Promise.reject(Object.assign(new Error(e.message), { isAxiosError: true, response, config }));
    }
  }
  // Anything not listed: harmless empty answer
  return { data: method === 'GET' ? [] : { ok: true }, status: 200, statusText: 'OK', headers: {}, config };
};

/** Called once in main.tsx: if this tab is in demo mode, answer all API calls from the demo data. */
export function installDemoIfActive() {
  if (isDemo()) api.defaults.adapter = demoAdapter;
}

/** Start the demo as one role. Uses only this tab's sessionStorage, then reloads into that role's home. */
export function startDemo(r: Role, path?: string) {
  sessionStorage.setItem(DEMO_KEY, r);
  sessionStorage.setItem('rn_demo_token', 'demo-' + r.toLowerCase());
  window.location.assign(path ?? (r === 'CONSUMER' ? '/c' : r === 'LIBRARIAN' ? '/o' : '/a'));
}

/** Leave the demo: forget the demo session and go back to the real start screen. */
export function exitDemo() {
  sessionStorage.removeItem(DEMO_KEY);
  sessionStorage.removeItem('rn_demo_token');
  window.location.assign('/welcome');
}
