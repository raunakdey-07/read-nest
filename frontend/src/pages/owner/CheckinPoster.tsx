import { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, Sheet, toast } from '../../components/ui';
import type { CheckinCode } from '../../types';

/**
 * The desk QR poster. Students scan it (or type the code) to self check-in, together with GPS.
 * Print it and stick it at the desk. "New code" makes old posters stop working.
 */
export default function CheckinPoster() {
  const [data, setData] = useState<CheckinCode | null | undefined>(undefined);
  const [libId, setLibId] = useState<number | null>(null);
  const [confirm, setConfirm] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    ownerApi.libraries().then((ls) => {
      if (!ls[0]) return setData(null);
      setLibId(ls[0].id);
      return ownerApi.checkinCode(ls[0].id).then(setData);
    }).catch((e) => setError(errMsg(e)));
  }, []);

  const rotate = async () => {
    if (!libId) return;
    try {
      setData(await ownerApi.rotateCheckinCode(libId));
      setConfirm(false);
      toast('New code created. Print the new poster.', 'ok');
    } catch (e) {
      toast(errMsg(e), 'bad');
    }
  };

  if (data === undefined) return error ? <Alert>{error}</Alert> : <Loader />;
  if (data === null) return <Empty icon="qr" title="Add your library first"><Link to="/o/libraries" className="btn btn-primary mt12">Set up</Link></Empty>;

  return (
    <div className="narrow">
      <div className="no-print">
        <PageHeader title="Desk check-in QR" subtitle="Students scan this at the desk to check in themselves" />
        <div className="tip c6">
          <Icon name="shield" />
          <div className="sm">Self check-in needs <b>both</b> this code and the student's GPS within 300 m, so a faked location alone can't check anyone in.</div>
        </div>
      </div>

      <div className="poster mt16">
        <div className="row" style={{ justifyContent: 'center' }}>
          <img src="/icon.png" alt="" style={{ width: 44, height: 44, borderRadius: 14 }} />
          <div className="brand" style={{ fontSize: 26 }}>Read<b>Nest</b></div>
        </div>
        <h2 className="mt16">{data.libraryName}</h2>
        <p className="mut">Booked a seat? Check yourself in</p>
        <div className="poster-qr"><QRCodeSVG value={data.qrPayload} size={240} /></div>
        <p className="xs mut">Can't scan? Type this code in the app</p>
        <div className="poster-code">{data.code.split('').map((c, i) => <span key={i}>{c}</span>)}</div>
        <ol className="poster-steps">
          <li>Open your ticket in the ReadNest app</li>
          <li>Tap <b>Check in</b> and scan this QR</li>
          <li>Allow location — done!</li>
        </ol>
      </div>

      <div className="row mt16 no-print">
        <button className="btn-primary grow btn-lg" onClick={() => window.print()}><Icon name="print" size={16} /> Print poster</button>
        <button className="btn-ghost" onClick={() => setConfirm(true)}><Icon name="refresh" size={16} /> New code</button>
      </div>
      <p className="hint tc no-print">Keep the poster at the desk. If someone shares a photo of it outside, create a new code.</p>

      <Sheet open={confirm} onClose={() => setConfirm(false)} title="Create a new code?">
        <p className="mut">The current poster will stop working immediately. You'll need to print the new one.</p>
        <div className="row mt16">
          <button className="btn-ghost grow" onClick={() => setConfirm(false)}>Keep current</button>
          <button className="btn-danger grow" onClick={rotate}>Create new code</button>
        </div>
      </Sheet>
    </div>
  );
}
