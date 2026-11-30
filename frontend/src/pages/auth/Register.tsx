import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { Link, Navigate, useNavigate, useParams } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { Alert } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { useGeolocation } from '../../hooks/useGeolocation';
import { homeFor, ROLE_LABEL } from '../../utils/format';
import { reverseGeocodeCity } from '../../utils/geo';
import { SLUG_TO_ROLE } from './Login';
import { appRoles, servesRole, SLUG_OF } from '../../appRole';

/** Create a profile. Students go to MongoDB, librarians/admins go to SQLite (the backend decides). */
export default function Register() {
  const { role: slug = '' } = useParams();
  const role = SLUG_TO_ROLE[slug];
  const { register } = useAuth();
  const navigate = useNavigate();
  const geo = useGeolocation(false); // only when the user taps the button

  const [form, setForm] = useState({ name: '', email: '', phone: '', password: '', city: '', adminCode: '' });
  const [coords, setCoords] = useState<{ lat: number; lng: number } | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  // When the browser returns a position, save it and look up the city name
  useEffect(() => {
    if (!geo.pos) return;
    const p = geo.pos;
    setCoords(p);
    reverseGeocodeCity(p.lat, p.lng).then((city) => {
      if (city) setForm((f) => ({ ...f, city }));
    });
  }, [geo.pos]);

  if (!role) return <Navigate to="/welcome" replace />;
  if (!servesRole(role)) return <Navigate to={`/register/${SLUG_OF[appRoles()[0]]}`} replace />;   // other roles use their own app

  const set = (k: keyof typeof form) => (e: ChangeEvent<HTMLInputElement>) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const user = await register({
        role,
        name: form.name,
        email: form.email,
        phone: form.phone || undefined,
        password: form.password,
        city: form.city || undefined,
        lat: coords?.lat ?? null,
        lng: coords?.lng ?? null,
        adminCode: role === 'ADMIN' ? form.adminCode : undefined,
      });
      navigate(homeFor(user.role), { replace: true });
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="app">
      <div className="page narrow" style={{ paddingTop: 24, margin: '0 auto' }}>
        <Link to="/welcome" className="row">
          <img className="logo" src="/icon.png" alt="" style={{ width: 40, height: 40, borderRadius: 13 }} />
          <div className="brand" style={{ fontSize: 22 }}>Read<b>Nest</b></div>
        </Link>
        <h1 style={{ fontSize: 30, margin: '26px 0 6px' }}>Create your <em>{ROLE_LABEL[role].toLowerCase()}</em> account</h1>
        <p className="mut mt8">
          Saved in <b>{role === 'CONSUMER' ? 'MongoDB' : 'SQLite'}</b>.
        </p>

        <form className="mt24" onSubmit={submit}>
          <Alert>{error}</Alert>
          <label className="field"><span>Full name</span><input required minLength={2} value={form.name} onChange={set('name')} /></label>
          <label className="field"><span>Email</span><input type="email" required value={form.email} onChange={set('email')} /></label>
          <label className="field"><span>Phone (optional)</span><input inputMode="tel" value={form.phone} onChange={set('phone')} /></label>
          <label className="field"><span>Password (min 6 characters)</span><input type="password" required minLength={6} value={form.password} onChange={set('password')} /></label>

          <div className="card" style={{ marginBottom: 12 }}>
            <div className="row">
              <div className="grow">
                <b>Your location</b>
                <div className="xs mut">
                  {coords ? `Location: ${coords.lat.toFixed(4)}, ${coords.lng.toFixed(4)}` : 'Used to show libraries near you'}
                </div>
              </div>
              <button type="button" className="btn-sm btn-teal" onClick={geo.locate} disabled={geo.loading}>
                {geo.loading ? 'Locating…' : coords ? 'Update' : 'Use my location'}
              </button>
            </div>
            {geo.error && <div className="xs mt8" style={{ color: 'var(--bad)' }}>{geo.error}</div>}
          </div>
          <label className="field"><span>City</span><input value={form.city} onChange={set('city')} placeholder="Filled automatically from your location" /></label>

          {role === 'ADMIN' && (
            <label className="field">
              <span>Admin invite code</span>
              <input required value={form.adminCode} onChange={set('adminCode')} placeholder="Ask the platform owner for the code" />
            </label>
          )}

          <button className="btn-primary btn-block mt8" disabled={busy}>
            {busy ? 'Creating…' : 'Create profile'}
          </button>
        </form>

        <p className="hint tc">By creating an account you agree to how we use your data in the <Link to="/privacy" className="ac-text">privacy notice</Link>.</p>

        <p className="center mt24 sm">
          Already have an account? <Link to={`/login/${slug}`} className="bold ac-text">Log in</Link>
        </p>
      </div>
    </div>
  );
}
