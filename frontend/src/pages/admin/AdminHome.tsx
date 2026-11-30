import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, Bars, HBars, Loader, Stat } from '../../components/ui';
import type { AdminStats, Analytics } from '../../types';
import { inr } from '../../utils/format';

/** Admin overview: live numbers from BOTH databases + 30-day analytics. */
export default function AdminHome() {
  const [s, setS] = useState<AdminStats | null>(null);
  const [a, setA] = useState<Analytics | null>(null);
  const [metric, setMetric] = useState<'bookings' | 'gross' | 'commission'>('bookings');
  const [error, setError] = useState('');

  useEffect(() => {
    adminApi.stats().then(setS).catch((e) => setError(errMsg(e)));
    adminApi.analytics().then(setA).catch(() => {});
  }, []);

  if (!s) return error ? <Alert>{error}</Alert> : <Loader />;

  return (
    <div>
      <h1>Platform <em>overview</em></h1>
      <p className="mut sm mt8">Live numbers from MongoDB (students) and SQLite (libraries, bookings)</p>

      <div className="stats4 wide mt16">
        <Stat label="Students" value={s.consumers} sub="MongoDB" color="c3" icon="users" />
        <Stat label="Library owners" value={s.librarians} sub="SQLite" color="c2" icon="home" />
        <Stat label="Live libraries" value={s.librariesApproved} color="c1" icon="book" />
        <Stat label="All-time bookings" value={s.bookings} sub={inr(s.revenue)} color="c6" icon="cal" />
      </div>

      <div className="stack mt16">
        {s.librariesPending > 0 && (
          <Link to="/a/approvals" className="banner" style={{ background: 'var(--c2)' }}>
            <Icon name="clock" />
            <div className="grow"><b>{s.librariesPending} {s.librariesPending === 1 ? 'library is' : 'libraries are'} waiting for approval</b></div>
            <Icon name="chev-r" />
          </Link>
        )}
        {s.openTickets > 0 && (
          <Link to="/a/support" className="banner">
            <Icon name="headset" />
            <div className="grow"><b>{s.openTickets} open support {s.openTickets === 1 ? 'ticket' : 'tickets'}</b></div>
            <Icon name="chev-r" />
          </Link>
        )}
      </div>

      {a && (
        <>
          <div className="sec"><h2 className="grow">Last 30 days</h2></div>
          <div className="stats4 wide">
            <Stat label="Bookings" value={a.bookings30} color="c3" />
            <Stat label="Booking value" value={inr(a.gross30)} color="c1" />
            <Stat label="Commission earned" value={inr(a.commission30)} color="c2" />
            <Stat label="New students" value={a.newStudents30} color="c5" />
          </div>
          <div className="card mt12">
            <div className="row wrap">
              <b className="grow">Daily trend</b>
              <div className="seg" style={{ width: 280 }}>
                <button className={metric === 'bookings' ? 'on' : ''} onClick={() => setMetric('bookings')}>Bookings</button>
                <button className={metric === 'gross' ? 'on' : ''} onClick={() => setMetric('gross')}>Value</button>
                <button className={metric === 'commission' ? 'on' : ''} onClick={() => setMetric('commission')}>Commission</button>
              </div>
            </div>
            <Bars alt={metric !== 'bookings'} data={a.daily.map((d, i) => ({
              label: i % 5 === 0 ? String(Number(d.date.slice(8))) : '',
              value: d[metric],
              title: `${d.date}: ${d.bookings} bookings, ${inr(d.gross)}, commission ${inr(d.commission)}`,
            }))} />
          </div>
          <div className="two mt12">
            <div className="card"><b>Top cities</b><HBars data={a.byCity} /></div>
            <div className="card"><b>Slots</b><HBars data={a.bySlot} /></div>
            <div className="card"><b>Payment methods</b><HBars data={a.byPayment} /></div>
            <div className="card"><b>Plans</b><HBars data={a.byPlan} /></div>
          </div>
        </>
      )}
    </div>
  );
}
