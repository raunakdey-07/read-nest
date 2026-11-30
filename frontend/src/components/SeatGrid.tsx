import type { SeatLiveStatus } from '../types';
import Icon from './Icon';

/** Any seat-like object works: student availability (Seat) or the owner's live layout (SeatStatus). */
export interface GridSeat {
  id: number;
  label: string;
  type: string;
  active: boolean;
  zone?: string | null;
  priceMultiplier?: number;
  booked?: boolean;
  status?: SeatLiveStatus;
  consumerName?: string | null;
}

interface Props<T extends GridSeat> {
  seats: T[];
  selectedId?: number | null;
  onSelect?: (seat: T) => void;
  /** Owner mode: every seat is clickable and shows live status (booked / checked in). */
  ownerMode?: boolean;
  /** Owner edit mode: seats in this set get an outline. */
  picked?: Set<number>;
}

const TYPE_CLASS: Record<string, string> = { CUBICLE: 'cubicle', WOMEN: 'women', POWER: 'pw', STANDARD: '' };

/** APK-style seat map: one block per zone, rows by the label letter (A1, A2 … B1), an aisle in the middle. */
export default function SeatGrid<T extends GridSeat>({ seats, selectedId, onSelect, ownerMode, picked }: Props<T>) {
  const zones = new Map<string, T[]>();
  for (const s of seats) {
    const z = s.zone || 'Main hall';
    if (!zones.has(z)) zones.set(z, []);
    zones.get(z)!.push(s);
  }
  const num = (label: string) => parseInt(label.replace(/\D/g, ''), 10) || 0;

  return (
    <div>
      <div className="legend">
        <span><i className="seat" />Free</span>
        {ownerMode ? (
          <>
            <span><i className="seat booked-o" />Booked</span>
            <span><i className="seat in-o" />Checked in</span>
            <span><i className="seat off-o" />Off</span>
          </>
        ) : (
          <>
            <span><i className="seat sel" />Selected</span>
            <span><i className="seat t" />Taken</span>
          </>
        )}
        <span><i className="seat pw" />Power desk</span>
        <span><i className="seat cubicle" />Cubicle</span>
        <span><i className="seat women" />Women</span>
      </div>

      {seats.length === 0 && <div className="smap"><p className="center mut sm">No seats yet.</p></div>}

      {[...zones.entries()].map(([zone, list]) => {
        const rows = new Map<string, T[]>();
        for (const s of list) {
          const r = s.label.replace(/[0-9]/g, '') || '?';
          if (!rows.has(r)) rows.set(r, []);
          rows.get(r)!.push(s);
        }
        const free = list.filter((s) => s.active && !s.booked && (!s.status || s.status === 'FREE')).length;
        return (
          <div className="zone" key={zone}>
            <div className="zh">
              <Icon name="grid" size={16} />
              <h3 className="grow">{zone}</h3>
              <span className="pill ok">{free} free</span>
            </div>
            <div className="smap">
              <div className="front">Front · entrance</div>
              {[...rows.entries()].map(([row, rl]) => {
                const sorted = [...rl].sort((a, b) => num(a.label) - num(b.label));
                const half = Math.ceil(sorted.length / 2);
                return (
                  <div className="srow" key={row}>
                    <span className="rl">{row}</span>
                    {sorted.map((s, i) => {
                      const taken = !ownerMode && (s.booked || !s.active);
                      const live = ownerMode
                        ? s.status === 'BOOKED' ? 'booked-o' : s.status === 'CHECKED_IN' ? 'in-o' : !s.active ? 'off-o' : ''
                        : '';
                      const cls = ['seat', TYPE_CLASS[s.type] ?? '', taken ? 't' : '', live,
                        s.id === selectedId ? 'sel' : '', picked?.has(s.id) ? 'picked' : ''].join(' ');
                      const who = s.consumerName ? ` · ${s.consumerName}` : '';
                      return (
                        <span key={s.id} style={{ display: 'contents' }}>
                          {i === half && sorted.length > 3 && <span className="aisle" />}
                          <button
                            className={cls}
                            disabled={taken || !onSelect}
                            onClick={() => onSelect?.(s)}
                            title={`${s.label} · ${s.type.toLowerCase()}${s.active ? '' : ' (off)'}${who}`}
                            aria-label={`Seat ${s.label}${taken ? ', taken' : ''}`}
                          >
                            {s.label}
                          </button>
                        </span>
                      );
                    })}
                  </div>
                );
              })}
            </div>
          </div>
        );
      })}
    </div>
  );
}
