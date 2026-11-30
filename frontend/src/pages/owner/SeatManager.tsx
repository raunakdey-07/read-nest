import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import SeatGrid from '../../components/SeatGrid';
import { Alert, Empty, Loader, PageHeader, Sheet, Stat, toast } from '../../components/ui';
import type { Library, SeatStatus, SeatType, Slot } from '../../types';
import { currentSlot, SLOTS, todayISO } from '../../utils/format';

const TYPES: { key: SeatType; label: string }[] = [
  { key: 'STANDARD', label: 'Standard' },
  { key: 'POWER', label: 'Power desk' },
  { key: 'CUBICLE', label: 'Cubicle' },
  { key: 'WOMEN', label: 'Women only' },
];

/** Owner "Seats" tab: finds the owner's one library and opens its seat manager. */
export function OwnerSeats() {
  const [lib, setLib] = useState<Library | null | undefined>(undefined);
  useEffect(() => {
    ownerApi.libraries().then((l) => setLib(l[0] ?? null)).catch(() => setLib(null));
  }, []);
  if (lib === undefined) return <Loader />;
  if (lib === null) {
    return (
      <Empty icon="grid" title="Add your library first">
        <Link to="/o/libraries" className="btn btn-primary mt12">Set up my library</Link>
      </Empty>
    );
  }
  return <SeatManager libraryId={String(lib.id)} />;
}

/**
 * Librarian seat screen:
 *  - LIVE layout: booked (blue) and checked-in (green) seats for any date + slot, refreshed every 15 s
 *  - Edit mode: tap seats to select them, then set zone / type / price, switch on-off or delete
 *  - Add new blocks of seats into a zone
 */
export default function SeatManager({ libraryId }: { libraryId?: string }) {
  const params = useParams();
  const id = libraryId ?? params.id ?? '';
  const [lib, setLib] = useState<Library | null>(null);
  const [seats, setSeats] = useState<SeatStatus[] | null>(null);
  const [date, setDate] = useState(todayISO());
  const [slot, setSlot] = useState<Slot>(currentSlot());
  const [edit, setEdit] = useState(false);
  const [picked, setPicked] = useState<Set<number>>(new Set());
  const [info, setInfo] = useState<SeatStatus | null>(null);
  const [genOpen, setGenOpen] = useState(false);
  const [gen, setGen] = useState({ rowStart: 'A', rows: 4, cols: 6, type: 'STANDARD' as SeatType, priceMultiplier: 1, zone: 'Silent hall' });
  const [bulk, setBulk] = useState({ zone: '', type: '' as SeatType | '', price: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    ownerApi.occupancy(id, date, slot).then(setSeats).catch((e) => setError(errMsg(e)));
  }, [id, date, slot]);

  useEffect(() => {
    ownerApi.library(id).then(setLib).catch((e) => setError(errMsg(e)));
  }, [id]);

  useEffect(() => {
    load();
    if (edit) return;
    const t = setInterval(load, 15000);
    return () => clearInterval(t);
  }, [load, edit]);

  const run = async (fn: () => Promise<unknown>, ok: string) => {
    setBusy(true);
    setError('');
    try {
      await fn();
      toast(ok, 'ok');
      load();
    } catch (e) {
      toast(errMsg(e), 'bad');
    } finally {
      setBusy(false);
    }
  };

  const generate = (e: FormEvent) => {
    e.preventDefault();
    run(() => ownerApi.generateSeats(id, gen), 'Seats added').then(() => setGenOpen(false));
  };

  const tap = (s: SeatStatus) => {
    if (!edit) {
      setInfo(s);
      return;
    }
    setPicked((p) => {
      const n = new Set(p);
      if (n.has(s.id)) n.delete(s.id);
      else n.add(s.id);
      return n;
    });
  };
  const ids = [...picked];
  const applyBulk = () =>
    run(() => ownerApi.bulkSeats(id, {
      seatIds: ids,
      zone: bulk.zone.trim() || undefined,
      type: bulk.type || undefined,
      priceMultiplier: bulk.price ? Number(bulk.price) : undefined,
    }), `${ids.length} seats updated`).then(() => setBulk({ zone: '', type: '', price: '' }));

  if (!seats) return error ? <Alert>{error}</Alert> : <Loader />;
  const booked = seats.filter((s) => s.status === 'BOOKED').length;
  const inNow = seats.filter((s) => s.status === 'CHECKED_IN').length;
  const free = seats.filter((s) => s.status === 'FREE').length;
  const zones = [...new Set(seats.map((s) => s.zone))];

  return (
    <div>
      <PageHeader
        title="Seat layout"
        subtitle={lib ? `${lib.name} · live, refreshes every 15 s` : undefined}
        right={
          <div className="row">
            <button className={edit ? 'btn-primary btn-sm' : 'btn-ghost btn-sm'} onClick={() => { setEdit(!edit); setPicked(new Set()); }}>
              <Icon name="edit" size={14} /> {edit ? 'Done' : 'Edit'}
            </button>
            <button className="btn-sm" onClick={() => setGenOpen(true)}><Icon name="plus" size={14} /> Add seats</button>
          </div>
        }
      />
      <Alert>{error}</Alert>

      <div className="stats4 wide">
        <Stat label="Free" value={free} color="c3" />
        <Stat label="Booked" value={booked} color="c6" />
        <Stat label="Checked in" value={inNow} color="c2" />
        <Stat label="Zones" value={zones.length} color="c1" />
      </div>

      {!edit && (
        <>
          <div className="row wrap mt16" style={{ gap: 8 }}>
            <input type="date" value={date} onChange={(e) => setDate(e.target.value)} style={{ maxWidth: 180 }} aria-label="Date" />
            <div className="chips" style={{ margin: 0, padding: 0 }}>
              {SLOTS.map((s) => (
                <button key={s.key} className={`chip ${slot === s.key ? 'on' : ''}`} onClick={() => setSlot(s.key)}>{s.label}</button>
              ))}
            </div>
            <span className="row xs mut"><span className="live" /> Live</span>
          </div>
        </>
      )}
      {edit && (
        <div className="banner mt16">
          <Icon name="info" />
          <div className="sm grow">Tap seats to select them ({picked.size} selected). Then change their zone, type or price below.</div>
          {seats.length > 0 && (
            <button className="btn-sm btn-ghost" onClick={() => setPicked(picked.size === seats.length ? new Set() : new Set(seats.map((s) => s.id)))}>
              {picked.size === seats.length ? 'None' : 'All'}
            </button>
          )}
        </div>
      )}

      <div className="mt12">
        <SeatGrid seats={seats} ownerMode onSelect={tap} picked={edit ? picked : undefined} />
      </div>

      {edit && picked.size > 0 && (
        <div className="card mt16" style={{ position: 'sticky', bottom: 100, zIndex: 20 }}>
          <b>{picked.size} seat{picked.size > 1 ? 's' : ''} selected</b>
          <div className="grid3 mt12">
            <label className="field" style={{ margin: 0 }}><span>Move to zone</span>
              <input list="zones" placeholder="e.g. Silent hall" value={bulk.zone} onChange={(e) => setBulk({ ...bulk, zone: e.target.value })} />
              <datalist id="zones">{zones.map((z) => <option key={z} value={z} />)}</datalist>
            </label>
            <label className="field" style={{ margin: 0 }}><span>Seat type</span>
              <select value={bulk.type} onChange={(e) => setBulk({ ...bulk, type: e.target.value as SeatType })}>
                <option value="">Keep</option>
                {TYPES.map((t) => <option key={t.key} value={t.key}>{t.label}</option>)}
              </select>
            </label>
            <label className="field" style={{ margin: 0 }}><span>Price ×</span>
              <input type="number" step="0.1" min="0.5" max="3" placeholder="1.0" value={bulk.price} onChange={(e) => setBulk({ ...bulk, price: e.target.value })} />
            </label>
          </div>
          <div className="row wrap mt12" style={{ gap: 8 }}>
            <button className="btn-primary grow" disabled={busy || (!bulk.zone && !bulk.type && !bulk.price)} onClick={applyBulk}>Apply changes</button>
            <button className="btn-ghost" disabled={busy} onClick={() => run(() => ownerApi.bulkSeats(id, { seatIds: ids, active: true }), 'Switched on')}>On</button>
            <button className="btn-ghost" disabled={busy} onClick={() => run(() => ownerApi.bulkSeats(id, { seatIds: ids, active: false }), 'Switched off')}>Off</button>
            <button className="btn-danger" disabled={busy} onClick={() => {
              if (window.confirm(`Delete ${ids.length} seats? Seats that were ever booked are switched off instead.`)) {
                run(() => ownerApi.deleteSeats(id, ids), 'Seats removed').then(() => setPicked(new Set()));
              }
            }}><Icon name="trash" size={15} /></button>
          </div>
        </div>
      )}

      <Sheet open={info != null} onClose={() => setInfo(null)} title={info ? `Seat ${info.label}` : ''}>
        {info && (
          <>
            <div className="kv"><span className="mut">Zone</span><b>{info.zone}</b></div>
            <div className="kv"><span className="mut">Type</span><b>{info.type.toLowerCase()} · price ×{info.priceMultiplier}</b></div>
            <div className="kv"><span className="mut">Status</span><b>{info.status.replace('_', ' ').toLowerCase()}</b></div>
            {info.consumerName && <div className="kv"><span className="mut">Student</span><b>{info.consumerName}</b></div>}
            {info.code && <div className="kv"><span className="mut">Booking</span><b>{info.code} · {info.slotLabel}</b></div>}
            <div className="row mt16">
              {info.status === 'FREE' || info.status === 'OFF' ? (
                <button className="btn-ghost grow" onClick={() => run(() => ownerApi.setSeatActive(info.id, !info.active), info.active ? 'Seat switched off' : 'Seat switched on').then(() => setInfo(null))}>
                  {info.active ? 'Switch off (repairs)' : 'Switch on'}
                </button>
              ) : (
                <Link className="btn btn-primary grow" to="/o/bookings">Open bookings</Link>
              )}
            </div>
          </>
        )}
      </Sheet>

      <Sheet open={genOpen} onClose={() => setGenOpen(false)} title="Add a block of seats">
        <form onSubmit={generate}>
          <label className="field"><span>Zone name</span>
            <input list="zones2" required value={gen.zone} onChange={(e) => setGen({ ...gen, zone: e.target.value })} />
            <datalist id="zones2">{['Silent hall', 'Reading room', 'Private cubicles', "Women's section", 'Group tables', ...zones].map((z) => <option key={z} value={z} />)}</datalist>
          </label>
          <div className="grid3">
            <label className="field"><span>First row</span><input maxLength={1} value={gen.rowStart} onChange={(e) => setGen({ ...gen, rowStart: e.target.value.toUpperCase() })} /></label>
            <label className="field"><span>Rows</span><input type="number" min={1} max={20} value={gen.rows} onChange={(e) => setGen({ ...gen, rows: Number(e.target.value) })} /></label>
            <label className="field"><span>Seats / row</span><input type="number" min={1} max={20} value={gen.cols} onChange={(e) => setGen({ ...gen, cols: Number(e.target.value) })} /></label>
          </div>
          <div className="grid2">
            <label className="field"><span>Type</span>
              <select value={gen.type} onChange={(e) => setGen({ ...gen, type: e.target.value as SeatType })}>
                {TYPES.map((t) => <option key={t.key} value={t.key}>{t.label}</option>)}
              </select>
            </label>
            <label className="field"><span>Price × (1.5 = 50% more)</span>
              <input type="number" step="0.1" min={0.5} max={3} value={gen.priceMultiplier} onChange={(e) => setGen({ ...gen, priceMultiplier: Number(e.target.value) })} />
            </label>
          </div>
          <p className="hint">Creates {gen.rows * gen.cols} seats, e.g. {gen.rowStart}1–{gen.rowStart}{gen.cols}. Existing labels are skipped.</p>
          <button className="btn-primary btn-block mt12" disabled={busy}>{busy ? 'Adding…' : `Add ${gen.rows * gen.cols} seats`}</button>
        </form>
      </Sheet>
    </div>
  );
}
