import { useCallback, useState } from 'react';
import { bookingsApi } from '../api/bookings';
import { errMsg } from '../api/client';
import type { Booking } from '../types';
import Icon from './Icon';
import QrScanner, { canScan } from './QrScanner';
import { Alert, Sheet } from './ui';

/**
 * Self check-in in two steps:
 *  1. scan the library's desk QR (or type the 6 characters under it)  -> proves you're at the desk
 *  2. share GPS location                                              -> must be within 300 m
 * The server checks both. A faked GPS alone is not enough any more.
 */
export default function CheckInSheet({ booking, open, onClose, onDone }: {
  booking: Booking; open: boolean; onClose: () => void; onDone: (b: Booking) => void;
}) {
  const [mode, setMode] = useState<'scan' | 'type'>(canScan() ? 'scan' : 'type');
  const [code, setCode] = useState('');
  const [step, setStep] = useState<1 | 2>(1);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const scanned = useCallback((text: string) => {
    setCode(text);
    setStep(2);
    setError('');
  }, []);
  const scanError = useCallback((msg: string) => {
    setError(msg);
    setMode('type');
  }, []);

  const submit = () => {
    setBusy(true);
    setError('');
    if (!navigator.geolocation) {
      setBusy(false);
      setError('This browser has no GPS. Please check in at the desk.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (p) =>
        bookingsApi
          .selfCheckIn(booking.id, p.coords.latitude, p.coords.longitude, code)
          .then((b) => {
            onDone(b);
            setStep(1);
            setCode('');
          })
          .catch((e) => {
            setError(errMsg(e));
            if (/code/i.test(errMsg(e))) setStep(1);
          })
          .finally(() => setBusy(false)),
      () => {
        setBusy(false);
        setError('Allow location access to check in, or show your ticket QR at the desk.');
      },
      { enableHighAccuracy: true, timeout: 15000 },
    );
  };

  return (
    <Sheet open={open} onClose={onClose} title="Check in">
      <div className="stepper" style={{ marginBottom: 14 }}><i className="on" /><i className={step === 2 ? 'on' : ''} /></div>

      {step === 1 ? (
        <>
          <p className="sm mut">Step 1 of 2 · Find the <b style={{ color: 'var(--fg)' }}>ReadNest check-in QR</b> at the {booking.libraryName} desk.</p>
          {canScan() && (
            <div className="tabs mt12">
              <button className={mode === 'scan' ? 'on' : ''} onClick={() => setMode('scan')}><Icon name="camera" size={14} /> Scan QR</button>
              <button className={mode === 'type' ? 'on' : ''} onClick={() => setMode('type')}><Icon name="edit" size={14} /> Type code</button>
            </div>
          )}
          <div className="mt12">
            {mode === 'scan' && open ? (
              <QrScanner onResult={scanned} onError={scanError} />
            ) : (
              <>
                <input className="code-input" placeholder="K7P2QX" maxLength={6} value={code} autoFocus
                  onChange={(e) => setCode(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ''))} aria-label="Check-in code" />
                <p className="hint tc">The 6 characters printed under the QR</p>
                <button className="btn-primary btn-block mt12" disabled={code.length !== 6} onClick={() => setStep(2)}>Next</button>
              </>
            )}
          </div>
        </>
      ) : (
        <>
          <div className="center">
            <div className="check sm-check"><Icon name="check" /></div>
            <p className="sm mut mt8">Step 2 of 2 · Desk code captured. Now we confirm you're inside the library (within 300 m).</p>
          </div>
          <button className="btn-primary btn-block btn-lg mt16" onClick={submit} disabled={busy}>
            <Icon name="nav" size={16} /> {busy ? 'Checking your location…' : 'Share location & check in'}
          </button>
          <button className="btn-ghost btn-block mt8" onClick={() => setStep(1)} disabled={busy}>Scan again</button>
        </>
      )}
      <Alert>{error}</Alert>
      <p className="hint tc">Trouble? Show the QR on your ticket to the librarian instead.</p>
    </Sheet>
  );
}
