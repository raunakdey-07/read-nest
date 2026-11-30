import { useState } from 'react';
import { authApi } from '../api/auth';
import { errMsg } from '../api/client';
import { useAuth } from '../context/AuthContext';
import Icon from './Icon';
import OtpInput from './OtpInput';
import { Alert, Sheet, toast } from './ui';

/** "Verify your email" banner + code sheet. Hidden once the email is verified. */
export default function VerifyEmailCard() {
  const { user, setUser } = useAuth();
  const [open, setOpen] = useState(false);
  const [code, setCode] = useState('');
  const [devConsole, setDevConsole] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  if (!user || user.emailVerified) return null;

  const send = async () => {
    setError('');
    setBusy(true);
    try {
      const r = await authApi.verifyEmailSend();
      setDevConsole(r.devConsole);
      setCode('');
      setOpen(true);
    } catch (e) {
      toast(errMsg(e), 'bad');
    } finally {
      setBusy(false);
    }
  };
  const confirm = async (c = code) => {
    setBusy(true);
    setError('');
    try {
      setUser(await authApi.verifyEmailConfirm(c));
      setOpen(false);
      toast('Email verified', 'ok');
    } catch (e) {
      setError(errMsg(e));
      setCode('');
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="banner verify-banner">
        <Icon name="mail" />
        <div className="grow">
          <b className="sm">Verify your email</b>
          <div className="xs mut">So you can log in with a code and get booking receipts.</div>
        </div>
        <button className="btn-sm" onClick={send} disabled={busy}>{busy ? '…' : 'Verify'}</button>
      </div>
      <Sheet open={open} onClose={() => setOpen(false)} title="Enter the 6-digit code">
        <p className="sm mut">Sent to <b style={{ color: 'var(--fg)' }}>{user.email}</b>. It works for 10 minutes.</p>
        {devConsole && <p className="hint">Email isn't set up on this server yet: the code is printed in the backend terminal.</p>}
        <div className="mt16"><OtpInput value={code} onChange={setCode} onComplete={confirm} disabled={busy} /></div>
        <Alert>{error}</Alert>
        <button className="btn-primary btn-block mt16" onClick={() => confirm()} disabled={busy || code.length !== 6}>Verify email</button>
      </Sheet>
    </>
  );
}
