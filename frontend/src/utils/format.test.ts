import { afterEach, describe, expect, it, vi } from 'vitest';
import { dateRange, estimatePrice, homeFor, inr, openInfo, planDiscount, slotEnded, timeAgo, todayISO } from './format';

/** Frontend helpers. Run with:  npm test */
describe('format helpers', () => {
  afterEach(() => vi.useRealTimers());

  it('formats rupees the Indian way', () => {
    expect(inr(1250)).toBe('₹1,250');
    expect(inr(125000)).toBe('₹1,25,000');
    expect(inr(99.6)).toBe('₹100');
  });

  it('sends each role to its own home', () => {
    expect(homeFor('CONSUMER')).toBe('/c');
    expect(homeFor('LIBRARIAN')).toBe('/o');
    expect(homeFor('ADMIN')).toBe('/a');
  });

  it('gives pass discounts only for 7 and 30 days', () => {
    const lib = { weekDiscount: 10, monthDiscount: 20 };
    expect(planDiscount(lib, 1)).toBe(0);
    expect(planDiscount(lib, 7)).toBe(10);
    expect(planDiscount(lib, 30)).toBe(20);
  });

  it('estimates the same price as the server for a plain seat', () => {
    expect(estimatePrice(50, 1, 'EVENING')).toBe(250);
    expect(estimatePrice(50, 1, 'FULL_DAY')).toBe(640);
  });

  it('shows one date for a day booking and a range for a pass', () => {
    expect(dateRange('2026-11-23', '2026-11-23')).not.toContain('–');
    expect(dateRange('2026-11-23', '2026-11-29')).toContain('–');
  });

  it('knows when a slot is over for today', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 18, 0));              // 6 PM
    expect(todayISO()).toBe('2026-11-23');
    expect(slotEnded('2026-11-23', 'MORNING')).toBe(true);
    expect(slotEnded('2026-11-23', 'EVENING')).toBe(false);
    expect(slotEnded('2026-11-24', 'MORNING')).toBe(false);
  });

  it('says open or closed from opening hours', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 23, 0));
    expect(openInfo({ open24x7: false, openTime: '06:00', closeTime: '22:00' }).open).toBe(false);
    expect(openInfo({ open24x7: true }).open).toBe(true);
  });

  it('writes friendly relative times', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 12, 0));
    expect(timeAgo(Date.now() - 30_000)).toBe('just now');
    expect(timeAgo(Date.now() - 5 * 60_000)).toBe('5 min ago');
  });
});
