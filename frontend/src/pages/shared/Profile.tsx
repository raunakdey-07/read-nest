import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { authApi } from '../../api/auth';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, PageHeader } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { useGeolocation } from '../../hooks/useGeolocation';
import { initials, ROLE_LABEL } from '../../utils/format';

/** Same page for all three roles: edit profile, save current location, log out. */
export default function Profile() {
  const { user, setUser, logout } = useAuth();
  const navigate = useNavigate();
  const geo = useGeolocation(false);
  const [form, setForm] = useState({ name: '', phone: '', city: '' });
  const [msg, setMsg] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (user) setForm({ name: user.name, phone: user.phone ?? '', city: user.city ?? '' });
  }, [user]);

  const save = async (lat?: number | null, lng?: number | null) => {
    if (!user) return;
    setBusy(true);
    setMsg(null);
    try {
      const p = await authApi.updateMe({ ...form, lat: lat ?? user.lat, lng: lng ?? user.lng });
      setUser(p);
      setMsg({ kind: 'success', text: 'Profile saved' });
    } catch (e) {
      setMsg({ kind: 'error', text: errMsg(e) });
    } finally {
      setBusy(false);
    }
  };

  // Save the new location as soon as the browser gives it to us
  useEffect(() => {
    if (geo.pos) save(geo.pos.lat, geo.pos.lng);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [geo.pos]);

  if (!user) return null;

  return (
    <div className="narrow">
      <PageHeader title="Edit profile" back={() => navigate(-1)} />
      <div className="profile-card">
        <div className="av">{initials(user.name)}</div>
        <div className="grow">
          <h2>{user.name}</h2>
          <div className="sm" style={{ opacity: 0.75 }}>{user.email}</div>
          <div className="row mt8" style={{ gap: 6 }}>
            <span className="pill">{ROLE_LABEL[user.role]}</span>
            <span className="pill blue">Stored in {user.store}</span>
          </div>
        </div>
      </div>

      <div className="card mt16">
        {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
        <label className="field"><span>Name</span><input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></label>
        <label className="field"><span>Phone</span><input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></label>
        <label className="field"><span>City</span><input value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} /></label>
        <div className="row">
          <button className="btn-primary grow" disabled={busy} onClick={() => save()}>Save</button>
          <button className="btn-ghost grow" onClick={geo.locate} disabled={geo.loading}>
            <Icon name="nav" size={16} /> {geo.loading ? 'Locating…' : 'Update location'}
          </button>
        </div>
        <p className="xs mut mt8">
          Saved location: {user.lat != null && user.lng != null ? `${user.lat.toFixed(4)}, ${user.lng.toFixed(4)}` : 'not set'}
          {geo.error && <span style={{ color: 'var(--bad)' }}> · {geo.error}</span>}
        </p>
      </div>

      <button
        className="btn-danger btn-block mt24"
        onClick={() => {
          logout();
          navigate('/welcome', { replace: true });
        }}
      >
        Log out
      </button>
    </div>
  );
}
