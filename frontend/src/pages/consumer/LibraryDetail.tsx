import { useEffect, useState, type UIEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { librariesApi } from '../../api/libraries';
import Icon from '../../components/Icon';
import { imagesOf } from '../../components/LibraryCard';
import MapView from '../../components/MapView';
import Panorama from '../../components/Panorama';
import ReviewList from '../../components/ReviewList';
import { Alert, Loader, RatingBadge, Sheet, Stars, toast } from '../../components/ui';
import type { Closure, Coupon, Library, Review, Slot, ZoneLive } from '../../types';
import { amenityLabel, currentSlot, fdate, googleMapsDirections, inr, openInfo, PLANS, planDiscount, SLOTS, slotEnded, todayISO } from '../../utils/format';
import { pushRecent } from './recent';

export default function LibraryDetail() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const [lib, setLib] = useState<Library | null>(null);
  const [saved, setSaved] = useState(false);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [offers, setOffers] = useState<Coupon[]>([]);
  const [closures, setClosures] = useState<Closure[]>([]);
  const [live, setLive] = useState<ZoneLive[] | null>(null);
  const [allReviews, setAllReviews] = useState(false);
  const [tour, setTour] = useState(false);
  const [idx, setIdx] = useState(0);
  const [error, setError] = useState('');

  // live availability for the slot the student picked on Explore (or the current one)
  const date = sessionStorage.getItem('rn_date') ?? todayISO();
  const slot: Slot = (() => {
    const s = (sessionStorage.getItem('rn_slot') as Slot) ?? currentSlot();
    return slotEnded(date, s) ? 'EVENING' : s;
  })();

  useEffect(() => {
    librariesApi.get(id).then((l) => {
      setLib(l);
      pushRecent(l.id);
    }).catch((e) => setError(errMsg(e)));
    librariesApi.favouriteIds().then((ids) => setSaved(ids.includes(Number(id)))).catch(() => {});
    librariesApi.reviews(id).then(setReviews).catch(() => {});
    librariesApi.offers(id).then(setOffers).catch(() => {});
    librariesApi.closures(id).then(setClosures).catch(() => {});
    librariesApi.live(id, date, slot).then(setLive).catch(() => setLive([]));
  }, [id, date, slot]);

  if (error) return <Alert>{error}</Alert>;
  if (!lib) return <Loader />;

  const imgs = imagesOf(lib);
  const tours = lib.media.filter((m) => m.kind === 'TOUR_360');
  const oi = openInfo(lib);
  const dayPrice = Math.round(lib.pricePerHour * 16 * 0.8);
  const rules = (lib.rules ?? '').split('\n').map((r) => r.trim()).filter(Boolean);
  const freeNow = live?.reduce((s, z) => s + z.free, 0) ?? 0;
  const totalNow = live?.reduce((s, z) => s + z.total, 0) ?? 0;
  const slotLabel = SLOTS.find((s) => s.key === slot)!.label;

  const toggle = async () => {
    const ids = await librariesApi.toggleFavourite(lib.id);
    setSaved(ids.includes(lib.id));
    toast(ids.includes(lib.id) ? 'Saved to your list' : 'Removed from saved', 'ok');
  };
  const share = async () => {
    const url = window.location.href;
    try {
      if (navigator.share) await navigator.share({ title: lib.name, text: `${lib.name} on ReadNest`, url });
      else {
        await navigator.clipboard.writeText(url);
        toast('Link copied', 'ok');
      }
    } catch {
      /* closed */
    }
  };
  const copy = (code: string) => {
    navigator.clipboard?.writeText(code).catch(() => {});
    toast(`${code} copied — paste it when you book`, 'ok');
  };
  const onScroll = (e: UIEvent<HTMLDivElement>) => setIdx(Math.round(e.currentTarget.scrollLeft / Math.max(1, e.currentTarget.clientWidth)));

  const side = (
    <div className="card">
      <div className="row">
        <div className="grow">
          <div className="xs mut">From</div>
          <b style={{ fontSize: 22 }}>{inr(lib.pricePerHour)}</b><span className="mut sm"> / hour</span>
        </div>
        <RatingBadge rating={lib.rating} count={lib.reviewCount} />
      </div>
      {lib.monthDiscount > 0 && <p className="xs mt8" style={{ color: 'var(--warn)' }}>Month pass saves {lib.monthDiscount}% · week pass {lib.weekDiscount}%</p>}
      {(lib.peakPercent > 0 || lib.weekendPercent > 0) && (
        <p className="xs mut mt8">
          {lib.peakPercent > 0 && `${SLOTS.find((s) => s.key === lib.peakSlot)?.label ?? 'Peak'} +${lib.peakPercent}%`}
          {lib.peakPercent > 0 && lib.weekendPercent > 0 && ' · '}
          {lib.weekendPercent > 0 && `weekends +${lib.weekendPercent}%`}
        </p>
      )}
      <button className="btn-primary btn-block btn-lg mt12" onClick={() => navigate(`/c/library/${lib.id}/book`)}>Select seats</button>
    </div>
  );

  return (
    <div className="detail">
      <div>
        <div className="hero" style={{ borderRadius: 30 }}>
          <div className="lc-sc" onScroll={onScroll} style={{ height: '100%' }}>
            {imgs.map((src, i) => <img key={i} src={src} alt={i === 0 ? lib.name : ''} />)}
          </div>
          <div className="hero-top">
            <button className="ib" onClick={() => navigate(-1)} aria-label="Back"><Icon name="chev-l" /></button>
            <span className="grow" />
            <button className="ib" onClick={share} aria-label="Share"><Icon name="share" /></button>
            <button className={`ib ${saved ? 'on' : ''}`} onClick={toggle} aria-label="Save"><Icon name="heart" /></button>
          </div>
          {(tours.length > 0 || lib.tourUrl) && (
            <button className="tag vt" onClick={() => setTour(true)} style={{ position: 'absolute', left: 14, bottom: 16, zIndex: 5, border: 0 }}>
              <Icon name="play" size={12} /> Virtual tour
            </button>
          )}
          <span className="pill dark" style={{ position: 'absolute', right: 14, bottom: 16, zIndex: 5 }}>{idx + 1} / {imgs.length}</span>
        </div>

        <div style={{ padding: '18px 2px 0' }}>
          <h1>{lib.name}</h1>
          <div className="row mut sm mt8" style={{ gap: 4 }}>
            <Icon name="pin" size={15} /> {lib.address}, {lib.city}{lib.distanceKm != null ? ` · ${lib.distanceKm} km` : ''}
          </div>
          <div className="row wrap mt12" style={{ gap: 8 }}>
            <RatingBadge rating={lib.rating} count={lib.reviewCount} />
            <span className="pill ok"><Icon name="shield" size={13} /> Verified</span>
            <span className={`pill ${oi.open ? 'ok' : 'bad'}`}>{oi.text}</span>
            {lib.hasUpiQr && <span className="pill blue">UPI accepted</span>}
          </div>

          <div className="qa mt16">
            <button onClick={() => window.open(googleMapsDirections(lib.lat, lib.lng), '_blank', 'noreferrer')}><Icon name="nav" /> Directions</button>
            <button onClick={() => (lib.phone ? (window.location.href = `tel:${lib.phone}`) : toast('No phone number listed', 'bad'))}><Icon name="phone" /> Call</button>
            <button onClick={share}><Icon name="share" /> Share</button>
            <button onClick={() => navigate('/c/help')}><Icon name="headset" /> Help</button>
          </div>

          <div className="live-card mt16">
            <div className="row">
              <span className="live" />
              <b className="grow">Live availability</b>
              <span className="pill" style={{ background: 'var(--surface)' }}>{date === todayISO() ? 'Today' : fdate(date)} · {slotLabel}</span>
            </div>
            {!live ? <Loader /> : live.length === 0 ? <p className="sm mt8">No seats listed yet.</p> : (
              <>
                {live.map((z) => (
                  <div key={z.zone} className="bar-row">
                    <span style={{ width: 120 }} className="ell">{z.zone}</span>
                    <span className="t"><i style={{ width: `${z.total ? (z.free / z.total) * 100 : 0}%` }} /></span>
                    <b>{z.free}/{z.total}</b>
                  </div>
                ))}
                <p className="xs" style={{ opacity: 0.7 }}>{freeNow} of {totalNow} seats are free for this slot</p>
              </>
            )}
          </div>

          {closures.length > 0 && (
            <div className="banner mt12">
              <Icon name="cal" />
              <div className="sm">
                <b>Closed on</b> {closures.slice(0, 4).map((c) => `${fdate(c.date)} (${c.reason})`).join(', ')}
              </div>
            </div>
          )}

          {lib.description && (
            <>
              <div className="sec"><h2>About this space</h2></div>
              <p className="mut">{lib.description}</p>
            </>
          )}

          <div className="sec"><h2>What's included</h2></div>
          <div className="am-grid">
            {lib.amenities.map((a) => (
              <div key={a}><Icon name={amenityLabel(a).ico} /> {amenityLabel(a).label}</div>
            ))}
            {lib.zones.map((z) => <div key={z}><Icon name="grid" /> {z}</div>)}
          </div>

          <div className="sec"><h2>Plans & pricing</h2></div>
          <div className="plans">
            {PLANS.map((p) => {
              const off = planDiscount(lib, p.days);
              const total = Math.round((dayPrice * p.days * (100 - off)) / 100);
              return (
                <div key={p.days} className={`plan ${p.days === 30 ? 'hi' : ''}`}>
                  <small className="mut">{p.label}</small>
                  <b>{inr(total)}</b>
                  <span className="xs mut">{p.days > 1 ? `${inr(total / p.days)}/day` : 'full day'}</span>
                  {off > 0 && <div><span className="pill warn mt8">Save {off}%</span></div>}
                </div>
              );
            })}
          </div>
          <p className="hint">Full-day price for a standard seat. Morning, afternoon or evening slots cost less.</p>

          {offers.length > 0 && (
            <>
              <div className="sec"><Icon name="tag" size={18} /><h2>Offers for you</h2></div>
              <div className="stack">
                {offers.map((o) => (
                  <div key={o.id} className="card offer row" style={{ boxShadow: 'none' }}>
                    <div className="grow">
                      <b>{o.title}</b>
                      <div className="xs mut">
                        {o.percent}% off{o.maxDiscount ? ` up to ${inr(o.maxDiscount)}` : ''}
                        {o.minAmount ? ` · min ${inr(o.minAmount)}` : ''}{o.validUntil ? ` · till ${fdate(o.validUntil)}` : ''}
                      </div>
                    </div>
                    <button className="coupon-code" onClick={() => copy(o.code)}>{o.code}</button>
                  </div>
                ))}
              </div>
            </>
          )}

          {rules.length > 0 && (
            <>
              <div className="sec"><h2>House rules</h2></div>
              <ul className="rules">{rules.map((r) => <li key={r}>{r}</li>)}</ul>
            </>
          )}

          <div className="sec">
            <h2 className="grow">Reviews</h2>
            {lib.rating != null && <><Stars value={lib.rating} size={14} /><b className="sm">{lib.rating.toFixed(1)}</b></>}
          </div>
          <ReviewList reviews={allReviews ? reviews : reviews.slice(0, 3)} />
          {reviews.length > 3 && !allReviews && (
            <button className="btn-ghost btn-block mt8" onClick={() => setAllReviews(true)}>Show all {reviews.length} reviews</button>
          )}
          <p className="hint">Only students who checked in can review, so every review is from a real visit.</p>

          <div className="sec"><h2>Location</h2></div>
          <MapView center={{ lat: lib.lat, lng: lib.lng }} height={220} markers={[{ id: lib.id, lat: lib.lat, lng: lib.lng, label: lib.name }]} />

          <div className="bookbar mobile-only">
            <div className="grow">
              <div className="xs mut">From</div>
              <b style={{ fontSize: 20 }}>{inr(lib.pricePerHour)}</b><span className="mut sm"> / hour</span>
            </div>
            <Link to={`/c/library/${lib.id}/book`} className="btn btn-primary btn-lg">Select seats</Link>
          </div>
        </div>
      </div>

      <aside className="side desktop-only">{side}</aside>

      <Sheet open={tour} onClose={() => setTour(false)} title="Virtual tour">
        {tours.map((t) => (
          <div key={t.id} style={{ marginBottom: 10 }}><Panorama src={t.url} /></div>
        ))}
        {lib.tourUrl && (
          <a className="btn btn-ghost btn-block" href={lib.tourUrl} target="_blank" rel="noreferrer"><Icon name="play" size={16} /> Open the full virtual tour</a>
        )}
      </Sheet>
    </div>
  );
}
