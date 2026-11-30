import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import { Alert, Loader, PageHeader, StatusPill } from '../../components/ui';
import type { Kyc, Library } from '../../types';
import { inr } from '../../utils/format';

/** One owner = one library. Shows a setup checklist until the library is ready for review. */
export default function OwnerLibraries() {
  const [libs, setLibs] = useState<Library[] | null>(null);
  const [kyc, setKyc] = useState<Kyc | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    ownerApi.libraries().then(setLibs).catch((e) => setError(errMsg(e)));
    ownerApi.kyc().then(setKyc).catch(() => {});
  }, []);

  if (!libs || !kyc) return error ? <Alert>{error}</Alert> : <Loader />;
  const lib = libs[0];
  const kycDone = kyc.status === 'SUBMITTED' || kyc.status === 'VERIFIED';
  const photos = lib ? lib.media.filter((m) => m.kind === 'PHOTO').length : 0;

  const steps = [
    { done: kycDone, title: 'Verify your identity', sub: 'Aadhaar, PAN and UPI payment QR', to: '/o/kyc', cta: kycDone ? 'View' : 'Start' },
    { done: !!lib, title: 'Register your library', sub: 'Name, address, map pin, price', to: lib ? `/o/libraries/${lib.id}/edit` : '/o/libraries/new', cta: lib ? 'Edit' : 'Add', locked: !kycDone },
    { done: photos > 0, title: 'Add photos & 360° tour', sub: `${photos} photo${photos === 1 ? '' : 's'} uploaded`, to: lib ? `/o/libraries/${lib.id}/media` : '', cta: 'Open', locked: !lib },
    { done: !!lib && lib.totalSeats > 0, title: 'Set up seats', sub: lib ? `${lib.totalSeats} active seats` : 'Rows and seat types', to: lib ? `/o/libraries/${lib.id}/seats` : '', cta: 'Open', locked: !lib },
  ];

  return (
    <div>
      <PageHeader title="My library" subtitle="Each owner can list one library" />
      <Alert>{error}</Alert>
      {kyc.status === 'REJECTED' && <Alert>Your documents were rejected: {kyc.rejectReason}. <Link to="/o/kyc" className="bold">Upload again</Link></Alert>}

      {lib && (
        <div className="card" style={{ marginBottom: 16 }}>
          <div className="row">
            <h2 className="grow">{lib.name}</h2>
            <StatusPill status={lib.status} />
          </div>
          <p className="sm mut">{lib.address}, {lib.city} · {inr(lib.pricePerHour)}/hr · {lib.totalSeats} seats · {photos} photos</p>
          {lib.status === 'REJECTED' && lib.rejectReason && <Alert>Rejected: {lib.rejectReason}. Fix it and save to send it for review again.</Alert>}
          {lib.status === 'PENDING' && (
            <p className="xs mut mt8">⏳ Waiting for admin approval. {lib.totalSeats === 0 ? 'Add seats first - libraries without seats can’t be approved.' : ''}</p>
          )}
          {lib.status === 'APPROVED' && <p className="xs mt8" style={{ color: 'var(--ok)' }}>✔ Live - students nearby can book seats.</p>}
        </div>
      )}

      <div className="checklist">
        {steps.map((s, i) => (
          <div key={s.title} className={`step ${s.done ? 'done' : ''}`} style={{ opacity: s.locked ? 0.5 : 1 }}>
            <span className="num">{s.done ? "✓" : i + 1}</span>
            <div className="grow">
              <b>{s.title}</b>
              <div className="xs mut">{s.sub}</div>
            </div>
            {!s.locked && s.to && <Link to={s.to} className={`btn btn-sm ${s.done ? 'btn-ghost' : 'btn-primary'}`}>{s.cta}</Link>}
          </div>
        ))}
      </div>
    </div>
  );
}
