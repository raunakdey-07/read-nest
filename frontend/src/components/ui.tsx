import { useEffect, useState, type ReactNode } from 'react';
import type { BookingStatus, LibraryStatus } from '../types';
import Icon from './Icon';

/** Small reusable pieces used on many pages. Styles come from apk.css (same look as the APK). */

export function Loader() {
  return (
    <div className="loader">
      <div className="spinner" />
    </div>
  );
}

export function Alert({ kind = 'error', children }: { kind?: 'error' | 'success' | 'info'; children: ReactNode }) {
  if (!children) return null;
  return <div className={`alert ${kind}`}>{children}</div>;
}

/** icon can be an Icon name ("book") or an emoji ("📭"). */
export function Empty({ icon = 'book', title, children }: { icon?: string; title: string; children?: ReactNode }) {
  const isEmoji = /[^\x00-\x7F]/.test(icon);
  return (
    <div className="empty">
      {isEmoji ? <div className="big">{icon}</div> : <Icon name={icon} size={46} />}
      <h3>{title}</h3>
      {children && <div className="sm mt8">{children}</div>}
    </div>
  );
}

export function PageHeader({ title, subtitle, right, back }: { title: ReactNode; subtitle?: string; right?: ReactNode; back?: () => void }) {
  return (
    <div className="row" style={{ marginBottom: 14, alignItems: 'flex-start' }}>
      {back && (
        <button className="icon-btn flat" onClick={back} aria-label="Back">
          <Icon name="chev-l" />
        </button>
      )}
      <div className="grow">
        <h1>{title}</h1>
        {subtitle && <p className="mut sm mt8">{subtitle}</p>}
      </div>
      {right}
    </div>
  );
}

export function StatusPill({ status }: { status: BookingStatus | LibraryStatus }) {
  const map: Record<string, [string, string]> = {
    CONFIRMED: ['blue', 'Upcoming'],
    CHECKED_IN: ['ok', 'Checked in'],
    COMPLETED: ['', 'Completed'],
    CANCELLED: ['bad', 'Cancelled'],
    PENDING: ['warn', 'Pending approval'],
    APPROVED: ['ok', 'Live'],
    REJECTED: ['bad', 'Rejected'],
    SUSPENDED: ['bad', 'Suspended'],
  };
  const [cls, label] = map[status] ?? ['', status];
  return <span className={`pill ${cls}`}>{label}</span>;
}

export function Stat({ label, value, color = 'c1', icon, sub }: { label: string; value: ReactNode; color?: string; icon?: string; sub?: ReactNode }) {
  return (
    <div className={`stat ${color}`}>
      <div className="row">
        <small className="grow">{label}</small>
        {icon && <Icon name={icon} size={16} style={{ opacity: 0.6 }} />}
      </div>
      <b>{value}</b>
      {sub && <small style={{ marginTop: 2 }}>{sub}</small>}
    </div>
  );
}

/** ★★★★☆ display. With onChange it becomes a picker (used for writing reviews). */
export function Stars({ value, size = 16, onChange }: { value: number; size?: number; onChange?: (v: number) => void }) {
  return (
    <span className="stars" style={{ fontSize: size }} role={onChange ? 'radiogroup' : undefined}>
      {[1, 2, 3, 4, 5].map((i) => (
        <span
          key={i}
          className={i <= Math.round(value) ? 'on' : ''}
          onClick={onChange ? () => onChange(i) : undefined}
          style={onChange ? { cursor: 'pointer' } : undefined}
          role={onChange ? 'radio' : undefined}
          aria-checked={onChange ? i === value : undefined}
        >
          ★
        </span>
      ))}
    </span>
  );
}

/** "★ 4.6 (12)" or "New" when nobody has reviewed yet. */
export function RatingBadge({ rating, count, compact }: { rating?: number | null; count: number; compact?: boolean }) {
  if (!rating || count === 0) return <span className="pill">New</span>;
  return (
    <span className="rate">
      <Icon name="star" fill /> {rating.toFixed(1)}
      {!compact && <span className="mut" style={{ fontWeight: 400 }}>({count})</span>}
    </span>
  );
}

/** Bottom sheet (centred card on desktop). Click outside or press Esc to close. */
export function Sheet({ open, onClose, title, children }: { open: boolean; onClose: () => void; title?: ReactNode; children: ReactNode }) {
  useEffect(() => {
    if (!open) return;
    const k = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', k);
    return () => window.removeEventListener('keydown', k);
  }, [open, onClose]);
  if (!open) return null;
  return (
    <div className="ov" onClick={onClose}>
      <div className="sheet" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <div className="grab" />
        {title && <h2>{title}</h2>}
        {children}
      </div>
    </div>
  );
}

/** iOS-style on/off switch. */
export function Switch({ checked, onChange, label }: { checked: boolean; onChange: (v: boolean) => void; label?: string }) {
  return (
    <span className="sw">
      <input type="checkbox" checked={checked} onChange={(e) => onChange(e.target.checked)} aria-label={label} />
      <i />
    </span>
  );
}

/** Vertical bar chart from plain numbers. */
export function Bars({ data, alt }: { data: { label: string; value: number; title?: string }[]; alt?: boolean }) {
  const max = Math.max(1, ...data.map((d) => d.value));
  return (
    <div className="bars">
      {data.map((d, i) => (
        <div key={i} title={d.title ?? `${d.label}: ${d.value}`}>
          <span>{d.value > 0 ? d.value : '\u00a0'}</span>
          <div className="bw"><i className={alt ? 'alt' : d.value === 0 ? 'mut' : ''} style={{ height: `${(d.value / max) * 100}%` }} /></div>
          <small>{d.label || '\u00a0'}</small>
        </div>
      ))}
    </div>
  );
}

/** Horizontal labelled bars ("Evening ███████ 12"). */
export function HBars({ data, format = (n) => String(n) }: { data: { label: string; value: number }[]; format?: (n: number) => string }) {
  const max = Math.max(1, ...data.map((d) => d.value));
  if (data.length === 0) return <p className="sm mut">No data yet</p>;
  return (
    <div>
      {data.map((d) => (
        <div key={d.label} className="hbar">
          <div className="row">
            <span className="grow">{d.label}</span>
            <b>{format(d.value)}</b>
          </div>
          <div className="t"><i style={{ width: `${(d.value / max) * 100}%` }} /></div>
        </div>
      ))}
    </div>
  );
}

/** Progress ring, e.g. study goal or occupancy. */
export function Ring({ percent, size = 96, stroke = 10, color = 'var(--ac)', children }: {
  percent: number; size?: number; stroke?: number; color?: string; children?: ReactNode;
}) {
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const p = Math.max(0, Math.min(100, percent));
  return (
    <div className="ring" style={{ width: size, height: size }}>
      <svg width={size} height={size} style={{ transform: 'rotate(-90deg)' }}>
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--gbtn)" strokeWidth={stroke} />
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke={color} strokeWidth={stroke} strokeLinecap="round"
          strokeDasharray={c} strokeDashoffset={c * (1 - p / 100)} style={{ transition: 'stroke-dashoffset .6s' }} />
      </svg>
      <b style={{ fontSize: size / 4.5 }}>{children ?? `${Math.round(p)}%`}</b>
    </div>
  );
}

// ---------- toast: call toast('Saved') from anywhere ----------
type ToastMsg = { text: string; kind: '' | 'ok' | 'bad'; id: number };
const listeners = new Set<(t: ToastMsg) => void>();
export function toast(text: string, kind: '' | 'ok' | 'bad' = '') {
  const t = { text, kind, id: Date.now() };
  listeners.forEach((l) => l(t));
}
export function ToastHost() {
  const [t, setT] = useState<ToastMsg | null>(null);
  useEffect(() => {
    const l = (m: ToastMsg) => setT(m);
    listeners.add(l);
    return () => {
      listeners.delete(l);
    };
  }, []);
  useEffect(() => {
    if (!t) return;
    const h = setTimeout(() => setT(null), 2600);
    return () => clearTimeout(h);
  }, [t]);
  if (!t) return null;
  return (
    <div className={`toast ${t.kind}`} role="status">
      <Icon name={t.kind === 'bad' ? 'alert' : 'check'} size={18} />
      {t.text}
    </div>
  );
}

/** Row in a settings/menu list: icon tile, title, subtitle, chevron. */
export function MenuItem({ icon, color = 'c1', title, sub, onClick, right }: {
  icon: string; color?: string; title: ReactNode; sub?: ReactNode; onClick?: () => void; right?: ReactNode;
}) {
  return (
    <div className="mi" onClick={onClick} role={onClick ? 'button' : undefined} tabIndex={onClick ? 0 : undefined}
      onKeyDown={(e) => onClick && (e.key === 'Enter' || e.key === ' ') && onClick()}>
      <span className={`ico-tile ${color}`}><Icon name={icon} size={18} /></span>
      <div className="grow">
        <b style={{ fontWeight: 500 }}>{title}</b>
        {sub && <div className="xs mut">{sub}</div>}
      </div>
      {right ?? (onClick && <Icon name="chev-r" className="ch" size={18} />)}
    </div>
  );
}
