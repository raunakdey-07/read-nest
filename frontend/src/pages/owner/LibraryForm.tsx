import { useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import MapView from '../../components/MapView';
import { Alert, Loader } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { useGeolocation } from '../../hooks/useGeolocation';
import type { LatLng, LibraryRequest } from '../../types';
import { AMENITIES } from '../../utils/format';

const EMPTY: LibraryRequest = {
  name: '', description: '', address: '', city: '', lat: 0, lng: 0, pricePerHour: 40,
  openTime: '06:00', closeTime: '22:00', open24x7: false, amenities: ['wifi'], phone: '', tourUrl: '',
  weekDiscount: 10, monthDiscount: 20,
  rules: 'Keep phones on silent\nNo food at the desks\nCarry your booking QR or code',
  peakPercent: 0, peakSlot: 'EVENING', weekendPercent: 0,
};

/** Create (/o/libraries/new) or edit (/o/libraries/5/edit) a library. Tap the map to place it. */
export default function LibraryForm() {
  const { id } = useParams();
  const editing = Boolean(id);
  const navigate = useNavigate();
  const { user } = useAuth();
  const geo = useGeolocation(false);

  const [form, setForm] = useState<LibraryRequest>(EMPTY);
  const [pin, setPin] = useState<LatLng | null>(null);
  const [loading, setLoading] = useState(editing);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!id) {
      setForm((f) => ({ ...f, city: user?.city ?? '' }));
      if (user?.lat != null && user?.lng != null) setPin({ lat: user.lat, lng: user.lng });
      return;
    }
    ownerApi
      .library(id)
      .then((l) => {
        setForm({
          name: l.name, description: l.description ?? '', address: l.address, city: l.city, lat: l.lat, lng: l.lng,
          pricePerHour: l.pricePerHour, openTime: l.openTime ?? '06:00', closeTime: l.closeTime ?? '22:00',
          open24x7: l.open24x7, amenities: l.amenities, phone: l.phone ?? '', tourUrl: l.tourUrl ?? '',
          weekDiscount: l.weekDiscount, monthDiscount: l.monthDiscount, rules: l.rules ?? '',
          peakPercent: l.peakPercent, peakSlot: l.peakSlot, weekendPercent: l.weekendPercent,
        });
        setPin({ lat: l.lat, lng: l.lng });
      })
      .catch((e) => setError(errMsg(e)))
      .finally(() => setLoading(false));
  }, [id, user]);

  useEffect(() => {
    if (geo.pos) setPin(geo.pos);
  }, [geo.pos]);

  const set = <K extends keyof LibraryRequest>(k: K, v: LibraryRequest[K]) => setForm((f) => ({ ...f, [k]: v }));
  const toggleAmenity = (k: string) =>
    set('amenities', form.amenities.includes(k) ? form.amenities.filter((a) => a !== k) : [...form.amenities, k]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!pin) {
      setError('Set the library location: tap "Use my location" or tap on the map.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const body = { ...form, lat: pin.lat, lng: pin.lng };
      if (editing && id) {
        await ownerApi.update(id, body);
        navigate('/o/libraries');
      } else {
        const created = await ownerApi.create(body);
        navigate(`/o/libraries/${created.id}/media`); // next step: photos
      }
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  };

  if (loading) return <Loader />;

  return (
    <form onSubmit={submit}>
      <Link to="/o/libraries" className="mut sm">← My libraries</Link>
      <h1 className="mt12">{editing ? 'Edit library' : 'Register a library'}</h1>
      {!editing && <p className="mut sm mt8">Each owner can list one library. An admin reviews it before it goes live. Next you'll add photos and seats.</p>}

      <div className="mt16">
        <Alert>{error}</Alert>
        {error.includes('identity') && <Link to="/o/kyc" className="btn btn-primary btn-sm" style={{ marginBottom: 12 }}>Verify my identity</Link>}
        <label className="field"><span>Library name</span><input required value={form.name} onChange={(e) => set('name', e.target.value)} /></label>
        <label className="field"><span>Description</span><textarea value={form.description} onChange={(e) => set('description', e.target.value)} /></label>
        <label className="field"><span>Address</span><input required value={form.address} onChange={(e) => set('address', e.target.value)} /></label>
        <div className="grid2">
          <label className="field"><span>City</span><input required value={form.city} onChange={(e) => set('city', e.target.value)} /></label>
          <label className="field"><span>Phone</span><input value={form.phone} onChange={(e) => set('phone', e.target.value)} /></label>
        </div>

        <div className="row" style={{ marginBottom: 8 }}>
          <b className="grow">Location on map</b>
          <button type="button" className="btn-sm btn-teal" onClick={geo.locate} disabled={geo.loading}>
            {geo.loading ? 'Locating…' : 'Use my location'}
          </button>
        </div>
        <MapView center={pin ?? { lat: 22.5726, lng: 88.3639 }} zoom={pin ? 16 : 11} height={240} onPick={setPin} picked={pin} />
        <p className="xs mut mt8">{pin ? `Pinned at ${pin.lat.toFixed(5)}, ${pin.lng.toFixed(5)} — tap the map to adjust` : 'Tap the map where your library is'}</p>

        <div className="grid2 mt16">
          <label className="field"><span>Price per hour (₹)</span><input type="number" min={1} required value={form.pricePerHour} onChange={(e) => set('pricePerHour', Number(e.target.value))} /></label>
          <label className="field">
            <span>Open 24×7?</span>
            <select value={form.open24x7 ? 'yes' : 'no'} onChange={(e) => set('open24x7', e.target.value === 'yes')}>
              <option value="no">No</option>
              <option value="yes">Yes</option>
            </select>
          </label>
        </div>
        {!form.open24x7 && (
          <div className="grid2">
            <label className="field"><span>Opens</span><input type="time" value={form.openTime} onChange={(e) => set('openTime', e.target.value)} /></label>
            <label className="field"><span>Closes</span><input type="time" value={form.closeTime} onChange={(e) => set('closeTime', e.target.value)} /></label>
          </div>
        )}

        <b>Passes</b>
        <p className="xs mut">Students can book the same seat for 7 or 30 days. Give them a discount for committing.</p>
        <div className="grid2 mt8">
          <label className="field"><span>7-day pass discount (%)</span><input type="number" min={0} max={60} value={form.weekDiscount} onChange={(e) => set('weekDiscount', Number(e.target.value))} /></label>
          <label className="field"><span>30-day pass discount (%)</span><input type="number" min={0} max={70} value={form.monthDiscount} onChange={(e) => set('monthDiscount', Number(e.target.value))} /></label>
        </div>

        <label className="field">
          <span>House rules (one per line)</span>
          <textarea rows={4} value={form.rules} onChange={(e) => set('rules', e.target.value)} />
        </label>

        <label className="field">
          <span>Virtual tour link (optional): YouTube 360 / Google Street View / Matterport</span>
          <input type="url" placeholder="https://…" value={form.tourUrl} onChange={(e) => set('tourUrl', e.target.value)} />
        </label>

        <b>Amenities</b>
        <div className="row wrap mt8" style={{ gap: 8 }}>
          {AMENITIES.map((a) => (
            <button type="button" key={a.key} className={`chip ${form.amenities.includes(a.key) ? 'on' : ''}`} onClick={() => toggleAmenity(a.key)}>
              {a.icon} {a.label}
            </button>
          ))}
        </div>

        <button className="btn-primary btn-block mt24" disabled={busy}>
          {busy ? 'Saving…' : editing ? 'Save changes' : 'Submit for approval'}
        </button>
      </div>
    </form>
  );
}
