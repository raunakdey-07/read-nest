import { useEffect, useState, type ChangeEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Panorama from '../../components/Panorama';
import { Alert, Loader, PageHeader } from '../../components/ui';
import type { Library, MediaKind } from '../../types';

/** Librarian uploads photos and 360° panoramas of the library. */
export default function LibraryMediaPage() {
  const { id = '' } = useParams();
  const [lib, setLib] = useState<Library | null>(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  const load = () => ownerApi.library(id).then(setLib).catch((e) => setError(errMsg(e)));
  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const upload = (kind: MediaKind) => async (e: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    e.target.value = '';
    setError('');
    for (const [i, f] of files.entries()) {
      setBusy(`Uploading ${i + 1} of ${files.length}…`);
      try {
        await ownerApi.uploadMedia(id, kind, f);
      } catch (err) {
        setError(`${f.name}: ${errMsg(err)}`);
        break;
      }
    }
    setBusy('');
    load();
  };

  const remove = async (mediaId: number) => {
    try {
      await ownerApi.deleteMedia(mediaId);
      load();
    } catch (err) {
      setError(errMsg(err));
    }
  };

  if (!lib) return error ? <Alert>{error}</Alert> : <Loader />;
  const photos = lib.media.filter((m) => m.kind === 'PHOTO');
  const tours = lib.media.filter((m) => m.kind === 'TOUR_360');

  return (
    <div>
      <Link to="/o/libraries" className="mut sm">← My library</Link>
      <div className="mt12"><PageHeader title="Photos & virtual tour" subtitle={lib.name} /></div>
      {busy && <Alert kind="info">{busy}</Alert>}
      <Alert>{error}</Alert>

      <h2 className="section-title"><span className="grow">Photos</span><span className="pill">{photos.length} / 12</span></h2>
      <p className="xs mut" style={{ marginBottom: 10 }}>The first photo is the cover students see. Show the reading hall, seats, washroom and entrance. JPG/PNG/WEBP, max 5 MB each.</p>
      <div className="media-grid">
        {photos.map((p, i) => (
          <div key={p.id} className="media-tile">
            <img src={p.url} alt={`Photo ${i + 1}`} />
            {i === 0 && <span className="pill" style={{ position: 'absolute', left: 8, bottom: 8, background: '#000a', color: '#fff' }}>Cover</span>}
            <button type="button" className="btn-danger" onClick={() => remove(p.id)}>Delete</button>
          </div>
        ))}
        {photos.length < 12 && (
          <label className="upload-box media-tile" style={{ aspectRatio: '4/3' }}>
            <b>＋ Add photos</b>
            <span className="xs">You can pick several</span>
            <input type="file" accept="image/jpeg,image/png,image/webp" multiple onChange={upload('PHOTO')} disabled={!!busy} />
          </label>
        )}
      </div>

      <h2 className="section-title"><span className="grow">360° virtual tour</span><span className="pill">{tours.length} / 3</span></h2>
      <p className="xs mut" style={{ marginBottom: 10 }}>
        Stand in the middle of the room and take a <b>Panorama</b> photo with your phone camera (or a 360° photo). Students can drag to look around.
        You can also paste a YouTube 360 / Google Street View link under <Link to={`/o/libraries/${lib.id}/edit`} style={{ color: 'var(--ac)' }}>Edit library</Link>.
      </p>
      {tours.map((t) => (
        <div key={t.id} style={{ marginBottom: 12 }}>
          <Panorama src={t.url} height={220} />
          <button type="button" className="btn-danger btn-sm mt8" onClick={() => remove(t.id)}>Delete this 360° image</button>
        </div>
      ))}
      {tours.length < 3 && (
        <label className="upload-box">
          <b>＋ Upload a panorama / 360° photo</b>
          <span className="xs">Wide image, max 5 MB</span>
          <input type="file" accept="image/jpeg,image/png,image/webp" onChange={upload('TOUR_360')} disabled={!!busy} />
        </label>
      )}
    </div>
  );
}
