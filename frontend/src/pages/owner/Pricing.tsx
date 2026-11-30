import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, toast } from '../../components/ui';
import type { Library, Seat, SeatType } from '../../types';
import { inr, SLOTS } from '../../utils/format';
import { toRequest } from './libraryRequest';

const TYPE_LABEL: Record<SeatType, string> = { STANDARD: 'Standard', POWER: 'Power desk', CUBICLE: 'Cubicle', WOMEN: 'Women only' };

/** Owner pricing: hourly rate, peak slot, weekends, pass discounts and seat-type multipliers. */
export default function Pricing() {
  const [lib, setLib] = useState<Library | null | undefined>(undefined);
  const [seats, setSeats] = useState<Seat[]>([]);
  const [p, setP] = useState({ pricePerHour: 40, peakSlot: 'EVENING', peakPercent: 0, weekendPercent: 0, weekDiscount: 10, monthDiscount: 20 });
  const [mult, setMult] = useState<Partial<Record<SeatType, number>>>({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    ownerApi.libraries().then((ls) => {
      const l = ls[0] ?? null;
      setLib(l);
      if (!l) return;
      setP({ pricePerHour: l.pricePerHour, peakSlot: l.peakSlot, peakPercent: l.peakPercent, weekendPercent: l.weekendPercent, weekDiscount: l.weekDiscount, monthDiscount: l.monthDiscount });
      ownerApi.seats(l.id).then((s) => {
        setSeats(s);
        const m: Partial<Record<SeatType, number>> = {};
        for (const x of s) if (m[x.type] == null) m[x.type] = x.priceMultiplier;
        setMult(m);
      });
    }).catch((e) => setError(errMsg(e)));
  }, []);

  if (lib === undefined) return error ? <Alert>{error}</Alert> : <Loader />;
  if (lib === null) return <Empty icon="percent" title="Add your library first"><Link to="/o/libraries" className="btn btn-primary mt12">Set up</Link></Empty>;

  const save = async () => {
    setBusy(true);
    try {
      const updated = await ownerApi.update(lib.id, { ...toRequest(lib), ...p });
      setLib(updated);
      // seat-type multipliers: one bulk update per type that changed
      for (const [type, m] of Object.entries(mult) as [SeatType, number][]) {
        const ids = seats.filter((s) => s.type === type && s.priceMultiplier !== m).map((s) => s.id);
        if (ids.length) setSeats(await ownerApi.bulkSeats(lib.id, { seatIds: ids, priceMultiplier: m }));
      }
      toast('Prices saved', 'ok');
    } catch (e) {
      toast(errMsg(e), 'bad');
    } finally {
      setBusy(false);
    }
  };

  const example = (slot: string, weekend: boolean) => {
    const s = SLOTS.find((x) => x.key === slot)!;
    let v = p.pricePerHour * s.hours * (slot === 'FULL_DAY' ? 0.8 : 1);
    if (slot === p.peakSlot) v *= 1 + p.peakPercent / 100;
    if (weekend) v *= 1 + p.weekendPercent / 100;
    return inr(v);
  };
  const types = Object.keys(mult) as SeatType[];

  return (
    <div className="narrow">
      <PageHeader title="Plans & pricing" subtitle="Students always see the final price before they pay" />

      <div className="card">
        <label className="field"><span>Base price per hour (₹)</span>
          <input type="number" min={1} max={5000} value={p.pricePerHour} onChange={(e) => setP({ ...p, pricePerHour: Number(e.target.value) })} />
        </label>
        <p className="hint">Full-day slot (16 h) automatically gets 20% off.</p>
      </div>

      <div className="sec"><Icon name="trend" size={18} /><h2>Peak pricing</h2></div>
      <div className="card">
        <b className="sm">Busy slot</b>
        <div className="chips mt8">
          {SLOTS.filter((s) => s.key !== 'FULL_DAY').map((s) => (
            <button key={s.key} className={`chip ${p.peakSlot === s.key ? 'on' : ''}`} onClick={() => setP({ ...p, peakSlot: s.key })}>{s.label}</button>
          ))}
        </div>
        <div className="rng mt12"><span className="sm" style={{ width: 120 }}>Extra for peak</span>
          <input type="range" min={0} max={50} step={5} value={p.peakPercent} onChange={(e) => setP({ ...p, peakPercent: Number(e.target.value) })} />
          <b style={{ width: 48, textAlign: 'right' }}>+{p.peakPercent}%</b>
        </div>
        <div className="rng mt12"><span className="sm" style={{ width: 120 }}>Weekends</span>
          <input type="range" min={0} max={50} step={5} value={p.weekendPercent} onChange={(e) => setP({ ...p, weekendPercent: Number(e.target.value) })} />
          <b style={{ width: 48, textAlign: 'right' }}>+{p.weekendPercent}%</b>
        </div>
      </div>

      <div className="sec"><Icon name="gift" size={18} /><h2>Plan discounts</h2></div>
      <div className="card">
        <div className="rng"><span className="sm" style={{ width: 120 }}>7-day pass</span>
          <input type="range" min={0} max={60} step={5} value={p.weekDiscount} onChange={(e) => setP({ ...p, weekDiscount: Number(e.target.value) })} />
          <b style={{ width: 48, textAlign: 'right' }}>−{p.weekDiscount}%</b>
        </div>
        <div className="rng mt12"><span className="sm" style={{ width: 120 }}>30-day pass</span>
          <input type="range" min={0} max={70} step={5} value={p.monthDiscount} onChange={(e) => setP({ ...p, monthDiscount: Number(e.target.value) })} />
          <b style={{ width: 48, textAlign: 'right' }}>−{p.monthDiscount}%</b>
        </div>
      </div>

      {types.length > 0 && (
        <>
          <div className="sec"><Icon name="grid" size={18} /><h2>Seat-type multipliers</h2></div>
          <div className="card">
            {types.map((t) => (
              <div key={t} className="rng" style={{ marginBottom: 10 }}>
                <span className="sm" style={{ width: 120 }}>{TYPE_LABEL[t]} <span className="mut">({seats.filter((s) => s.type === t).length})</span></span>
                <input type="range" min={0.5} max={3} step={0.1} value={mult[t]} onChange={(e) => setMult({ ...mult, [t]: Number(e.target.value) })} />
                <b style={{ width: 48, textAlign: 'right' }}>×{mult[t]?.toFixed(1)}</b>
              </div>
            ))}
            <p className="hint">A cubicle at ×1.5 costs 50% more than a standard seat.</p>
          </div>
        </>
      )}

      <div className="sec"><h2>What students pay (standard seat)</h2></div>
      <div className="card" style={{ padding: '6px 14px' }}>
        <table className="tbl">
          <thead><tr><th>Slot</th><th>Weekday</th><th>Weekend</th></tr></thead>
          <tbody>
            {SLOTS.map((s) => (
              <tr key={s.key}><td>{s.label}{s.key === p.peakSlot && p.peakPercent > 0 ? ' · peak' : ''}</td><td>{example(s.key, false)}</td><td>{example(s.key, true)}</td></tr>
            ))}
          </tbody>
        </table>
      </div>

      <button className="btn-primary btn-block btn-lg mt16" onClick={save} disabled={busy}>{busy ? 'Saving…' : 'Save prices'}</button>
    </div>
  );
}
