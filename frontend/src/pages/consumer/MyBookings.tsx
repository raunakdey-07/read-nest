import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { bookingsApi } from '../../api/bookings';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, StatusPill } from '../../components/ui';
import type { Booking } from '../../types';
import { libraryArt } from '../../utils/art';
import { dateRange, inr, todayISO } from '../../utils/format';

type Tab = 'upcoming' | 'past' | 'cancelled';

/** "Trips": every booking, grouped like the APK. */
export default function MyBookings() {
  const navigate = useNavigate();
  const [list, setList] = useState<Booking[] | null>(null);
  const [tab, setTab] = useState<Tab>('upcoming');
  const [error, setError] = useState('');

  useEffect(() => {
    bookingsApi.mine().then(setList).catch((e) => setError(errMsg(e)));
  }, []);

  const groups: Record<Tab, Booking[]> = { upcoming: [], past: [], cancelled: [] };
  for (const b of list ?? []) {
    if (b.status === 'CANCELLED') groups.cancelled.push(b);
    else if (b.status === 'COMPLETED' || b.endDate < todayISO()) groups.past.push(b);
    else groups.upcoming.push(b);
  }
  const spent = (list ?? []).filter((b) => b.status !== 'CANCELLED' && b.paid).reduce((s, b) => s + b.amount, 0);

  return (
    <div className="narrow">
      <PageHeader title="Your trips" subtitle={list ? `${list.length} bookings · ${inr(spent)} paid so far` : undefined} />
      <div className="seg">
        {(['upcoming', 'past', 'cancelled'] as Tab[]).map((t) => (
          <button key={t} className={tab === t ? 'on' : ''} onClick={() => setTab(t)}>
            {t[0].toUpperCase() + t.slice(1)}{groups[t].length ? ` · ${groups[t].length}` : ''}
          </button>
        ))}
      </div>

      <div className="mt16">
        <Alert>{error}</Alert>
        {!list ? (
          <Loader />
        ) : groups[tab].length === 0 ? (
          <Empty icon="qr" title={tab === 'upcoming' ? 'No upcoming trips' : 'Nothing here yet'}>
            <Link to="/c" className="btn btn-primary mt12">Find a library</Link>
          </Empty>
        ) : (
          groups[tab].map((b) => (
            <div key={b.id} className="bk" onClick={() => navigate(`/c/bookings/${b.id}`)} role="link" tabIndex={0}
              onKeyDown={(e) => e.key === 'Enter' && navigate(`/c/bookings/${b.id}`)}>
              <img src={libraryArt(b.libraryName, 0, b.libraryId)} alt="" />
              <div className="grow" style={{ minWidth: 0 }}>
                <div className="row">
                  <h3 className="grow ell">{b.libraryName}</h3>
                  <StatusPill status={b.status} />
                </div>
                <p className="sm mut">{dateRange(b.date, b.endDate)} · {b.slotLabel}</p>
                <div className="row xs mut mt8" style={{ gap: 6 }}>
                  <span><Icon name="grid" size={13} /> Seat {b.seatLabel}</span>
                  {b.days > 1 && <span className="pill blue">{b.days}-day pass</span>}
                  {(b.status === 'COMPLETED' || b.status === 'CHECKED_IN') && !b.reviewed && <span className="pill warn">★ Rate</span>}
                  <span className="grow" />
                  <b style={{ color: 'var(--fg)', fontSize: 14 }}>{inr(b.amount)}</b>
                </div>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
