import { useCallback, useEffect, useState } from 'react';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import MapView from '../../components/MapView';
import { Alert, Empty, Loader, PageHeader, StatusPill } from '../../components/ui';
import { useAuthedFile } from '../../hooks/useAuthedFile';
import type { Kyc, Library, LibraryStatus } from '../../types';
import { inr } from '../../utils/format';

const TABS: LibraryStatus[] = ['PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED'];

/** One private document (Aadhaar / PAN / UPI QR), loaded with the admin's token. */
function Doc({ ownerId, doc, label }: { ownerId: number; doc: 'aadhaar' | 'pan' | 'upi'; label: string }) {
  const { url, type, error } = useAuthedFile(`/files/kyc/${ownerId}/${doc}`);
  return (
    <div>
      <div className="xs mut" style={{ marginBottom: 4 }}>{label}</div>
      {error ? <span className="xs mut">Not uploaded</span> : !url ? <span className="xs mut">Loading…</span> : type === 'application/pdf' ? (
        <a className="btn btn-ghost btn-sm" href={url} target="_blank" rel="noreferrer">📄 Open PDF</a>
      ) : (
        <a href={url} target="_blank" rel="noreferrer"><img className="doc-preview" src={url} alt={label} /></a>
      )}
    </div>
  );
}

/** Owner identity panel inside a library card. */
function KycPanel({ ownerId, onChange }: { ownerId: number; onChange: () => void }) {
  const [k, setK] = useState<Kyc | null>(null);
  const [show, setShow] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    adminApi.kyc(ownerId).then(setK).catch((e) => setError(errMsg(e)));
  }, [ownerId]);

  if (error) return <Alert>{error}</Alert>;
  if (!k) return null;
  const cls = k.status === 'VERIFIED' ? 'ok' : k.status === 'SUBMITTED' ? 'blue' : 'bad';

  const act = async (fn: () => Promise<Kyc>) => {
    try {
      setK(await fn());
      onChange();
    } catch (e) {
      setError(errMsg(e));
    }
  };

  return (
    <div className="card mt12" style={{ boxShadow: 'none', background: 'var(--bg)' }}>
      <div className="row">
        <b className="grow">🪪 Owner identity</b>
        <span className={`pill ${cls}`}>{k.status.replace('_', ' ').toLowerCase()}</span>
      </div>
      {k.status === 'NOT_SUBMITTED' ? (
        <p className="xs mut mt8">The owner hasn't uploaded documents yet. This library can't be approved.</p>
      ) : (
        <>
          <div className="grid2 mt8 sm">
            <div><span className="mut xs">Name on ID</span><br /><b>{k.fullNameOnId}</b></div>
            <div><span className="mut xs">Aadhaar</span><br /><b>{k.aadhaarMasked}</b></div>
            <div><span className="mut xs">PAN</span><br /><b>{k.panNumber}</b></div>
            <div><span className="mut xs">UPI ID</span><br /><b>{k.upiId}</b></div>
          </div>
          <button className="btn-ghost btn-sm mt12" onClick={() => setShow(!show)}>{show ? 'Hide documents' : 'View documents'}</button>
          {show && (
            <div className="grid2 mt12">
              <Doc ownerId={ownerId} doc="aadhaar" label="Aadhaar" />
              <Doc ownerId={ownerId} doc="pan" label="PAN card" />
              <Doc ownerId={ownerId} doc="upi" label="UPI QR" />
            </div>
          )}
          {k.status !== 'VERIFIED' && (
            <div className="row mt12">
              <button className="btn-teal btn-sm grow" onClick={() => act(() => adminApi.verifyKyc(ownerId))}>Documents OK</button>
              <button className="btn-danger btn-sm grow" onClick={() => {
                const reason = window.prompt('What is wrong with the documents?', 'Aadhaar photo is blurry');
                if (reason !== null) act(() => adminApi.rejectKyc(ownerId, reason));
              }}>Documents not OK</button>
            </div>
          )}
        </>
      )}
    </div>
  );
}

/** Admin reviews libraries submitted by librarians. Only APPROVED ones appear to students. */
export default function Approvals() {
  const [tab, setTab] = useState<LibraryStatus>('PENDING');
  const [list, setList] = useState<Library[] | null>(null);
  const [openMap, setOpenMap] = useState<number | null>(null);
  const [msg, setMsg] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);

  const load = useCallback(() => {
    adminApi.libraries(tab).then(setList).catch((e) => setMsg({ kind: 'error', text: errMsg(e) }));
  }, [tab]);

  useEffect(() => {
    setList(null);
    load();
  }, [load]);

  const act = async (fn: () => Promise<Library>, text: string) => {
    try {
      const l = await fn();
      setMsg({ kind: 'success', text: `${l.name}: ${text}` });
      load();
    } catch (e) {
      setMsg({ kind: 'error', text: errMsg(e) });
    }
  };

  return (
    <div>
      <PageHeader title="Library approvals" subtitle="Check identity, photos, seats and location before approving" />
      <div className="chips">
        {TABS.map((t) => (
          <button key={t} className={`chip ${tab === t ? 'on' : ''}`} onClick={() => setTab(t)}>
            {t.charAt(0) + t.slice(1).toLowerCase()}
          </button>
        ))}
      </div>

      <div className="mt12">
        {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
        {!list ? (
          <Loader />
        ) : list.length === 0 ? (
          <Empty icon="check" title="Nothing to review" />
        ) : (
          list.map((l) => {
            const photos = l.media.filter((m) => m.kind === 'PHOTO');
            const tours = l.media.filter((m) => m.kind === 'TOUR_360').length;
            return (
              <div key={l.id} className="card" style={{ marginBottom: 14 }}>
                <div className="row">
                  <h2 className="grow">{l.name}</h2>
                  <StatusPill status={l.status} />
                </div>
                <p className="sm mut">{l.address}, {l.city}</p>
                <p className="sm mut">👤 Owner: {l.ownerName ?? `#${l.ownerId}`} · {inr(l.pricePerHour)}/hr</p>
                <div className="row wrap mt8" style={{ gap: 6 }}>
                  <span className={`pill ${l.totalSeats > 0 ? 'ok' : 'bad'}`}>{l.totalSeats} seats</span>
                  <span className={`pill ${photos.length > 0 ? 'ok' : 'warn'}`}>{photos.length} photos</span>
                  <span className="pill">{tours} × 360°</span>
                  {l.tourUrl && <a className="pill blue" href={l.tourUrl} target="_blank" rel="noreferrer">Tour link ↗</a>}
                </div>
                {l.description && <p className="sm mt8">{l.description}</p>}
                {l.rejectReason && <p className="xs mt8" style={{ color: 'var(--bad)' }}>Reason: {l.rejectReason}</p>}

                {photos.length > 0 && (
                  <div className="gallery-thumbs mt8">
                    {photos.map((p) => (
                      <a key={p.id} href={p.url} target="_blank" rel="noreferrer"><img src={p.url} alt="" style={{ width: 96, height: 68, objectFit: 'cover', borderRadius: 10 }} /></a>
                    ))}
                  </div>
                )}

                <KycPanel ownerId={l.ownerId} onChange={load} />

                <button className="btn-ghost btn-sm mt12" onClick={() => setOpenMap(openMap === l.id ? null : l.id)}>
                  {openMap === l.id ? 'Hide map' : '🗺️ Check location'}
                </button>
                {openMap === l.id && (
                  <div className="mt8">
                    <MapView center={{ lat: l.lat, lng: l.lng }} height={200} markers={[{ id: l.id, lat: l.lat, lng: l.lng, label: l.name }]} />
                  </div>
                )}

                <div className="row mt12">
                  {l.status !== 'APPROVED' && (
                    <button className="btn-primary btn-sm grow" disabled={l.totalSeats === 0}
                      title={l.totalSeats === 0 ? 'The owner must add seats first' : ''}
                      onClick={() => act(() => adminApi.approve(l.id), 'approved and live')}>
                      Approve
                    </button>
                  )}
                  {l.status === 'PENDING' && (
                    <button className="btn-danger btn-sm grow" onClick={() => {
                      const reason = window.prompt('Why are you rejecting this library?', 'Address could not be verified');
                      if (reason !== null) act(() => adminApi.reject(l.id, reason), 'rejected');
                    }}>
                      Reject
                    </button>
                  )}
                  {l.status === 'APPROVED' && (
                    <button className="btn-danger btn-sm grow" onClick={() => act(() => adminApi.suspend(l.id), 'suspended')}>Suspend</button>
                  )}
                </div>
                {l.status === 'PENDING' && l.totalSeats === 0 && <p className="xs mut mt8">Approve is disabled until the owner adds seats.</p>}
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}
