import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import { Alert, Empty, Loader, PageHeader, StatusPill } from '../../components/ui';
import type { Booking } from '../../types';
import { dateRange, fdate, inr, todayISO } from '../../utils/format';

/** Librarian: today's bookings + check students in/out by their booking code. */
export default function OwnerBookings() {
  const [date, setDate] = useState(todayISO());
  const [list, setList] = useState<Booking[] | null>(null);
  const [code, setCode] = useState('');
  const [msg, setMsg] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);

  const load = useCallback(() => {
    setList(null);
    ownerApi.bookings(date).then(setList).catch((e) => setMsg({ kind: 'error', text: errMsg(e) }));
  }, [date]);

  useEffect(load, [load]);

  const act = async (fn: () => Promise<Booking>, okText: string) => {
    setMsg(null);
    try {
      const b = await fn();
      setMsg({ kind: 'success', text: `${okText}: ${b.consumerName} · seat ${b.seatLabel}` });
      load();
    } catch (e) {
      setMsg({ kind: 'error', text: errMsg(e) });
    }
  };

  const submitCode = (e: FormEvent) => {
    e.preventDefault();
    if (code.trim()) act(() => ownerApi.checkIn(code.trim()), 'Checked in');
    setCode('');
  };

  return (
    <div>
      <PageHeader title="Bookings" subtitle="Check students in with their booking code. Week and month passes show on every day they cover." />

      <form className="card row" onSubmit={submitCode}>
        <input placeholder="Booking code e.g. RN7K2QX9" value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} />
        <button className="btn-primary">Check in</button>
      </form>

      <div className="row mt12">
        <input type="date" value={date} onChange={(e) => setDate(e.target.value)} style={{ maxWidth: 200 }} />
        <button className="btn-ghost btn-sm" onClick={() => setDate(todayISO())}>Today</button>
      </div>

      <div className="mt12">
        {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
        {!list ? (
          <Loader />
        ) : list.length === 0 ? (
          <Empty icon="list" title={`No bookings on ${fdate(date)}`} />
        ) : (
          list.map((b) => (
            <div key={b.id} className="card" style={{ marginBottom: 10 }}>
              <div className="row">
                <b className="grow">{b.consumerName}</b>
                <StatusPill status={b.status} />
              </div>
              <p className="sm mut">
                Seat {b.seatLabel} · {b.slotLabel}
                {b.days > 1 && <> · <span className="pill blue">{b.days}-day pass · {dateRange(b.date, b.endDate)}</span></>}
              </p>
              <div className="row mt8">
                <span className="xs mut grow">
                  #{b.code} · {inr(b.amount)}{b.couponCode ? ` (coupon ${b.couponCode})` : ''} · {b.paymentMode === 'UPI_QR' ? 'UPI' : b.paymentMode === 'WALLET' ? 'wallet' : 'cash at desk'}{' '}
                  {b.status !== 'CANCELLED' && <span className={`pill ${b.paid ? 'ok' : 'warn'}`}>{b.paid ? 'Paid' : 'Unpaid'}</span>}
                </span>
                {!b.paid && b.status !== 'CANCELLED' && (
                  <button className="btn-sm btn-ghost" onClick={() => act(() => ownerApi.markPaid(b.code), 'Marked paid')}>Mark paid</button>
                )}
                {b.status === 'CONFIRMED' && (
                  <button className="btn-sm btn-primary" onClick={() => act(() => ownerApi.checkIn(b.code), 'Checked in')}>Check in</button>
                )}
                {b.status === 'CHECKED_IN' && (
                  <button className="btn-sm btn-teal" onClick={() => act(() => ownerApi.checkOut(b.code), 'Checked out')}>Check out</button>
                )}
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
