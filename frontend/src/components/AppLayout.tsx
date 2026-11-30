import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import type { Role } from '../types';
import { greeting, homeFor, ROLE_LABEL } from '../utils/format';
import Icon from './Icon';
import DemoBanner from './DemoBanner';
import NotificationBell from './NotificationBell';
import { ToastHost } from './ui';

/** The dark pill dock is different for each role - this is what makes the interface "change". */
const TABS: Record<Role, { to: string; label: string; icon: string; end?: boolean }[]> = {
  CONSUMER: [
    { to: '/c', label: 'Explore', icon: 'search', end: true },
    { to: '/c/saved', label: 'Saved', icon: 'heart' },
    { to: '/c/bookings', label: 'Trips', icon: 'qr' },
    { to: '/c/study', label: 'Study', icon: 'flame' },
    { to: '/c/me', label: 'Me', icon: 'user' },
  ],
  LIBRARIAN: [
    { to: '/o', label: 'Home', icon: 'home', end: true },
    { to: '/o/seats', label: 'Seats', icon: 'grid' },
    { to: '/o/bookings', label: 'Bookings', icon: 'list' },
    { to: '/o/earnings', label: 'Earnings', icon: 'wallet' },
    { to: '/o/more', label: 'More', icon: 'more' },
  ],
  ADMIN: [
    { to: '/a', label: 'Overview', icon: 'chart', end: true },
    { to: '/a/approvals', label: 'Approvals', icon: 'check' },
    { to: '/a/money', label: 'Money', icon: 'wallet' },
    { to: '/a/risk', label: 'Risk', icon: 'shield' },
    { to: '/a/more', label: 'More', icon: 'more' },
  ],
};

export default function AppLayout() {
  const { user } = useAuth();
  const [dark, setDark] = useState(() => localStorage.getItem('rn_theme') === 'dark');

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
    localStorage.setItem('rn_theme', dark ? 'dark' : 'light');
  }, [dark]);

  if (!user) return null;
  const base = homeFor(user.role);
  const first = user.name.split(' ')[0];

  return (
    <div className="app">
      <DemoBanner role={user.role} />
      <header className="topbar">
        <Link to={base} className="row grow" style={{ minWidth: 0 }}>
          <img className="logo" src="/icon.png" alt="ReadNest" />
          <div className="who">
            {user.role === 'CONSUMER' ? (
              <>
                <small>{greeting()}</small>
                <div className="greet ell">Hi {first} 👋</div>
              </>
            ) : (
              <>
                <div className="brand">Read<b>Nest</b></div>
                <small className="ell">{ROLE_LABEL[user.role]} · {user.name}</small>
              </>
            )}
          </div>
        </Link>
        <NotificationBell to={`${base}/notifications`} />
        <button className="icon-btn" onClick={() => setDark(!dark)} title={dark ? 'Light mode' : 'Dark mode'} aria-label="Toggle theme">
          <Icon name={dark ? 'sun' : 'moon'} />
        </button>
      </header>

      <main className="page">
        <Outlet />
      </main>

      <nav className="dock" aria-label="Main">
        {TABS[user.role].map((t) => (
          <NavLink key={t.to} to={t.to} end={t.end}>
            <Icon name={t.icon} />
            {t.label}
          </NavLink>
        ))}
      </nav>
      <ToastHost />
    </div>
  );
}
