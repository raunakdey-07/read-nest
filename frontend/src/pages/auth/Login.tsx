import { useEffect, useState, type FormEvent } from 'react';
import { Link, Navigate, useNavigate, useParams } from 'react-router-dom';
import { authApi } from '../../api/auth';
import { errMsg } from '../../api/client';
import OtpInput from '../../components/OtpInput';
import Icon from '../../components/Icon';
import { Alert } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import type { Role } from '../../types';
import { homeFor } from '../../utils/format';
import { appRoles, servesRole, SLUG_OF } from '../../appRole';

/** URL slug -> role. /login/consumer, /login/librarian, /login/admin */
export const SLUG_TO_ROLE: Record<string, Role> = { consumer: 'CONSUMER', librarian: 'LIBRARIAN', admin: 'ADMIN' };

const ALL_SEG: { slug: string; label: string; hint: string; demo: [string, string] }[] = [
  { slug: 'consumer', label: 'Student', hint: 'Students discover libraries and book seats in seconds.', demo: ['student@readnest.local', 'Student@123'] },
  { slug: 'librarian', label: 'Library owner', hint: 'Owners list libraries, manage seats and track earnings.', demo: ['owner@readnest.local', 'Owner@123'] },
  { slug: 'admin', label: 'Admin', hint: 'Admins approve libraries, manage payments and risk.', demo: ['admin@readnest.local', 'Admin@123'] },
];
/** Only the roles this app serves. */
const SEG = ALL_SEG.filter((s) => appRoles().some((r) => SLUG_OF[r] === s.slug));

export default function Login() {
  const { role: slug = '' } = useParams();
  const role = SLUG_TO_ROLE[slug];
  const { login, loginWithCode } = useAuth();
  const [method, setMethod] = useState<'password' | 'code'>('password');
  const [codeSent, setCodeSent] = useState(false);
  const [code, setCode] = useState('');
  const [devConsole, setDevConsole] = useState(false);
  const [wait, setWait] = useState(0);
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [show, setShow] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (wait <= 0) return;
    const t = setTimeout(() => setWait(wait - 1), 1000);
    return () => clearTimeout(t);
  }, [wait]);

  if (!role) return <Navigate to="/welcome" replace />;
  if (!servesRole(role)) return <Navigate to={`/login/${SEG[0].slug}`} replace />;   // e.g. /login/admin in the student app

  const sendCode = async (e?: FormEvent) => {
    e?.preventDefault();
    setError('');
    setBusy(true);
    try {
      const r = await authApi.otpRequest(role, email);
      setCodeSent(true);
      setDevConsole(r.devConsole);
      setWait(r.resendAfterSeconds);
      setCode('');
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  };

  const verifyCode = async (c = code) => {
    if (c.length !== 6) return;
    setError('');
    setBusy(true);
    try {
      const user = await loginWithCode(role, email, c);
      navigate(homeFor(user.role), { replace: true });
    } catch (err) {
      setError(errMsg(err));
      setCode('');
    } finally {
      setBusy(false);
    }
  };
  const seg = SEG.find((s) => s.slug === slug)!;

  const submit = async (e?: FormEvent, creds?: [string, string]) => {
    e?.preventDefault();
    setError('');
    setBusy(true);
    try {
      const user = await login(role, creds?.[0] ?? email, creds?.[1] ?? password);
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
        <h1 style={{ fontSize: 30, margin: '26px 0 6px' }}>Welcome back 👋</h1>
        <p className="mut" style={{ marginBottom: 16 }}>Log in to book and manage study seats.</p>

        {SEG.length > 1 && (
        <div className="seg" style={{ marginBottom: 16 }}>
          {SEG.map((s) => (
            <button key={s.slug} type="button" className={s.slug === slug ? 'on' : ''} onClick={() => navigate(`/login/${s.slug}`, { replace: true })}>
              {s.label}
            </button>
          ))}
        </div>
        )}

        <div className="tabs" style={{ marginBottom: 14 }}>
          <button type="button" className={method === 'password' ? 'on' : ''} onClick={() => { setMethod('password'); setError(''); }}>
            <Icon name="lock" size={14} /> Password
          </button>
          <button type="button" className={method === 'code' ? 'on' : ''} onClick={() => { setMethod('code'); setError(''); }}>
            <Icon name="mail" size={14} /> Email code
          </button>
        </div>

        {method === 'password' ? (
        <form onSubmit={submit}>
            <Alert>{error}</Alert>
            <label className="field">
              <span>Email</span>
              <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" placeholder="you@example.com" />
            </label>
            <label className="field">
              <span>Password</span>
              <div className="row" style={{ gap: 8 }}>
                <input type={show ? 'text' : 'password'} required value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" />
                <button type="button" className="icon-btn flat" onClick={() => setShow(!show)} aria-label={show ? 'Hide password' : 'Show password'}>
                  <Icon name={show ? 'eye' : 'lock'} />
                </button>
              </div>
            </label>
            <button className="btn-primary btn-block btn-lg mt8" disabled={busy}>
              {busy ? 'Logging in…' : 'Log in'}
            </button>
          </form>
        ) : !codeSent ? (
          <form onSubmit={sendCode}>
            <Alert>{error}</Alert>
            <label className="field">
              <span>Email</span>
              <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" placeholder="you@example.com" />
            </label>
            <button className="btn-primary btn-block btn-lg mt8" disabled={busy || !email}>
              {busy ? 'Sending…' : 'Send me a 6-digit code'}
            </button>
            <p className="hint tc">No password needed. The code works for 10 minutes.</p>
          </form>
        ) : (
          <div className="otp-card">
            <span className="ico-tile c3" style={{ margin: '0 auto' }}><Icon name="mail" size={22} /></span>
            <h2 className="tc mt12">Check your email</h2>
            <p className="sm mut tc mt8">We sent a 6-digit code to <b style={{ color: 'var(--fg)' }}>{email}</b> if it has a {seg.label.toLowerCase()} account.</p>
            {devConsole && (
              <div className="banner mt12"><Icon name="info" /><div className="xs">Email isn't set up on this server yet, so the code is printed in the <b>backend terminal</b>.</div></div>
            )}
            <div className="mt16"><OtpInput value={code} onChange={setCode} onComplete={verifyCode} disabled={busy} /></div>
            <Alert>{error}</Alert>
            <button className="btn-primary btn-block btn-lg mt12" disabled={busy || code.length !== 6} onClick={() => verifyCode()}>
              {busy ? 'Checking…' : 'Log in'}
            </button>
            <div className="row mt12" style={{ justifyContent: 'space-between' }}>
              <button className="btn-ghost btn-sm" onClick={() => { setCodeSent(false); setError(''); }}>Change email</button>
              <button className="btn-ghost btn-sm" disabled={wait > 0 || busy} onClick={() => sendCode()}>
                {wait > 0 ? `Resend in ${wait}s` : 'Resend code'}
              </button>
            </div>
          </div>
        )}
        <p className="hint tc mt12">{seg.hint}</p>

        {import.meta.env.DEV && (   // the demo accounts exist only on a laptop, never on the real server
        <div className="card mt24 row" style={{ boxShadow: 'none' }}>
          <span className="ico-tile c2"><Icon name="zap" size={18} /></span>
          <div className="grow">
            <b className="sm">Try the demo account</b>
            <div className="xs mut">{seg.demo[0]}</div>
          </div>
          <button className="btn-sm" disabled={busy} onClick={() => submit(undefined, seg.demo)}>Use it</button>
        </div>
        )}

        <p className="center mt24 sm">
          New here? <Link to={`/register/${slug}`} className="bold ac-text">Create an account</Link>
        </p>
      </div>
    </div>
  );
}
