import { useEffect, useMemo, useState, type CSSProperties } from 'react';
import { useNavigate } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { librariesApi } from '../../api/libraries';
import Icon from '../../components/Icon';
import LibraryCard, { MiniCard } from '../../components/LibraryCard';
import MapView, { type MapMarker } from '../../components/MapView';
import { Alert, Empty, Loader, Sheet } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { useGeolocation } from '../../hooks/useGeolocation';
import type { LatLng, Library, Slot } from '../../types';
import { AMENITIES, CITIES, currentSlot, fdate, googleMapsDirections, inr, SLOTS, slotEnded, todayISO } from '../../utils/format';
import { fetchOsmLibraries, type OsmLibrary } from '../../utils/osm';
import { readRecent } from './recent';
import { cloudPuff, duskScene, skyScene } from '../../utils/scenery';

const SKY = { sky: skyScene(3), dusk: duskScene(5), puff: cloudPuff(2) };

const RADII = [2, 5, 10, 25];

/** Category chips (same as the APK). Each one is just a test on a library. */
const CATEGORIES: { key: string; label: string; test: (l: Library) => boolean }[] = [
  { key: 'all', label: 'All', test: () => true },
  { key: 'quiet', label: 'Quiet', test: (l) => l.amenities.includes('silent') },
  { key: '24x7', label: '24×7', test: (l) => l.open24x7 },
  { key: 'ac', label: 'AC', test: (l) => l.amenities.includes('ac') },
  { key: 'cubicle', label: 'Cubicles', test: (l) => l.seatTypes.includes('CUBICLE') },
  { key: 'budget', label: 'Budget', test: (l) => l.pricePerHour <= 40 },
  { key: 'premium', label: 'Premium', test: (l) => l.pricePerHour >= 60 || (l.rating ?? 0) >= 4.6 },
  { key: 'women', label: 'Women-friendly', test: (l) => l.seatTypes.includes('WOMEN') },
  { key: 'cafe', label: 'Café', test: (l) => l.amenities.includes('coffee') },
  { key: 'offers', label: 'Passes & offers', test: (l) => l.monthDiscount >= 15 },
];

type SortKey = 'recommended' | 'distance' | 'price' | 'rating';
const SORTS: { key: SortKey; label: string }[] = [
  { key: 'recommended', label: 'Recommended' },
  { key: 'distance', label: 'Nearest first' },
  { key: 'price', label: 'Price: low to high' },
  { key: 'rating', label: 'Top rated' },
];

interface Filters { maxPrice: number; minRating: number; amenities: string[]; open24: boolean }
const NO_FILTERS: Filters = { maxPrice: 0, minRating: 0, amenities: [], open24: false };

/** Saved place for searching ("Kolkata" or "Current location"). */
interface Place { name: string; lat: number; lng: number; live?: boolean }
const loadPlace = (): Place | null => {
  try {
    return JSON.parse(localStorage.getItem('rn_place') ?? 'null');
  } catch {
    return null;
  }
};

/** "Picked for you": simple scoring from what this student saved and what's good nearby. */
function picks(libs: Library[], saved: Library[]): { lib: Library; why: string }[] {
  const likes = {
    open24: saved.some((l) => l.open24x7),
    quiet: saved.some((l) => l.amenities.includes('silent')),
    premium: saved.some((l) => l.pricePerHour >= 60),
  };
  return libs
    .map((l) => {
      const why: string[] = [];
      let score = (l.rating ?? 3.8) * 10 + l.boost * 6;
      if (likes.open24 && l.open24x7) { score += 8; why.push('you like 24×7 spaces'); }
      if (likes.quiet && l.amenities.includes('silent')) { score += 6; why.push('you like quiet spaces'); }
      if (likes.premium && l.pricePerHour >= 60) { score += 5; why.push('you like premium spaces'); }
      if ((l.distanceKm ?? 99) <= 2) { score += 8; why.push('very close to you'); }
      if ((l.rating ?? 0) >= 4.5) { score += 4; why.push('top rated'); }
      if (l.monthDiscount >= 20) why.push(`month pass −${l.monthDiscount}%`);
      return { lib: l, why: why.slice(0, 2).join(' · ') || 'popular nearby', score };
    })
    .sort((a, b) => b.score - a.score)
    .slice(0, 6);
}

export default function Explore() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const geo = useGeolocation(true);

  const [place, setPlace] = useState<Place | null>(loadPlace);
  const [q, setQ] = useState('');
  const [debouncedQ, setDebouncedQ] = useState('');
  const [radius, setRadius] = useState(5);
  const [view, setView] = useState<'list' | 'map'>('list');
  const [category, setCategory] = useState('all');
  const [sort, setSort] = useState<SortKey>('recommended');
  const [filters, setFilters] = useState<Filters>(NO_FILTERS);
  const [sheet, setSheet] = useState<'' | 'city' | 'filters' | 'when'>('');
  const [date, setDate] = useState(() => sessionStorage.getItem('rn_date') ?? todayISO());
  const [slot, setSlot] = useState<Slot>(() => (sessionStorage.getItem('rn_slot') as Slot) ?? currentSlot());

  const [libs, setLibs] = useState<Library[]>([]);
  const [savedIds, setSavedIds] = useState<number[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [osm, setOsm] = useState<OsmLibrary[]>([]);
  const [osmLoading, setOsmLoading] = useState(false);
  const [osmError, setOsmError] = useState('');

  // Search origin: a chosen city, else live GPS, else the profile location
  const origin: LatLng | null = useMemo(() => {
    if (place && !place.live) return { lat: place.lat, lng: place.lng };
    if (geo.pos) return geo.pos;
    if (user?.lat != null && user?.lng != null) return { lat: user.lat, lng: user.lng };
    return null;
  }, [place, geo.pos, user]);
  const placeName = place && !place.live ? place.name : geo.pos ? 'Near me' : user?.city || 'Set location';

  useEffect(() => {
    const t = setTimeout(() => setDebouncedQ(q.trim()), 350);
    return () => clearTimeout(t);
  }, [q]);

  useEffect(() => {
    librariesApi.favouriteIds().then(setSavedIds).catch(() => {});
  }, []);

  useEffect(() => {
    sessionStorage.setItem('rn_date', date);
    sessionStorage.setItem('rn_slot', slot);
  }, [date, slot]);

  useEffect(() => {
    if (!origin && !debouncedQ) {
      setLoading(geo.loading);
      return;
    }
    setLoading(true);
    setError('');
    librariesApi
      .nearby({ lat: origin?.lat, lng: origin?.lng, radiusKm: radius, q: debouncedQ || undefined })
      .then(setLibs)
      .catch((e) => setError(errMsg(e)))
      .finally(() => setLoading(false));
  }, [origin, radius, debouncedQ, geo.loading]);

  useEffect(() => {
    if (!origin) return;
    let cancelled = false;
    setOsmLoading(true);
    setOsmError('');
    fetchOsmLibraries(origin.lat, origin.lng, radius)
      .then((list) => !cancelled && setOsm(list))
      .catch((e) => !cancelled && setOsmError(e instanceof Error ? e.message : 'Could not load nearby libraries'))
      .finally(() => !cancelled && setOsmLoading(false));
    return () => {
      cancelled = true;
    };
  }, [origin, radius]);

  const toggleSave = async (id: number) => {
    try {
      setSavedIds(await librariesApi.toggleFavourite(id));
    } catch (e) {
      setError(errMsg(e));
    }
  };

  const choosePlace = (p: Place | null) => {
    setPlace(p);
    try {
      if (p) localStorage.setItem('rn_place', JSON.stringify(p));
      else localStorage.removeItem('rn_place');
    } catch {
      /* ignore */
    }
    if (!p) geo.locate();
    setSheet('');
  };

  const cat = CATEGORIES.find((c) => c.key === category) ?? CATEGORIES[0];
  const filterCount = (filters.maxPrice ? 1 : 0) + (filters.minRating ? 1 : 0) + filters.amenities.length + (filters.open24 ? 1 : 0);
  const shown = libs
    .filter(cat.test)
    .filter((l) => !filters.maxPrice || l.pricePerHour <= filters.maxPrice)
    .filter((l) => !filters.minRating || (l.rating ?? 0) >= filters.minRating)
    .filter((l) => !filters.open24 || l.open24x7)
    .filter((l) => filters.amenities.every((a) => l.amenities.includes(a)))
    .sort((a, b) => {
      if (sort === 'price') return a.pricePerHour - b.pricePerHour;
      if (sort === 'rating') return (b.rating ?? 0) - (a.rating ?? 0) || b.reviewCount - a.reviewCount;
      if (sort === 'distance') return (a.distanceKm ?? 9999) - (b.distanceKm ?? 9999);
      const s = (l: Library) => (l.rating ?? 3.8) * 2 + l.boost * 1.5 - (l.distanceKm ?? 5) * 0.3;
      return s(b) - s(a);
    });
  const toggleAmenity = (k: string) =>
    setFilters((f) => ({ ...f, amenities: f.amenities.includes(k) ? f.amenities.filter((x) => x !== k) : [...f.amenities, k] }));

  const savedLibs = libs.filter((l) => savedIds.includes(l.id));
  const picked = category === 'all' && !debouncedQ ? picks(libs, savedLibs) : [];
  const recentIds = readRecent();
  const recent = recentIds.map((id) => libs.find((l) => l.id === id)).filter((l): l is Library => !!l).slice(0, 8);
  const qLower = debouncedQ.toLowerCase();
  const osmShown = osm.filter((o) => !qLower || o.name.toLowerCase().includes(qLower));
  const slotInfo = SLOTS.find((s) => s.key === slot)!;
  const days = Array.from({ length: 7 }, (_, i) => todayISO(i));

  const markers: MapMarker[] = [
    ...osmShown.map((o) => ({ id: o.id, lat: o.lat, lng: o.lng, label: o.name.length > 22 ? o.name.slice(0, 21) + '…' : o.name, kind: 'osm' as const })),
    ...shown.map((l) => ({ id: l.id, lat: l.lat, lng: l.lng, label: inr(l.pricePerHour), kind: 'readnest' as const })),
  ];
  const openMarker = (id: number | string) => {
    if (typeof id === 'string' && id.startsWith('osm-')) {
      const o = osm.find((x) => x.id === id);
      if (o) window.open(googleMapsDirections(o.lat, o.lng), '_blank', 'noreferrer');
    } else navigate(`/c/library/${id}`);
  };

  return (
    <div>
      <section className="sky-hero" style={{ '--sky': `url("${SKY.sky}")`, '--dusk': `url("${SKY.dusk}")` } as CSSProperties}>
        <img className="sky-puff l" src={SKY.puff} alt="" />
        <img className="sky-puff r" src={SKY.puff} alt="" />
        <div className="row sh-top">
          <button className="loc glass" onClick={() => setSheet('city')}>
            <Icon name="pin" size={16} /> {placeName} <Icon name="chev-d" size={14} />
          </button>
          {geo.loading && <span className="xs" style={{ color: '#fff', opacity: 0.85 }}>Finding you…</span>}
        </div>
        <h1 className="sh-title">Find your quiet<br />corner today</h1>
        <p className="sh-sub">Verified libraries near you, live seats and honest prices.</p>
        <div className="search glass">
          <Icon name="search" />
          <input placeholder="Search library, area or city" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Search" />
          <button className={`fb ${filterCount ? 'on' : 'g'}`} onClick={() => setSheet('filters')} aria-label="Filters">
            <Icon name="sliders" />
            {filterCount > 0 && <span className="bdg">{filterCount}</span>}
          </button>
        </div>
      </section>

      <button className="when mt12" onClick={() => setSheet('when')}>
        <Icon name="cal" />
        <div className="grow">
          <b>{date === todayISO() ? 'Today' : fdate(date)} · {slotInfo.label}</b>
          <small>{slotInfo.time} · you'll book this slot</small>
        </div>
        <Icon name="chev-r" size={18} />
      </button>

      <div className="chips mt12">
        {CATEGORIES.map((c) => (
          <button key={c.key} className={`chip ${category === c.key ? 'on' : ''}`} onClick={() => setCategory(c.key)}>{c.label}</button>
        ))}
      </div>

      {geo.error && !origin && <Alert kind="info">{geo.error}</Alert>}

      {!origin && !debouncedQ && !geo.loading ? (
        <Empty icon="pin" title="Where do you want to study?">
          Allow location access, choose your city, or search by name.
          <div className="mt12 row" style={{ justifyContent: 'center' }}>
            <button className="btn-primary" onClick={() => choosePlace(null)}><Icon name="nav" size={16} /> Use my location</button>
            <button className="btn-ghost" onClick={() => setSheet('city')}>Choose city</button>
          </div>
        </Empty>
      ) : (
        <>
          {picked.length > 0 && (
            <>
              <div className="sec">
                <Icon name="cpu" size={18} /><h2>Picked for you</h2><span className="pill ac">AI</span>
              </div>
              <div className="hscroll">
                {picked.map((p) => <MiniCard key={p.lib.id} lib={p.lib} why={p.why} onClick={() => navigate(`/c/library/${p.lib.id}`)} />)}
              </div>
            </>
          )}

          {recent.length > 0 && !debouncedQ && (
            <>
              <div className="sec"><Icon name="clock" size={18} /><h2>Recently viewed</h2></div>
              <div className="hscroll">
                {recent.map((l) => <MiniCard key={l.id} lib={l} onClick={() => navigate(`/c/library/${l.id}`)} />)}
              </div>
            </>
          )}

          <div className="row wrap" style={{ margin: '22px 0 12px' }}>
            <span className="grow sm mut"><b style={{ color: 'var(--fg)' }}>{shown.length}</b> {shown.length === 1 ? 'library' : 'libraries'} {debouncedQ ? `for "${debouncedQ}"` : `within ${radius} km`}</span>
            <div className="seg" style={{ width: 120 }}>
              <button className={view === 'list' ? 'on' : ''} onClick={() => setView('list')} aria-label="List"><Icon name="list" size={18} /></button>
              <button className={view === 'map' ? 'on' : ''} onClick={() => setView('map')} aria-label="Map"><Icon name="pin" size={18} /></button>
            </div>
          </div>
          <div className="chips" style={{ marginTop: -4, marginBottom: 8 }}>
            {RADII.map((r) => (
              <button key={r} className={`chip ${radius === r ? 'on' : ''}`} onClick={() => setRadius(r)}>{r} km</button>
            ))}
          </div>

          <Alert>{error}</Alert>
          {view === 'map' && origin ? (
            <>
              <MapView center={origin} zoom={radius <= 2 ? 15 : radius <= 5 ? 14 : 12} height={560} me={geo.pos} markers={markers} onMarkerClick={openMarker} />
              <p className="xs mut mt8">
                <span className="price-pin" style={{ transform: 'none', marginRight: 6 }}>₹ price</span> bookable on ReadNest
                <span className="price-pin osm" style={{ transform: 'none', margin: '0 6px 0 14px' }}>name</span> other libraries (tap for directions)
              </p>
            </>
          ) : loading ? (
            <div className="lib-grid">
              {[0, 1].map((i) => <div key={i} className="skel" style={{ height: 330, marginBottom: 18 }} />)}
            </div>
          ) : shown.length === 0 ? (
            <div className="card mut sm">
              {libs.length > 0
                ? 'No library matches these filters. Try another category or clear the filters.'
                : <>No ReadNest libraries {debouncedQ ? `match "${debouncedQ}"` : `within ${radius} km`} yet. Try a bigger distance.</>}
            </div>
          ) : (
            <div className="lib-grid">
              {shown.map((l) => (
                <LibraryCard key={l.id} lib={l} to={`/c/library/${l.id}`} saved={savedIds.includes(l.id)} onToggleSave={toggleSave} />
              ))}
            </div>
          )}

          {origin && view === 'list' && (
            <>
              <div className="sec">
                <Icon name="globe" size={18} /><h2 className="grow">Other libraries around you</h2>
                <span className="pill">{osmShown.length}</span>
              </div>
              <p className="xs mut" style={{ marginTop: -4, marginBottom: 10 }}>
                Real places from OpenStreetMap. They aren't on ReadNest yet, so you can get directions but not book.
              </p>
              {osmError && <Alert>{osmError}</Alert>}
              {osmLoading ? (
                <Loader />
              ) : osmShown.length === 0 ? (
                <div className="card mut sm">OpenStreetMap has no libraries mapped within {radius} km. Try 10 or 25 km.</div>
              ) : (
                <div className="osm-grid">
                  {osmShown.slice(0, 60).map((o) => (
                    <div key={o.id} className="card osm-card">
                      <div className="row" style={{ alignItems: 'flex-start' }}>
                        <span className="ico-tile c6"><Icon name="book" size={18} /></span>
                        <div className="grow">
                          <b>{o.name}</b>
                          {o.address && <p className="xs mut">{o.address}</p>}
                          {o.openingHours && <p className="xs mut">{o.openingHours}</p>}
                        </div>
                        <span className="pill">{o.distanceKm} km</span>
                      </div>
                      <div className="row mt12" style={{ gap: 8 }}>
                        <a className="btn btn-ghost btn-sm" href={googleMapsDirections(o.lat, o.lng)} target="_blank" rel="noreferrer"><Icon name="nav" size={15} /> Directions</a>
                        {o.phone && <a className="btn btn-ghost btn-sm" href={`tel:${o.phone}`}><Icon name="phone" size={15} /> Call</a>}
                        {o.website && <a className="btn btn-ghost btn-sm" href={o.website} target="_blank" rel="noreferrer"><Icon name="globe" size={15} /> Website</a>}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </>
          )}
        </>
      )}

      {/* ---------- sheets ---------- */}
      <Sheet open={sheet === 'city'} onClose={() => setSheet('')} title="Choose your city">
        <button className="btn-primary btn-block" onClick={() => choosePlace(null)}>
          <Icon name="nav" size={18} /> Use my current location
        </button>
        <p className="hint" style={{ marginBottom: 10 }}>Distances are measured from the city centre when you pick a city.</p>
        <div className="stack">
          {CITIES.map((c) => (
            <button key={c.name} className={`pay-o ${place?.name === c.name ? 'on' : ''}`} onClick={() => choosePlace({ name: c.name, lat: c.lat, lng: c.lng })}
              style={{ color: 'var(--fg)', fontWeight: 400 }}>
              <Icon name="pin" />
              <b className="grow" style={{ textAlign: 'left' }}>{c.name}</b>
              <span className="rd" />
            </button>
          ))}
        </div>
      </Sheet>

      <Sheet open={sheet === 'when'} onClose={() => setSheet('')} title="When do you want to study?">
        <div className="datestrip">
          {days.map((d, i) => (
            <button key={d} className={`dt ${d === date ? 'on' : ''}`} onClick={() => setDate(d)}>
              <small>{i === 0 ? 'Today' : new Date(d + 'T00:00').toLocaleDateString('en-IN', { weekday: 'short' })}</small>
              <b>{Number(d.slice(8))}</b>
            </button>
          ))}
        </div>
        <div className="slots mt12">
          {SLOTS.map((s) => (
            <button key={s.key} className={`sl ${slot === s.key ? 'on' : ''}`} disabled={slotEnded(date, s.key)} onClick={() => setSlot(s.key)}>
              <b>{s.label}</b>
              <small>{s.time}</small>
            </button>
          ))}
        </div>
        <button className="btn-block mt16" onClick={() => setSheet('')}>Done</button>
      </Sheet>

      <Sheet open={sheet === 'filters'} onClose={() => setSheet('')} title="Filters">
        <b className="sm">Sort by</b>
        <div className="chips mt8">
          {SORTS.map((s) => (
            <button key={s.key} className={`chip ${sort === s.key ? 'on' : ''}`} onClick={() => setSort(s.key)}>{s.label}</button>
          ))}
        </div>
        <div className="mt16">
          <div className="row sm"><b className="grow">Max price per hour</b><span>{filters.maxPrice ? inr(filters.maxPrice) : 'Any'}</span></div>
          <input type="range" min={0} max={150} step={10} value={filters.maxPrice} style={{ width: '100%' }}
            onChange={(e) => setFilters({ ...filters, maxPrice: Number(e.target.value) })} aria-label="Max price" />
        </div>
        <div className="mt16">
          <b className="sm">Rating</b>
          <div className="chips mt8">
            {[0, 3.5, 4, 4.5].map((r) => (
              <button key={r} className={`chip ${filters.minRating === r ? 'on' : ''}`} onClick={() => setFilters({ ...filters, minRating: r })}>
                {r === 0 ? 'Any' : `★ ${r}+`}
              </button>
            ))}
          </div>
        </div>
        <div className="tgl">
          <b className="sm">Open 24×7 only</b>
          <span className="sw"><input type="checkbox" checked={filters.open24} onChange={(e) => setFilters({ ...filters, open24: e.target.checked })} /><i /></span>
        </div>
        <b className="sm">Amenities</b>
        <div className="row wrap mt8" style={{ gap: 8 }}>
          {AMENITIES.map((a) => (
            <button key={a.key} className={`chip ${filters.amenities.includes(a.key) ? 'on' : ''}`} onClick={() => toggleAmenity(a.key)}>
              <Icon name={a.ico} size={15} /> {a.label}
            </button>
          ))}
        </div>
        <div className="row mt24">
          <button className="btn-ghost grow" onClick={() => setFilters(NO_FILTERS)}>Clear all</button>
          <button className="btn-primary grow" onClick={() => setSheet('')}>Show {shown.length} libraries</button>
        </div>
      </Sheet>
    </div>
  );
}
