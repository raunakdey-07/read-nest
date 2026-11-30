import { useEffect, useState } from 'react';
import { useIdempotencyKey } from '../../utils/idempotency';
import { useNavigate, useParams } from 'react-router-dom';
import { bookingsApi } from '../../api/bookings';
import { errMsg } from '../../api/client';
import { librariesApi } from '../../api/libraries';
import { studentApi } from '../../api/student';
import { paymentsApi } from '../../api/payments';
import { isCancelled, payWithRazorpay } from '../../utils/razorpay';
import Icon from '../../components/Icon';
import SeatGrid from '../../components/SeatGrid';
import { Alert, Loader, PageHeader } from '../../components/ui';
import type { Closure, Coupon, Library, PaymentConfig, PaymentMode, PlanDays, Quote, Seat, Slot } from '../../types';
import { dateRange, fdate, inr, PLANS, planDiscount, SLOTS, slotEnded, todayISO } from '../../utils/format';

/** RedBus-style flow: plan -> date -> slot -> seat -> coupon + payment -> confirm. */
export default function BookSeat() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const [lib, setLib] = useState<Library | null>(null);
  const [date, setDate] = useState(() => sessionStorage.getItem('rn_date') ?? todayISO());
  const [slot, setSlot] = useState<Slot>(() => (sessionStorage.getItem('rn_slot') as Slot) ?? 'EVENING');
  const [plan, setPlan] = useState<PlanDays>(1);
  const [seats, setSeats] = useState<Seat[] | null>(null);
  const [seatError, setSeatError] = useState('');
  const [selected, setSelected] = useState<Seat | null>(null);
  const [payment, setPayment] = useState<PaymentMode>('PAY_AT_LIBRARY');
  const [balance, setBalance] = useState<number | null>(null);
  const [payCfg, setPayCfg] = useState<PaymentConfig | null>(null);
  const [offers, setOffers] = useState<Coupon[]>([]);
  const [closures, setClosures] = useState<Closure[]>([]);
  const [couponInput, setCouponInput] = useState('');
  const [coupon, setCoupon] = useState('');
  const [quote, setQuote] = useState<Quote | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    librariesApi.get(id).then(setLib).catch((e) => setError(errMsg(e)));
    librariesApi.offers(id).then(setOffers).catch(() => {});
    librariesApi.closures(id).then(setClosures).catch(() => {});
    studentApi.wallet().then((w) => setBalance(w.balance)).catch(() => {});
    paymentsApi.config().then((c) => {
      setPayCfg(c);
      if (c.enabled) setPayment('ONLINE');            // online first when Razorpay is set up
    }).catch(() => {});
  }, [id]);

  // Seats free on EVERY day of the plan for this slot
  useEffect(() => {
    setSeats(null);
    setSelected(null);
    setSeatError('');
    librariesApi.availability(id, date, slot, plan).then(setSeats).catch((e) => {
      setSeats([]);
      setSeatError(errMsg(e));
    });
  }, [id, date, slot, plan]);

  // If today's chosen slot is already over, move to the next one (or tomorrow)
  useEffect(() => {
    if (slotEnded(date, slot)) {
      const next = SLOTS.find((s) => !slotEnded(date, s.key));
      if (next) setSlot(next.key);
      else setDate(todayISO(1));
    }
  }, [date, slot]);

  // The server works out the exact bill (per-day price incl. peak/weekend, pass discount, coupon)
  useEffect(() => {
    setQuote(null);
    if (!selected || !lib) return;
    bookingsApi
      .quote({ libraryId: lib.id, seatId: selected.id, date, slot, paymentMode: payment, days: plan, couponCode: coupon || undefined })
      .then(setQuote)
      .catch((e) => setError(errMsg(e)));
  }, [selected, lib, date, slot, plan, coupon, payment]);

  const idem = useIdempotencyKey();

  const confirm = async () => {
    if (!selected || !lib || !quote) return;
    setBusy(true);
    setError('');
    try {
      const b = await bookingsApi.create({
        libraryId: lib.id, seatId: selected.id, date, slot, paymentMode: payment, days: plan,
        couponCode: quote.couponCode ?? undefined,
      }, idem.get());
      idem.done();
      if (payment === 'ONLINE') {
        // the seat is held for a few minutes while the student pays in Razorpay
        try {
          await payWithRazorpay(await paymentsApi.forBooking(b.id));
          navigate(`/c/bookings/${b.id}`, { replace: true, state: { justBooked: true } });
        } catch (pe) {
          navigate(`/c/bookings/${b.id}`, { replace: true, state: { payPending: true, payError: isCancelled(pe) ? '' : errMsg(pe) } });
        }
        return;
      }
      navigate(`/c/bookings/${b.id}`, { replace: true, state: { justBooked: true } });
    } catch (e) {
      idem.settle(e);   // keeps the key only if the connection dropped (so a retry can't book twice)
      setError(errMsg(e));
      librariesApi.availability(id, date, slot, plan).then(setSeats).catch(() => {});
    } finally {
      setBusy(false);
    }
  };

  if (!lib) return error ? <Alert>{error}</Alert> : <Loader />;
  const days = Array.from({ length: 14 }, (_, i) => todayISO(i));
  const closed = new Set(closures.map((c) => c.date));
  const free = seats?.filter((s) => !s.booked).length ?? 0;
  const applyCoupon = (code: string) => {
    setCouponInput(code.toUpperCase());
    setCoupon(code.trim().toUpperCase());
  };
  const walletShort = payment === 'WALLET' && quote != null && balance != null && balance < quote.total;
  const slotPrice = (s: Slot) => {
    const h = SLOTS.find((x) => x.key === s)!.hours;
    let p = lib.pricePerHour * h * (s === 'FULL_DAY' ? 0.8 : 1);
    if (s === lib.peakSlot) p *= 1 + lib.peakPercent / 100;
    return Math.round(p);
  };

  return (
    <div className="narrow">
      <PageHeader title="Choose your seat" subtitle={lib.name} back={() => navigate(`/c/library/${lib.id}`)} />

      <div className="stepper"><i className="on" /><i className={selected ? 'on' : ''} /><i className={quote ? 'on' : ''} /></div>

      <div className="sec" style={{ marginTop: 6 }}><h2>Plan</h2></div>
      <div className="plans">
        {PLANS.map((p) => {
          const off = planDiscount(lib, p.days);
          return (
            <button key={p.days} className={`plan ${plan === p.days ? 'on' : ''}`} onClick={() => setPlan(p.days)}>
              <small>{p.label}</small>
              <b>{p.short}</b>
              {off > 0 ? <span className="pill warn">Save {off}%</span> : <span className="xs mut">pay per day</span>}
            </button>
          );
        })}
      </div>
      {plan > 1 && <p className="hint">Same seat and time slot every day for {plan} days. Check in each day with your QR or GPS.</p>}

      <div className="sec"><h2>{plan > 1 ? 'Start date' : 'Date'}</h2></div>
      <div className="datestrip">
        {days.map((d, i) => (
          <button key={d} className={`dt ${d === date ? 'on' : ''} ${closed.has(d) ? 'closed' : ''}`} disabled={closed.has(d)}
            onClick={() => setDate(d)} title={closed.has(d) ? 'Closed' : undefined}>
            <small>{i === 0 ? 'Today' : new Date(d + 'T00:00').toLocaleDateString('en-IN', { weekday: 'short' })}</small>
            <b>{Number(d.slice(8))}</b>
          </button>
        ))}
      </div>

      <div className="sec"><h2>Time slot</h2></div>
      <div className="slots">
        {SLOTS.map((s) => (
          <button key={s.key} className={`sl ${slot === s.key ? 'on' : ''}`} disabled={slotEnded(date, s.key)} onClick={() => setSlot(s.key)}>
            <b>{s.label}{s.key === lib.peakSlot && lib.peakPercent > 0 ? ' · peak' : ''}</b>
            <small>{s.time}</small>
            <small>from {inr(slotPrice(s.key))}</small>
          </button>
        ))}
      </div>

      <div className="sec">
        <h2 className="grow">Pick a seat</h2>
        {seats && !seatError && <span className="pill ok">{free} free</span>}
      </div>
      {seatError ? <Alert>{seatError}</Alert> : seats ? <SeatGrid seats={seats} selectedId={selected?.id} onSelect={setSelected} /> : <Loader />}

      {!selected && !seatError && <Alert kind="info">Tap a free seat on the map to continue.</Alert>}

      {selected && (
        <div className="card mt16">
          <div className="row">
            <span className="ico-tile c3"><Icon name="grid" size={18} /></span>
            <div className="grow">
              <b>Seat {selected.label}</b>
              <div className="xs mut">{selected.zone} · {selected.type.toLowerCase()} · {quote ? dateRange(date, quote.endDate) : fdate(date)} · {SLOTS.find((s) => s.key === slot)!.label}</div>
            </div>
          </div>

          <div className="hr" />
          <b className="sm">Coupon</b>
          <div className="row mt8" style={{ gap: 8 }}>
            <input className="grow" placeholder="Enter code" value={couponInput} onChange={(e) => setCouponInput(e.target.value.toUpperCase())} />
            {coupon ? (
              <button className="btn-ghost" onClick={() => { setCoupon(''); setCouponInput(''); }}>Remove</button>
            ) : (
              <button className="btn-ghost" onClick={() => applyCoupon(couponInput)} disabled={!couponInput.trim()}>Apply</button>
            )}
          </div>
          {!coupon && offers.length > 0 && (
            <div className="chips mt8">
              {offers.map((o) => (
                <button key={o.id} className="chip" onClick={() => applyCoupon(o.code)}><Icon name="tag" size={14} /> {o.code} · {o.percent}%</button>
              ))}
            </div>
          )}
          {quote?.couponError && <p className="xs mt8 bad-text">{quote.couponError}</p>}

          <div className="hr" />
          <b className="sm">Payment method</b>
          <div className="mt8">
            {payCfg?.enabled && (
              <PayOption on={payment === 'ONLINE'} onClick={() => setPayment('ONLINE')} icon="card" title="Pay online"
                sub={`UPI, cards, net banking via Razorpay${payCfg.testMode ? ' · test mode' : ''}`} badge="Instant" />
            )}
            <PayOption on={payment === 'PAY_AT_LIBRARY'} onClick={() => setPayment('PAY_AT_LIBRARY')} icon="home" title="Pay at the library" sub="Cash or card at the desk when you arrive" />
            {lib.hasUpiQr && (
              <PayOption on={payment === 'UPI_QR'} onClick={() => setPayment('UPI_QR')} icon="qr" title="Pay by UPI QR" sub={`Scan the library's QR (${lib.upiId}) from your ticket`} />
            )}
            <PayOption on={payment === 'WALLET'} onClick={() => setPayment('WALLET')} icon="wallet" title="ReadNest wallet"
              sub={balance == null ? 'Loading balance…' : `Balance ${inr(balance)} · instant, paid & 2% cashback`} />
          </div>
          {walletShort && (
            <div className="banner mt8">
              <Icon name="alert" />
              <div className="grow sm">Your wallet has {inr(balance ?? 0)}. Add money first.</div>
              <button className="btn-sm" onClick={() => navigate('/c/wallet')}>Add money</button>
            </div>
          )}

          <div className="hr" />
          {quote ? (
            <div>
              <div className="kv"><span className="mut">{quote.days > 1 ? `${quote.days} days (about ${inr(quote.gross / quote.days)}/day)` : 'Seat price'}</span><span>{inr(quote.gross)}</span></div>
              {quote.planDiscount > 0 && <div className="kv"><span className="mut">{quote.days}-day pass −{quote.planPercent}%</span><span className="g">−{inr(quote.planDiscount)}</span></div>}
              {quote.couponDiscount > 0 && <div className="kv"><span className="mut">Coupon {quote.couponCode}</span><span className="g">−{inr(quote.couponDiscount)}</span></div>}
              <div className="kv tot"><span>Total</span><b>{inr(quote.total)}</b></div>
            </div>
          ) : (
            <Loader />
          )}

          <Alert>{error}</Alert>
          <button className="btn-primary btn-block btn-lg mt12" onClick={confirm} disabled={busy || !quote || !!quote.couponError || walletShort}>
            {busy ? (payment === 'ONLINE' ? 'Opening payment…' : 'Booking…') : `${payment === 'WALLET' || payment === 'ONLINE' ? 'Pay' : 'Confirm'}${quote ? ' · ' + inr(quote.total) : ''}`}
          </button>
          <p className="hint tc">
            {payment === 'ONLINE' ? <><Icon name="lock" size={12} /> Secure payment by Razorpay · </> : null}
            Free cancellation up to 6 hours before your slot.
          </p>
        </div>
      )}
    </div>
  );
}

function PayOption({ on, onClick, icon, title, sub, badge }: { on: boolean; onClick: () => void; icon: string; title: string; sub: string; badge?: string }) {
  return (
    <div className={`pay-o ${on ? 'on' : ''}`} onClick={onClick} role="radio" aria-checked={on} tabIndex={0}
      onKeyDown={(e) => (e.key === 'Enter' || e.key === ' ') && onClick()}>
      <Icon name={icon} />
      <div className="grow">
        <b className="sm">{title}</b>{badge && <span className="pill ok" style={{ marginLeft: 6 }}>{badge}</span>}
        <div className="xs mut">{sub}</div>
      </div>
      <span className="rd" />
    </div>
  );
}
