import { afterEach, describe, expect, it, vi } from 'vitest';
import { CITIES, PLANS, SLOTS, currentSlot, greeting, initials, openInfo, estimatePrice, todayISO } from './format';
import { cloudPuff, duskScene, skyScene } from './scenery';

/** More frontend unit tests (npm test). Names start with the matching ID in the test-case sheet. */
describe('time slots and plans', () => {
  afterEach(() => vi.useRealTimers());

  it('TC-BKG-009 · slots match the server: 6-12, 12-17, 17-22, full day 6-22 (16 h)', () => {
    const byKey = Object.fromEntries(SLOTS.map((s) => [s.key, s]));
    expect([byKey.MORNING.start, byKey.MORNING.end, byKey.MORNING.hours]).toEqual([6, 12, 6]);
    expect([byKey.AFTERNOON.start, byKey.AFTERNOON.end, byKey.AFTERNOON.hours]).toEqual([12, 17, 5]);
    expect([byKey.EVENING.start, byKey.EVENING.end, byKey.EVENING.hours]).toEqual([17, 22, 5]);
    expect(byKey.FULL_DAY.hours).toBe(16);
  });

  it('TC-BKG-010 · seat multiplier changes the estimate (Rs 40/h, Morning, x1.5 = Rs 360)', () => {
    expect(estimatePrice(40, 1, 'MORNING')).toBe(240);
    expect(estimatePrice(40, 1.5, 'MORNING')).toBe(360);
    expect(estimatePrice(40, 1, 'FULL_DAY')).toBe(512);
  });

  it('TC-BKG-008 · only 1-day, 7-day and 30-day plans exist', () => {
    expect(PLANS.map((p) => p.days)).toEqual([1, 7, 30]);
  });

  it('TC-EXP-017 · the live slot follows the clock', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 9, 0));
    expect(currentSlot()).toBe('MORNING');
    vi.setSystemTime(new Date(2026, 10, 23, 13, 0));
    expect(currentSlot()).toBe('AFTERNOON');
    vi.setSystemTime(new Date(2026, 10, 23, 19, 0));
    expect(currentSlot()).toBe('EVENING');
  });

  it('TC-EXP-017 · today\'s date uses the local day, also just after midnight', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 0, 30));
    expect(todayISO()).toBe('2026-11-23');
    expect(todayISO(1)).toBe('2026-11-24');
    expect(todayISO(-1)).toBe('2026-11-22');
  });
});

describe('labels and greetings', () => {
  afterEach(() => vi.useRealTimers());

  it('TC-UI-001 · initials for avatars', () => {
    expect(initials('Riya Das')).toBe('RD');
    expect(initials('  priya  ')).toBe('P');
    expect(initials('Anil Kumar Sharma')).toBe('AK');
  });

  it('TC-UI-001 · greeting by time of day', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 8, 0));
    expect(greeting()).toBe('Good morning');
    vi.setSystemTime(new Date(2026, 10, 23, 14, 0));
    expect(greeting()).toBe('Good afternoon');
    vi.setSystemTime(new Date(2026, 10, 23, 20, 0));
    expect(greeting()).toBe('Good evening');
  });

  it('TC-LIB-001 · opening hours text', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 10, 23, 10, 0));
    expect(openInfo({ open24x7: false, openTime: '06:00', closeTime: '22:00' }).text).toBe('Open now · 6 AM – 10 PM');
    expect(openInfo({ open24x7: true }).text).toBe('Open 24×7');
  });

  it('TC-EXP-003 · city list has Kolkata with real coordinates', () => {
    const k = CITIES.find((c) => c.name === 'Kolkata');
    expect(k).toBeDefined();
    expect(k!.lat).toBeCloseTo(22.57, 1);
    expect(k!.lng).toBeCloseTo(88.36, 1);
  });
});

describe('scenery', () => {
  it('TC-UI-001 · intro / welcome / Explore scenes are inline SVG images (nothing downloaded)', () => {
    for (const s of [duskScene(), skyScene(), cloudPuff()]) {
      expect(s.startsWith('data:image/svg+xml')).toBe(true);
      expect(decodeURIComponent(s)).toContain('<svg');
      expect(s.length).toBeLessThan(200_000);
    }
  });

  it('TC-UI-001 · the same seed draws the same scene (no flicker between renders)', () => {
    expect(duskScene(7)).toBe(duskScene(7));
    expect(duskScene(7)).not.toBe(duskScene(8));
  });
});
