import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import { Alert, Empty, Loader, PageHeader } from '../../components/ui';
import type { Coupon, CouponRequest, Library } from '../../types';
import { inr } from '../../utils/format';

const EMPTY: CouponRequest = { code: '', title: '', percent: 10, maxDiscount: 200, minAmount: 0, validUntil: '', active: true };

/** Librarian: coupon codes for their library + a reminder of the pass discounts. */
export default function OwnerOffers() {
  const [lib, setLib] = useState<Library | null | undefined>(undefined);
  const [list, setList] = useState<Coupon[] | null>(null);
  const [form, setForm] = useState<CouponRequest>(EMPTY);
  const [editing, setEditing] = useState<number | null>(null);
  const [showForm, setShowForm] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const load = () => ownerApi.offers().then(setList).catch((e) => setError(errMsg(e)));

  useEffect(() => {
    ownerApi.libraries().then((ls) => {
      setLib(ls[0] ?? null);
      if (ls[0]) load();
    }).catch((e) => setError(errMsg(e)));
  }, []);

  const set = <K extends keyof CouponRequest>(k: K, v: CouponRequest[K]) => setForm((f) => ({ ...f, [k]: v }));

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      if (editing) await ownerApi.updateOffer(editing, form);
      else await ownerApi.createOffer(form);
      setShowForm(false);
      setEditing(null);
      setForm(EMPTY);
      await load();
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  };

  const edit = (c: Coupon) => {
    setForm({ code: c.code, title: c.title, percent: c.percent, maxDiscount: c.maxDiscount, minAmount: c.minAmount, validUntil: c.validUntil ?? '', active: c.active });
    setEditing(c.id);
    setShowForm(true);
  };

  const toggle = async (c: Coupon) => {
    try {
      await ownerApi.updateOffer(c.id, { code: c.code, title: c.title, percent: c.percent, maxDiscount: c.maxDiscount, minAmount: c.minAmount, validUntil: c.validUntil ?? '', active: !c.active });
      await load();
    } catch (e) {
      setError(errMsg(e));
    }
  };

  const remove = async (c: Coupon) => {
    if (!window.confirm(`Delete coupon ${c.code}?`)) return;
    try {
      await ownerApi.deleteOffer(c.id);
      await load();
    } catch (e) {
      setError(errMsg(e));
    }
  };

  if (lib === undefined) return error ? <Alert>{error}</Alert> : <Loader />;
  if (lib === null)
    return (
      <Empty icon="🏷️" title="Add your library first">
        <Link to="/o/libraries" className="btn btn-primary mt12">My library</Link>
      </Empty>
    );

  return (
    <div>
      <PageHeader
        title="Offers"
        subtitle="Coupon codes students type while booking"
        right={!showForm && <button className="btn-primary btn-sm" onClick={() => { setForm(EMPTY); setEditing(null); setShowForm(true); }}>+ New coupon</button>}
      />
      <Alert>{error}</Alert>

      <div className="card row">
        <span style={{ fontSize: 24 }}>🎫</span>
        <div className="grow">
          <b className="sm">Pass discounts</b>
          <div className="xs mut">7-day pass −{lib.weekDiscount}% · 30-day pass −{lib.monthDiscount}%</div>
        </div>
        <Link to={`/o/libraries/${lib.id}/edit`} className="btn btn-ghost btn-sm">Change</Link>
      </div>

      {showForm && (
        <form className="card mt12" onSubmit={submit}>
          <h2>{editing ? `Edit ${form.code}` : 'New coupon'}</h2>
          <div className="grid2 mt12">
            <label className="field">
              <span>Code</span>
              <input required disabled={!!editing} placeholder="EXAM20" value={form.code} onChange={(e) => set('code', e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ''))} />
            </label>
            <label className="field"><span>Title</span><input placeholder="Exam season offer" value={form.title} onChange={(e) => set('title', e.target.value)} /></label>
            <label className="field"><span>Discount %</span><input type="number" min={1} max={90} required value={form.percent} onChange={(e) => set('percent', Number(e.target.value))} /></label>
            <label className="field"><span>Max discount ₹ (0 = no cap)</span><input type="number" min={0} value={form.maxDiscount} onChange={(e) => set('maxDiscount', Number(e.target.value))} /></label>
            <label className="field"><span>Min booking ₹</span><input type="number" min={0} value={form.minAmount} onChange={(e) => set('minAmount', Number(e.target.value))} /></label>
            <label className="field"><span>Valid until (optional)</span><input type="date" value={form.validUntil} onChange={(e) => set('validUntil', e.target.value)} /></label>
          </div>
          <div className="row">
            <button type="button" className="btn-ghost grow" onClick={() => setShowForm(false)}>Cancel</button>
            <button className="btn-primary grow" disabled={busy}>{busy ? 'Saving…' : 'Save coupon'}</button>
          </div>
        </form>
      )}

      <h2 className="section-title">Your coupons</h2>
      {!list ? (
        <Loader />
      ) : list.length === 0 ? (
        <div className="card mut sm">No coupons yet. Create one like FIRST10 for first-time students.</div>
      ) : (
        <div className="stack">
          {list.map((c) => (
            <div key={c.id} className="card offer">
              <div className="row">
                <span className="coupon-code">{c.code}</span>
                <div className="grow">
                  <b className="sm">{c.title}</b>
                  <div className="xs mut">
                    {c.percent}% off{c.maxDiscount ? ` up to ${inr(c.maxDiscount)}` : ''}{c.minAmount ? ` · min ${inr(c.minAmount)}` : ''}
                    {c.validUntil ? ` · till ${c.validUntil}` : ''} · used {c.usedCount}×
                  </div>
                </div>
                <span className={`pill ${c.expired ? 'bad' : c.active ? 'ok' : ''}`}>{c.expired ? 'Expired' : c.active ? 'Active' : 'Paused'}</span>
              </div>
              <div className="row mt8" style={{ justifyContent: 'flex-end', gap: 6 }}>
                <button className="btn-ghost btn-sm" onClick={() => toggle(c)}>{c.active ? 'Pause' : 'Activate'}</button>
                <button className="btn-ghost btn-sm" onClick={() => edit(c)}>Edit</button>
                <button className="btn-danger btn-sm" onClick={() => remove(c)}>Delete</button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
