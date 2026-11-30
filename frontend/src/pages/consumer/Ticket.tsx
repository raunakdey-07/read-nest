import { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { bookingsApi } from '../../api/bookings';
import { paymentsApi } from '../../api/payments';
import CheckInSheet from '../../components/CheckInSheet';
import { isCancelled, payWithRazorpay } from '../../utils/razorpay';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, Loader, Sheet, StatusPill, Stars, toast } from '../../components/ui';
import type { Booking } from '../../types';
import { libraryArt } from '../../utils/art';
import { dateRange, googleMapsDirections, inr, todayISO } from '../../utils/format';

/** Same refund rule as BookingService.cancel on the server (shown before the student confirms). */
function refundPercent(b: Booking): number {
  const hoursLeft = (new Date(`${b.date}T${String(b.startHour).padStart(2, '0')}:00:00`).getTime() - Date.now()) / 3_600_000;
  if (hoursLeft > 0 || b.days === 1) return hoursLeft >= 6 ? 100 : hoursLeft >= 2 ? 50 : 0;
  const unused = Math.round((new Date(b.endDate + 'T00:00:00').getTime() - new Date(todayISO() + 'T00:00:00').getTime()) / 86_400_000);
  return Math.max(0, Math.floor((unused * 100) / b.days));
}

const PAY_LABEL: Record<string, string> = { PAY_AT_LIBRARY: 'At the desk', UPI_QR: 'UPI QR', WALLET: 'ReadNest wallet', ONLINE: 'Online (Razorpay)' };
const HOLD_MINUTES = 20;   // same as PaymentService.HOLD_MINUTES on the server

function Confetti() {
  const colors = ['#e4574b', '#f0b35a', '#3cc7b3', '#5b63d8', '#7fd3a4'];
  return (
    <div className="confetti" aria-hidden="true">
      {Array.from({ length: 40 }, (_, i) => (
        <i key={i} style={{ left: `${(i * 37) % 100}%`, background: colors[i % colors.length], animationDelay: `${(i % 10) * 0.08}s` }} />
      ))}
    </div>
  );
}

/** QR ticket + receipt. The librarian scans/types the code, or the student checks in with GPS. */
export default function Ticket() {
  const { id = '' } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const nav = (location.state as { justBooked?: boolean; payPending?: boolean; payError?: string } | null) ?? {};
  const [justBooked, setJustBooked] = useState(!!nav.justBooked);
  const [checkInOpen, setCheckInOpen] = useState(false);
  const [now, setNow] = useState(Date.now());
  const [b, setB] = useState<Booking | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [rating, setRating] = useState(0);
  const [reviewText, setReviewText] = useState('');
  const [cancelOpen, setCancelOpen] = useState(false);

  useEffect(() => {
    bookingsApi
      .mine()
      .then((list) => {
        const found = list.find((x) => String(x.id) === id);
        if (found) setB(found);
        else setError('Booking not found');
      })
      .catch((e) => setError(errMsg(e)));
  }, [id]);

  // countdown for an online booking that is waiting for payment
  const awaitingPay = !!b && b.paymentMode === 'ONLINE' && !b.paid && b.status === 'CONFIRMED';
  useEffect(() => {
    if (!awaitingPay) return;
    const t = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(t);
  }, [awaitingPay]);

  if (error && !b) return <Alert>{error}</Alert>;
  if (!b) return <Loader />;

  const today = todayISO();
  const isToday = today >= b.date && today <= b.endDate;
  const pct = refundPercent(b);
  const steps = [
    { label: 'Booked', done: true },
    { label: 'Paid', done: b.paid },
    { label: 'Checked in', done: b.status === 'CHECKED_IN' || b.status === 'COMPLETED' },
    { label: 'Done', done: b.status === 'COMPLETED' },
  ];

  const run = async (fn: () => Promise<void>) => {
    setBusy(true);
    setError('');
    try {
      await fn();
    } catch (e) {
      setError(errMsg(e));
    } finally {
      setBusy(false);
    }
  };

  const cancel = () =>
    run(async () => {
      const res = await bookingsApi.cancel(b.id);
      setB(res.booking);
      setCancelOpen(false);
      toast(res.refundAmount > 0 ? `Cancelled · refund ${inr(res.refundAmount)}${b.paymentMode === 'WALLET' ? ' added to your wallet' : ''}` : 'Booking cancelled', 'ok');
    });

  const payNow = () =>
    run(async () => {
      try {
        await payWithRazorpay(await paymentsApi.forBooking(b.id));
        setB({ ...b, paid: true });
        setJustBooked(true);
        toast('Payment successful', 'ok');
      } catch (e) {
        if (!isCancelled(e)) throw e;
      }
    });

  const submitReview = () =>
    run(async () => {
      await bookingsApi.review(b.id, rating, reviewText);
      setB({ ...b, reviewed: true });
      toast('Thanks for your review!', 'ok');
    });

  const share = async () => {
    const text = `My ReadNest booking ${b.code}: ${b.libraryName}, seat ${b.seatLabel}, ${dateRange(b.date, b.endDate)} (${b.slotLabel}).`;
    const url = googleMapsDirections(b.lat, b.lng);
    try {
      if (navigator.share) await navigator.share({ title: 'ReadNest booking', text, url });
      else {
        await navigator.clipboard.writeText(`${text} ${url}`);
        toast('Booking details copied', 'ok');
      }
    } catch {
      /* closed */
    }
  };

  return (
    <div className="narrow" style={{ margin: '0 auto', maxWidth: 560 }}>
      {justBooked && <Confetti />}
      <div className="row no-print" style={{ marginBottom: 12 }}>
        <button className="icon-btn flat" onClick={() => navigate('/c/bookings')} aria-label="Back"><Icon name="chev-l" /></button>
        <h1 className="grow" style={{ fontSize: 22 }}>{justBooked ? 'You’re booked!' : 'Your ticket'}</h1>
        <button className="icon-btn flat" onClick={share} aria-label="Share"><Icon name="share" /></button>
      </div>
      {justBooked && (
        <div className="center no-print" style={{ marginBottom: 12 }}>
          <div className="check"><Icon name="check" /></div>
          <p className="mut sm">Show this QR at the desk, or check in with GPS when you arrive.</p>
        </div>
      )}
      <Alert>{error}</Alert>

      <div className="ticket">
        <div className="th">
          <div className="row">
            <img src={libraryArt(b.libraryName, 0, b.libraryId)} alt="" style={{ width: 52, height: 52, borderRadius: 16, objectFit: 'cover' }} />
            <div className="grow">
              <b style={{ fontSize: 17 }}>{b.libraryName}</b>
              <div className="xs" style={{ opacity: 0.75 }}>{b.libraryAddress}</div>
            </div>
            <StatusPill status={b.status} />
          </div>
        </div>
        <div className="tb">
          <span className="notch l" /><span className="notch r" />
          <div className="grid2">
            <div><div className="xs mut">{b.days > 1 ? `${b.days}-day pass` : 'Date'}</div><b>{dateRange(b.date, b.endDate)}</b></div>
            <div><div className="xs mut">Slot</div><b>{b.slotLabel}</b></div>
            <div><div className="xs mut">Seat</div><b>{b.seatLabel}</b></div>
            <div><div className="xs mut">Amount</div><b>{inr(b.amount)}</b></div>
          </div>
          {b.status !== 'CANCELLED' && b.status !== 'COMPLETED' && (
            <div className="qr"><QRCodeSVG value={b.code} size={150} /></div>
          )}
          <div className="center" style={{ fontSize: 22, fontWeight: 600, letterSpacing: '.12em' }}>{b.code}</div>
          <p className="center xs mut">
            {b.paid ? `Paid · ${PAY_LABEL[b.paymentMode] ?? b.paymentMode}` : b.paymentMode === 'UPI_QR' ? 'UPI payment pending' : b.paymentMode === 'ONLINE' ? 'Waiting for online payment' : 'Pay at the library desk'}
            {b.refundAmount != null && ` · Refund ${inr(b.refundAmount)}`}
          </p>
          {b.status !== 'CANCELLED' && (
            <div className="steps">
              {steps.map((s, i) => (
                <span key={s.label} style={{ display: 'contents' }}>
                  {i > 0 && <span className={`ln ${s.done ? 'on' : ''}`} />}
                  <span className={`st ${s.done ? 'on' : ''}`}><i>{s.done ? <Icon name="check" size={14} /> : i + 1}</i>{s.label}</span>
                </span>
              ))}
            </div>
          )}
        </div>
      </div>

      {awaitingPay && (() => {
        const secs = Math.max(0, HOLD_MINUTES * 60 - Math.floor((now - b.createdAt) / 1000));
        return (
          <div className="card mt16 pay-card no-print">
            <div className="row">
              <span className="ico-tile c5"><Icon name="card" size={18} /></span>
              <div className="grow">
                <b>Complete your payment</b>
                <p className="xs mut">{secs > 0 ? <>Seat held for <b>{Math.floor(secs / 60)}:{String(secs % 60).padStart(2, '0')}</b> — after that it's released.</> : 'Time is up — the seat is being released.'}</p>
              </div>
            </div>
            {nav.payError && <p className="xs bad-text mt8">{nav.payError}</p>}
            <button className="btn-primary btn-block btn-lg mt12" onClick={payNow} disabled={busy || secs === 0}>
              <Icon name="lock" size={15} /> Pay {inr(b.amount)} securely
            </button>
            <p className="hint tc">UPI, cards and net banking · powered by Razorpay</p>
          </div>
        );
      })()}

      {b.status === 'CONFIRMED' && isToday && (
        <div className="card mt16 row no-print">
          <span className="ico-tile c3"><Icon name="nav" size={18} /></span>
          <div className="grow">
            <b>At the library?</b>
            <p className="xs mut">Scan the QR at the desk, then we confirm you're within 300 m.</p>
          </div>
          <button className="btn-primary" onClick={() => setCheckInOpen(true)} disabled={busy || awaitingPay}>Check in</button>
        </div>
      )}

      {b.paymentMode === 'UPI_QR' && !b.paid && b.status !== 'CANCELLED' && (
        <div className="card mt16 upi-box no-print">
          <h2>Pay {inr(b.amount)} by UPI</h2>
          <p className="sm mut mt8">Scan with Google Pay, PhonePe, Paytm or any UPI app. Write <b>{b.code}</b> in the payment note.</p>
          <img className="mt12" src={`/api/libraries/${b.libraryId}/upi-qr`} alt="Library UPI QR code" />
          {b.libraryUpiId && <p className="mt8"><b>{b.libraryUpiId}</b></p>}
          <p className="xs mut mt8">The library marks your booking as paid once the money arrives.</p>
        </div>
      )}

      {(b.status === 'CHECKED_IN' || b.status === 'COMPLETED') && !b.reviewed && (
        <div className="card mt16 no-print">
          <h2>How was {b.libraryName}?</h2>
          <div className="mt8"><Stars value={rating} size={32} onChange={setRating} /></div>
          <textarea className="mt8" rows={3} placeholder="Quiet? Clean? Good Wi-Fi? Tell other students (optional)" value={reviewText} onChange={(e) => setReviewText(e.target.value)} />
          <button className="btn-primary btn-block mt8" onClick={submitReview} disabled={busy || rating === 0}>Post review</button>
        </div>
      )}
      {b.reviewed && <p className="xs mut mt12 center">You reviewed this visit. Thank you!</p>}

      <div className="card mt16 receipt">
        <div className="row">
          <h2 className="grow">Payment summary</h2>
          <span className="xs mut">{new Date(b.createdAt).toLocaleString('en-IN')}</span>
        </div>
        <div className="kv mt8"><span className="mut">Seat {b.seatLabel} · {b.slotLabel}</span><span>{b.days} day{b.days > 1 ? 's' : ''}</span></div>
        <div className="kv"><span className="mut">Price</span><span>{inr(b.baseAmount)}</span></div>
        {b.discount > 0 && (
          <div className="kv"><span className="mut">Discount{b.couponCode ? ` (incl. ${b.couponCode})` : ''}</span><span className="g">−{inr(b.discount)}</span></div>
        )}
        <div className="kv tot"><span>Total</span><b>{inr(b.amount)}</b></div>
        <div className="kv"><span className="mut">Payment</span><span>{b.paid ? 'Paid' : 'Not paid yet'} · {PAY_LABEL[b.paymentMode] ?? b.paymentMode}</span></div>
        {b.refundAmount != null && <div className="kv"><span className="mut">Refund</span><span>{inr(b.refundAmount)}</span></div>}
      </div>

      <div className="qa mt16 no-print">
        <button onClick={() => window.open(googleMapsDirections(b.lat, b.lng), '_blank', 'noreferrer')}><Icon name="nav" /> Directions</button>
        <button onClick={() => (b.libraryPhone ? (window.location.href = `tel:${b.libraryPhone}`) : toast('No phone listed', 'bad'))}><Icon name="phone" /> Call</button>
        <button onClick={() => window.print()}><Icon name="print" /> Receipt</button>
        <button onClick={() => navigate(`/c/help?booking=${b.code}`)}><Icon name="headset" /> Help</button>
      </div>

      {b.status === 'CONFIRMED' && (
        <button className="btn-danger btn-block mt16 no-print" onClick={() => setCancelOpen(true)}>Cancel booking</button>
      )}
      <p className="center mt16 no-print"><Link to="/c" className="sm ac-text">Book another seat</Link></p>

      <CheckInSheet booking={b} open={checkInOpen} onClose={() => setCheckInOpen(false)}
        onDone={(nb) => { setB(nb); setCheckInOpen(false); toast('Checked in. Happy studying!', 'ok'); }} />

      <Sheet open={cancelOpen} onClose={() => setCancelOpen(false)} title="Cancel this booking?">
        <p className="mut">
          {b.paid
            ? `You'll get a ${pct}% refund (${inr((b.amount * pct) / 100)})${b.paymentMode === 'WALLET' ? ' straight into your wallet' : ''}.`
            : 'You have not paid yet, so nothing is charged.'}
        </p>
        <p className="hint">Paid bookings: 6+ hours before start = 100%, 2–6 hours = 50%, later = no refund. Passes that already started refund the unused days.</p>
        <div className="row mt16">
          <button className="btn-ghost grow" onClick={() => setCancelOpen(false)}>Keep it</button>
          <button className="btn-danger grow" onClick={cancel} disabled={busy}>Yes, cancel</button>
        </div>
      </Sheet>
    </div>
  );
}
