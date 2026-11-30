import type { CSSProperties } from 'react';
import type { Role, Slot } from '../types';

export const SLOTS: { key: Slot; label: string; time: string; start: number; end: number; hours: number }[] = [
  { key: 'MORNING', label: 'Morning', time: '6 AM – 12 PM', start: 6, end: 12, hours: 6 },
  { key: 'AFTERNOON', label: 'Afternoon', time: '12 – 5 PM', start: 12, end: 17, hours: 5 },
  { key: 'EVENING', label: 'Evening', time: '5 – 10 PM', start: 17, end: 22, hours: 5 },
  { key: 'FULL_DAY', label: 'Full day', time: '6 AM – 10 PM', start: 6, end: 22, hours: 16 },
];

export const AMENITIES: { key: string; label: string; icon: string; ico: string }[] = [
  { key: 'wifi', label: 'Wi-Fi', icon: '📶', ico: 'wifi' },
  { key: 'ac', label: 'AC', icon: '❄️', ico: 'wind' },
  { key: 'power', label: 'Power outlets', icon: '🔌', ico: 'zap' },
  { key: 'silent', label: 'Silent zone', icon: '🤫', ico: 'mute' },
  { key: 'locker', label: 'Lockers', icon: '🔒', ico: 'lock' },
  { key: 'water', label: 'Drinking water', icon: '💧', ico: 'drop' },
  { key: 'coffee', label: 'Tea & coffee', icon: '☕', ico: 'coffee' },
  { key: 'print', label: 'Printing', icon: '🖨️', ico: 'print' },
  { key: 'cctv', label: 'CCTV', icon: '📹', ico: 'eye' },
  { key: 'parking', label: 'Parking', icon: '🅿️', ico: 'nav' },
];

export const amenityLabel = (k: string) => AMENITIES.find((a) => a.key === k) ?? { key: k, label: k, icon: '•', ico: 'check' };

export const ROLE_LABEL: Record<Role, string> = {
  CONSUMER: 'Student',
  LIBRARIAN: 'Librarian',
  ADMIN: 'Admin',
};

/** Where each role lands after login - this is how the whole interface changes per role. */
export const homeFor = (role: Role) => (role === 'CONSUMER' ? '/c' : role === 'LIBRARIAN' ? '/o' : '/a');

export const inr = (n: number) => '₹' + Math.round(n).toLocaleString('en-IN');

/** Today's date as "2026-11-03" in the user's own timezone (toISOString would use UTC). */
export function todayISO(offsetDays = 0): string {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function fdate(iso: string): string {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' });
}

export function slotEnded(dateIso: string, slot: Slot): boolean {
  if (dateIso !== todayISO()) return dateIso < todayISO();
  const s = SLOTS.find((x) => x.key === slot)!;
  return new Date().getHours() >= s.end;
}

/** Same formula as the Java BookingService.price() - the server is still the source of truth. */
export function estimatePrice(pricePerHour: number, multiplier: number, slot: Slot): number {
  const s = SLOTS.find((x) => x.key === slot)!;
  let p = pricePerHour * s.hours * multiplier;
  if (slot === 'FULL_DAY') p *= 0.8;
  return Math.round(p);
}

export const initials = (name: string) =>
  name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0]).join('').toUpperCase();

const COVERS = [
  ['#5b63d8', '#9fa6f5'], ['#00796b', '#4fb3a5'], ['#e4574b', '#f39a8f'],
  ['#c98a00', '#f0c060'], ['#2b6cb0', '#7fb0e6'], ['#7b4fd1', '#b49ae9'],
];
/** A colourful gradient per library until real photos are added. */
export function coverStyle(id: number): CSSProperties {
  const [a, b] = COVERS[id % COVERS.length];
  return { background: `linear-gradient(135deg, ${a}, ${b})` };
}

export const googleMapsDirections = (lat: number, lng: number) =>
  `https://www.google.com/maps/dir/?api=1&destination=${lat},${lng}`;

/** "just now", "5 min ago", "3 h ago", "2 d ago", then the date. */
export function timeAgo(ms: number): string {
  const s = Math.max(0, (Date.now() - ms) / 1000);
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  if (s < 86400 * 7) return `${Math.floor(s / 86400)} d ago`;
  return new Date(ms).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
}

/** Day pass / week pass / month pass - the three plans a student can pick. */
export const PLANS: { days: 1 | 7 | 30; label: string; short: string }[] = [
  { days: 1, label: 'Single day', short: '1 day' },
  { days: 7, label: 'Week pass', short: '7 days' },
  { days: 30, label: 'Month pass', short: '30 days' },
];

/** Discount % the library gives for a plan. */
export const planDiscount = (lib: { weekDiscount: number; monthDiscount: number }, days: number) =>
  days === 30 ? lib.monthDiscount : days === 7 ? lib.weekDiscount : 0;

/** "3 Nov" or "3 Nov – 9 Nov" for passes. */
export function dateRange(date: string, endDate?: string | null): string {
  const f = (iso: string) => new Date(iso + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
  return !endDate || endDate === date ? fdate(date) : `${f(date)} – ${f(endDate)}`;
}

/** "Open now · 6 AM – 10 PM" style info for a library. */
export function openInfo(l: { open24x7: boolean; openTime?: string | null; closeTime?: string | null }): { open: boolean; text: string } {
  if (l.open24x7) return { open: true, text: 'Open 24×7' };
  const o = l.openTime ?? '06:00';
  const c = l.closeTime ?? '22:00';
  const now = new Date();
  const hm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  const open = hm >= o && hm < c;
  const f = (t: string) => {
    const [h, m] = t.split(':').map(Number);
    return `${h % 12 || 12}${m ? ':' + String(m).padStart(2, '0') : ''} ${h < 12 ? 'AM' : 'PM'}`;
  };
  return { open, text: `${open ? 'Open now' : 'Closed now'} · ${f(o)} – ${f(c)}` };
}

/** The slot that is on now (or next) today - used for "Today · Evening" live availability. */
export function currentSlot(): Slot {
  const h = new Date().getHours();
  if (h < 11) return 'MORNING';
  if (h < 16) return 'AFTERNOON';
  return 'EVENING';
}

export const greeting = () => {
  const h = new Date().getHours();
  return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening';
};

/** Big Indian cities for the "Choose your city" sheet. */
export const CITIES: { name: string; lat: number; lng: number }[] = [
  { name: 'Kolkata', lat: 22.5726, lng: 88.3639 },
  { name: 'Delhi', lat: 28.6139, lng: 77.209 },
  { name: 'Mumbai', lat: 19.076, lng: 72.8777 },
  { name: 'Bengaluru', lat: 12.9716, lng: 77.5946 },
  { name: 'Chennai', lat: 13.0827, lng: 80.2707 },
  { name: 'Hyderabad', lat: 17.385, lng: 78.4867 },
  { name: 'Pune', lat: 18.5204, lng: 73.8567 },
  { name: 'Patna', lat: 25.5941, lng: 85.1376 },
  { name: 'Jaipur', lat: 26.9124, lng: 75.7873 },
  { name: 'Lucknow', lat: 26.8467, lng: 80.9462 },
];

/** Download any text (CSV) as a file in the browser. */
export function downloadText(name: string, text: string, type = 'text/csv') {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
