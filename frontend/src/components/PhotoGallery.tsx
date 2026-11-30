import { useState } from 'react';
import type { Media } from '../types';

/** Big photo + row of thumbnails. Only normal photos (360° images are shown separately). */
export default function PhotoGallery({ media }: { media: Media[] }) {
  const photos = media.filter((m) => m.kind === 'PHOTO');
  const [index, setIndex] = useState(0);
  if (photos.length === 0) return null;
  const current = photos[Math.min(index, photos.length - 1)];

  return (
    <div className="gallery">
      <img className="gallery-main" src={current.url} alt="Library" />
      {photos.length > 1 && (
        <div className="gallery-thumbs">
          {photos.map((p, i) => (
            <button key={p.id} className={i === index ? 'on' : ''} onClick={() => setIndex(i)} aria-label={`Photo ${i + 1}`}>
              <img src={p.url} alt="" />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
