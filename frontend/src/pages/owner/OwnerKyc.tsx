import { useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import { Alert, Loader, PageHeader } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { useAuthedFile } from '../../hooks/useAuthedFile';
import type { Kyc, KycStatus } from '../../types';

const STATUS: Record<KycStatus, [string, string]> = {
  NOT_SUBMITTED: ['warn', 'Not submitted'],
  SUBMITTED: ['blue', 'Waiting for admin review'],
  VERIFIED: ['ok', 'Verified'],
  REJECTED: ['bad', 'Rejected'],
};

/** Shows a document the owner already uploaded (loaded with the login token). */
function SavedDoc({ ownerId, doc, label }: { ownerId: string; doc: 'aadhaar' | 'pan' | 'upi'; label: string }) {
  const { url, type, error } = useAuthedFile(`/files/kyc/${ownerId}/${doc}`);
  if (error) return <p className="xs mut">Could not load {label}</p>;
  if (!url) return <p className="xs mut">Loading {label}…</p>;
  return type === 'application/pdf' ? (
    <a className="btn btn-ghost btn-sm" href={url} target="_blank" rel="noreferrer">📄 Open {label} (PDF)</a>
  ) : (
    <img className="doc-preview" src={url} alt={label} />
  );
}

function FilePick({ label, hint, file, onPick, accept }: { label: string; hint: string; file: File | null; onPick: (f: File | null) => void; accept: string }) {
  return (
    <label className={`upload-box ${file ? 'done' : ''}`}>
      <b>{file ? `✔ ${file.name}` : label}</b>
      <span className="xs">{file ? 'Tap to choose a different file' : hint}</span>
      <input type="file" accept={accept} onChange={(e) => onPick(e.target.files?.[0] ?? null)} />
    </label>
  );
}

/** Librarian identity verification: Aadhaar + PAN for identity, UPI ID + QR for receiving payments. */
export default function OwnerKyc() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [kyc, setKyc] = useState<Kyc | null>(null);
  const [form, setForm] = useState({ fullName: '', aadhaarNumber: '', panNumber: '', upiId: '' });
  const [aadhaarFile, setAadhaarFile] = useState<File | null>(null);
  const [panFile, setPanFile] = useState<File | null>(null);
  const [upiQrFile, setUpiQrFile] = useState<File | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [consent, setConsent] = useState(false);

  useEffect(() => {
    ownerApi
      .kyc()
      .then((k) => {
        setKyc(k);
        setForm({ fullName: k.fullNameOnId ?? user?.name ?? '', aadhaarNumber: '', panNumber: k.panNumber ?? '', upiId: k.upiId ?? '' });
      })
      .catch((e) => setError(errMsg(e)));
  }, [user]);

  if (!kyc) return error ? <Alert>{error}</Alert> : <Loader />;
  const first = kyc.status === 'NOT_SUBMITTED';
  const [cls, label] = STATUS[kyc.status];

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const fd = new FormData();
      fd.append('fullName', form.fullName);
      if (form.aadhaarNumber) fd.append('aadhaarNumber', form.aadhaarNumber);
      fd.append('panNumber', form.panNumber);
      fd.append('upiId', form.upiId);
      if (aadhaarFile) fd.append('aadhaarFile', aadhaarFile);
      if (panFile) fd.append('panFile', panFile);
      if (upiQrFile) fd.append('upiQrFile', upiQrFile);
      fd.append('consent', String(consent));
      const k = await ownerApi.submitKyc(fd);
      setKyc(k);
      setAadhaarFile(null);
      setPanFile(null);
      setUpiQrFile(null);
      // first time: go straight on to registering the library
      if (first) navigate('/o/libraries/new');
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit}>
      <Link to="/o" className="mut sm">← Dashboard</Link>
      <div className="mt12">
        <PageHeader title="Verify your identity" subtitle="Required once before you can list your library" right={<span className={`pill ${cls}`}>{label}</span>} />
      </div>
      {kyc.status === 'REJECTED' && <Alert>Admin note: {kyc.rejectReason}. Please upload clearer documents.</Alert>}
      <Alert kind="info">
        Your documents are visible only to you and ReadNest admins. We store only the last 4 digits of your Aadhaar number,
        and <b>we delete the Aadhaar and PAN images once an admin has verified them</b>.
        You may upload a <b>masked Aadhaar</b> (first 8 digits hidden).
      </Alert>

      <div className="card">
        <h2>1. Identity</h2>
        <label className="field mt12"><span>Full name as on your ID</span><input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} /></label>
        <label className="field">
          <span>Aadhaar number (12 digits){kyc.aadhaarMasked ? ` · saved: ${kyc.aadhaarMasked}` : ''}</span>
          <input inputMode="numeric" maxLength={14} required={!kyc.aadhaarMasked} placeholder={kyc.aadhaarMasked ? 'Leave empty to keep the saved one' : '1234 5678 9012'}
            value={form.aadhaarNumber} onChange={(e) => setForm({ ...form, aadhaarNumber: e.target.value.replace(/[^\d ]/g, '') })} />
        </label>
        {kyc.idFilesDeleted && (
          <p className="xs ok-text mb8">✔ Verified earlier. The ID images were deleted for your privacy; upload again only if asked.</p>
        )}
        <div className="grid2">
          <div>
            <FilePick label="Upload Aadhaar" hint="Photo or PDF, max 5 MB" file={aadhaarFile} onPick={setAadhaarFile} accept="image/*,application/pdf" />
            {kyc.hasAadhaarFile && !aadhaarFile && user && <div className="mt8"><SavedDoc ownerId={user.id} doc="aadhaar" label="Aadhaar" /></div>}
          </div>
          <div>
            <FilePick label="Upload PAN card" hint="Photo or PDF, max 5 MB" file={panFile} onPick={setPanFile} accept="image/*,application/pdf" />
            {kyc.hasPanFile && !panFile && user && <div className="mt8"><SavedDoc ownerId={user.id} doc="pan" label="PAN" /></div>}
          </div>
        </div>
        <label className="field mt12"><span>PAN number</span>
          <input required maxLength={10} placeholder="ABCDE1234F" value={form.panNumber} onChange={(e) => setForm({ ...form, panNumber: e.target.value.toUpperCase() })} />
        </label>
      </div>

      <div className="card mt16">
        <h2>2. Receive payments</h2>
        <p className="sm mut mt8">Students who choose "Pay by UPI" scan this QR. Money goes straight to your account.</p>
        <label className="field mt12"><span>UPI ID</span>
          <input required placeholder="yourname@okaxis" value={form.upiId} onChange={(e) => setForm({ ...form, upiId: e.target.value.trim() })} />
        </label>
        <FilePick label="Upload your UPI QR code" hint="Screenshot from GPay / PhonePe / Paytm (image)" file={upiQrFile} onPick={setUpiQrFile} accept="image/*" />
        {kyc.hasUpiQr && !upiQrFile && user && <div className="mt8" style={{ maxWidth: 240 }}><SavedDoc ownerId={user.id} doc="upi" label="UPI QR" /></div>}
      </div>

      <label className="consent mt16">
        <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} />
        <span className="sm">
          I agree that ReadNest may use my Aadhaar, PAN and UPI details <b>only to verify my identity and pay me</b>,
          keeps the last 4 Aadhaar digits and PAN number while my library is listed, and deletes the ID images after verification.
          I can ask for my data to be deleted. <Link to="/privacy" target="_blank" className="ac-text">Read the privacy notice</Link>
        </span>
      </label>

      <Alert>{error}</Alert>
      <button className="btn-primary btn-block mt16" disabled={busy || !consent}>
        {busy ? 'Uploading…' : first ? 'Submit and register my library' : 'Save changes (goes back for review)'}
      </button>
    </form>
  );
}
