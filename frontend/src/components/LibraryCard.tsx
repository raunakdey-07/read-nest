import { useState, type UIEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import type { Library } from '../types';
import { libraryImages } from '../utils/art';
import { amenityLabel, inr } from '../utils/format';
import Icon from './Icon';
import { RatingBadge } from './ui';

interface Props {
  lib: Library;
  to: string;
  saved?: boolean;
  onToggleSave?: (id: number) => void;
}

/** Photos (or the APK-style illustrations) for a library, uploaded photos first. */
export function imagesOf(lib: Library): string[] {
  return libraryImages(lib.name, lib.id, lib.media.filter((m) => m.kind === 'PHOTO').map((m) => m.url));
}

/** The big swipeable card from the APK: photos, heart, tags, rating, amenities, price. */
export default function LibraryCard({ lib, to, saved, onToggleSave }: Props) {
  const navigate = useNavigate();
  const imgs = imagesOf(lib);
  const [idx, setIdx] = useState(0);
  const onScroll = (e: UIEvent<HTMLDivElement>) => {
    const el = e.currentTarget;
    setIdx(Math.round(el.scrollLeft / Math.max(1, el.clientWidth)));
  };

  return (
    <article className="lc" onClick={() => navigate(to)} role="link" tabIndex={0} onKeyDown={(e) => e.key === 'Enter' && navigate(to)}>
      <div className="lc-img">
        <div className="lc-sc" onScroll={onScroll}>
          {imgs.map((src, i) => (
            <img key={i} src={src} alt={i === 0 ? lib.name : ''} loading="lazy" />
          ))}
        </div>
        <div className="tagl">
          {lib.open24x7 && <span className="tag">24×7</span>}
          {lib.media.some((m) => m.kind === 'TOUR_360') && <span className="tag"><Icon name="play" size={12} /> 360°</span>}
          {lib.monthDiscount >= 15 && <span className="tag">−{lib.monthDiscount}% month</span>}
        </div>
        {onToggleSave && (
          <button
            className={`heart ${saved ? 'on' : ''}`}
            onClick={(e) => {
              e.stopPropagation();
              onToggleSave(lib.id);
            }}
            aria-label={saved ? 'Remove from saved' : 'Save'}
          >
            <Icon name="heart" />
          </button>
        )}
        {lib.rating != null && lib.reviewCount > 0 && (
          <span className="rate-chip"><Icon name="star" size={13} fill /> {lib.rating.toFixed(1)}<small>/5</small></span>
        )}
        <div className="dots">{imgs.map((_, i) => <i key={i} className={i === idx ? 'on' : ''} />)}</div>
      </div>
      <div className="lc-b">
        <div className="row">
          <h3 className="grow ell">{lib.name}</h3>
          <RatingBadge rating={lib.rating} count={lib.reviewCount} compact />
        </div>
        <div className="meta">
          <Icon name="pin" />
          <span className="ell">{lib.address}, {lib.city}{lib.distanceKm != null ? ` · ${lib.distanceKm} km` : ''}</span>
        </div>
        <div className="amr">
          {lib.amenities.slice(0, 4).map((a) => (
            <span key={a} className="am"><Icon name={amenityLabel(a).ico} /> {amenityLabel(a).label}</span>
          ))}
          {lib.amenities.length > 4 && <span className="am">+{lib.amenities.length - 4}</span>}
        </div>
        <div className="lc-foot">
          <div className="price grow">
            <b>{inr(lib.pricePerHour)}</b><small> /hour</small>
          </div>
          <span className="pill ok">{lib.totalSeats} seats</span>
        </div>
      </div>
    </article>
  );
}

/** Small card for horizontal rows ("Picked for you", "Recently viewed"). */
export function MiniCard({ lib, why, onClick }: { lib: Library; why?: string; onClick: () => void }) {
  return (
    <div className="mini" onClick={onClick} role="link" tabIndex={0} onKeyDown={(e) => e.key === 'Enter' && onClick()}>
      <img src={imagesOf(lib)[0]} alt="" loading="lazy" />
      <div>
        <h3 className="ell" style={{ fontSize: 15 }}>{lib.name}</h3>
        <div className="row xs mut" style={{ gap: 6, marginTop: 2 }}>
          <RatingBadge rating={lib.rating} count={lib.reviewCount} compact />
          <span className="ell">· {lib.city}{lib.distanceKm != null ? ` · ${lib.distanceKm} km` : ''}</span>
        </div>
        {why && <div className="pick-why">✦ {why}</div>}
      </div>
    </div>
  );
}
