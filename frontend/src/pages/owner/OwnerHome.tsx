import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import { Alert, Loader, RatingBadge, Stat, StatusPill } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import type { Booking, Kyc, Library, OwnerStats } from '../../types';
import { libraryArt } from '../../utils/art';
import { inr, todayISO } from '../../utils/format';

const QUICK: { to: string; icon: string; label: string; color: string }[] = [
  { to: '/o/seats', icon: 'grid', label: 'Live seats', color: 'c3' },
  { to: '/o/bookings', icon: 'list', label: 'Check in', color: 'c6' },
  { to: '/o/checkin-qr', icon: 'qr', label: 'Desk QR', color: 'c5' },
  { to: '/o/pricing', icon: 'percent', label: 'Pricing', color: 'c2' },
  { to: '/o/offers', icon: 'tag', label: 'Offers', color: 'c5' },
  { to: '/o/reviews', icon: 'star', label: 'Reviews', color: 'c4' },
  { to: '/o/insights', icon: 'trend', label: 'Insights', color: 'c1' },
  { to: '/o/earnings', icon: 'wallet', label: 'Earnings', color: 'c2' },
];

/** Librarian dashboard: "Run your library". */
export default function OwnerHome() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [stats, setStats] = useState<OwnerStats | null>(null);
  const [today, setToday] = useState<Booking[]>([]);
  const [kyc, setKyc] = useState<Kyc | null>(null);
  const [lib, setLib] = useState<Library | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    ownerApi.stats().then(setStats).catch((e) => setError(errMsg(e)));
    ownerApi.bookings(todayISO()).then(setToday).catch(() => {});
    ownerApi.kyc().then(setKyc).catch(() => {});
    ownerApi.libraries().then((l) => setLib(l[0] ?? null)).catch(() => {});
  }, []);

  if (!stats) return error ? <Alert>{error}</Alert> : <Loader />;
  const arriving = today.filter((b) => b.status === 'CONFIRMED');

  return (
    <div>
      <h1>Run your <em>library</em></h1>
      <p className="mut sm mt8">Welcome back, {user?.name.split(' ')[0]}. Here's today at a glance.</p>

      {kyc && kyc.status === 'NOT_SUBMITTED' && (
        <Link to="/o/kyc" className="banner mt16" style={{ background: 'var(--c2)' }}>
          <Icon name="shield" />
          <div className="grow">
            <b>Step 1: verify your identity</b>
            <div className="xs" style={{ opacity: 0.75 }}>Upload Aadhaar, PAN and your UPI QR to start listing</div>
          </div>
          <Icon name="chev-r" />
        </Link>
      )}
      {kyc && kyc.status === 'REJECTED' && <Alert>Your documents were rejected: {kyc.rejectReason}. <Link to="/o/kyc" className="bold">Upload again</Link></Alert>}

      {lib ? (
        <div className="bk mt16" onClick={() => navigate('/o/libraries')} role="link" style={{ marginBottom: 0 }}>
          <img src={lib.coverUrl ?? libraryArt(lib.name, 0, lib.id)} alt="" />
          <div className="grow" style={{ minWidth: 0 }}>
            <div className="row"><h3 className="grow ell">{lib.name}</h3><StatusPill status={lib.status} /></div>
            <p className="xs mut ell">{lib.address}, {lib.city}</p>
            <div className="row mt8" style={{ gap: 8 }}>
              <RatingBadge rating={stats.rating} count={stats.reviewCount} />
              <span className="xs mut">{stats.totalSeats} seats · {lib.zones.length} zones</span>
            </div>
          </div>
        </div>
      ) : (
        <div className="card mt16 row">
          <span className="ico-tile c2"><Icon name="plus" /></span>
          <div className="grow"><b>Add your library</b><div className="xs mut">One library per owner. Admin approves it before it goes live.</div></div>
          <Link to={kyc && kyc.status !== 'NOT_SUBMITTED' ? '/o/libraries/new' : '/o/kyc'} className="btn btn-primary btn-sm">Start</Link>
        </div>
      )}

      <div className="stats4 wide mt16">
        <Stat label="Revenue today" value={inr(stats.revenueToday)} color="c3" icon="wallet" />
        <Stat label="Occupancy" value={`${stats.occupancyPercent}%`} color="c1" icon="pulse" />
        <Stat label="Bookings today" value={stats.bookingsToday} color="c2" icon="cal" />
        <Stat label="Checked in now" value={stats.checkedInNow} color="c5" icon="users" />
      </div>

      <div className="sec"><h2>Manage</h2></div>
      <div className="grid4">
        {QUICK.map((q) => (
          <Link key={q.to} to={q.to} className="quick">
            <span className={`ico-tile ${q.color}`}><Icon name={q.icon} size={20} /></span>
            <span>{q.label}</span>
          </Link>
        ))}
      </div>

      <div className="sec">
        <h2 className="grow">Arriving today</h2>
        <Link to="/o/bookings" className="lnk">See all</Link>
      </div>
      {arriving.length === 0 ? (
        <div className="card center mut sm">No one else is expected today.</div>
      ) : (
        <div className="card" style={{ padding: '4px 16px' }}>
          {arriving.slice(0, 8).map((b) => (
            <div key={b.id} className="list-row">
              <div className="avatar">{(b.consumerName ?? '?').charAt(0)}</div>
              <div className="grow">
                <b className="sm">{b.consumerName}</b>
                <div className="xs mut">Seat {b.seatLabel} · {b.slotLabel}{b.days > 1 ? ` · ${b.days}-day pass` : ''}</div>
              </div>
              <span className={`pill ${b.paid ? 'ok' : 'warn'}`}>{b.paid ? 'Paid' : inr(b.amount)}</span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
