import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { studentApi } from '../../api/student';
import Icon from '../../components/Icon';
import { MenuItem, Switch } from '../../components/ui';
import VerifyEmailCard from '../../components/VerifyEmailCard';
import { useAuth } from '../../context/AuthContext';
import type { Study, Wallet } from '../../types';
import { initials, inr } from '../../utils/format';

/** "Me" tab: profile, wallet, study summary and settings - like the APK's account screen. */
export default function Me() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [wallet, setWallet] = useState<Wallet | null>(null);
  const [study, setStudy] = useState<Study | null>(null);
  const [dark, setDark] = useState(() => document.documentElement.getAttribute('data-theme') === 'dark');

  useEffect(() => {
    studentApi.wallet().then(setWallet).catch(() => {});
    studentApi.study().then(setStudy).catch(() => {});
  }, []);

  const setTheme = (d: boolean) => {
    setDark(d);
    document.documentElement.setAttribute('data-theme', d ? 'dark' : 'light');
    try {
      localStorage.setItem('rn_theme', d ? 'dark' : 'light');
    } catch {
      /* ignore */
    }
  };

  if (!user) return null;
  return (
    <div className="narrow">
      <div className="profile-card">
        <div className="av">{initials(user.name)}</div>
        <div className="grow">
          <h2>{user.name}</h2>
          <div className="sm" style={{ opacity: 0.75 }}>{user.email}</div>
          {user.city && <div className="xs" style={{ opacity: 0.7 }}><Icon name="pin" size={12} /> {user.city}</div>}
        </div>
        <button className="icon-btn flat" onClick={() => navigate('/c/profile')} aria-label="Edit profile"><Icon name="edit" /></button>
      </div>

      <div className="mt12"><VerifyEmailCard /></div>

      <div className="wallet-card mt16" onClick={() => navigate('/c/wallet')} role="link" style={{ cursor: 'pointer' }}>
        <small>ReadNest wallet</small>
        <div className="big-num">{wallet ? inr(wallet.balance) : '…'}</div>
        <div className="row mt8" style={{ position: 'relative', zIndex: 1 }}>
          <small className="grow">2% cashback on every wallet booking</small>
          <span className="pill" style={{ background: '#fff2', color: '#fff' }}><Icon name="plus" size={13} /> Add money</span>
        </div>
      </div>

      {study && (
        <div className="stats4 mt12">
          <div className="stat c5"><small>Study streak</small><b>{study.streakDays} days</b></div>
          <div className="stat c2"><small>Achievements</small><b>{study.achievements.filter((a) => a.unlocked).length}/{study.achievements.length}</b></div>
        </div>
      )}

      <div className="sec"><h2>Account</h2></div>
      <div className="menu">
        <MenuItem icon="qr" color="c3" title="My trips" sub="Tickets, receipts and cancellations" onClick={() => navigate('/c/bookings')} />
        <MenuItem icon="heart" color="c5" title="Saved libraries" onClick={() => navigate('/c/saved')} />
        <MenuItem icon="wallet" color="c2" title="Wallet & transactions" onClick={() => navigate('/c/wallet')} />
        <MenuItem icon="flame" color="c4" title="Study & achievements" onClick={() => navigate('/c/study')} />
        <MenuItem icon="bell" color="c6" title="Notifications" onClick={() => navigate('/c/notifications')} />
      </div>

      <div className="sec"><h2>Preferences</h2></div>
      <div className="menu">
        <MenuItem icon="moon" color="c1" title="Dark mode" right={<Switch checked={dark} onChange={setTheme} label="Dark mode" />} />
        <MenuItem icon="user" color="c3" title="Edit profile & location" onClick={() => navigate('/c/profile')} />
        <MenuItem icon="play" color="c2" title="Watch the intro again" onClick={() => {
          try { localStorage.removeItem('rn_onb'); } catch { /* ignore */ }
          logout();
          navigate('/welcome');
        }} />
      </div>

      <div className="sec"><h2>Support</h2></div>
      <div className="menu">
        <MenuItem icon="headset" color="c6" title="Help centre" sub="FAQ and support tickets" onClick={() => navigate('/c/help')} />
        <MenuItem icon="shield" color="c3" title="Cancellation & refund policy" sub="100% if 6h+ before, 50% if 2–6h" onClick={() => navigate('/c/help')} />
        <MenuItem icon="lock" color="c1" title="Privacy" sub="What we store and why" onClick={() => navigate('/privacy')} />
      </div>

      <button className="btn-danger btn-block mt24" onClick={() => { logout(); navigate('/welcome', { replace: true }); }}>
        <Icon name="logout" size={16} /> Log out
      </button>
      <p className="hint tc mt12">ReadNest · your profile is stored in MongoDB, bookings in SQLite</p>
    </div>
  );
}
