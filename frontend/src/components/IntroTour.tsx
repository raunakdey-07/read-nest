import { useEffect, useRef, useState, type CSSProperties, type ReactElement } from 'react';
import Icon from './Icon';
import { duskScene } from '../utils/scenery';

/**
 * The first-launch intro ("Watch the intro again").
 *  1. A short cinematic loader: misty forest, glowing library cabin, big % counter.
 *  2. A guided tour, one feature per slide: pastel background that changes colour,
 *     a designed illustration, title, chips, progress pill and Back / Next.
 */

type Slide = {
  hue: number;
  kicker: string;
  title: [string, string, string];
  text: string;
  chips: { icon: string; label: string }[];
  art: () => ReactElement;
};

const tile = (icon: string, size = 18) => (
  <span className="tt-tile"><Icon name={icon} size={size} /></span>
);

/* ---------- illustrations (pure markup + CSS, no images) ---------- */

function OrbitArt() {
  const bubbles = ['pin', 'wifi', 'wind', 'coffee', 'star', 'zap'];
  return (
    <div className="ta-orbit">
      <div className="ring" />
      <div className="ring r2" />
      <div className="core"><Icon name="book" size={44} /></div>
      {bubbles.map((b, i) => (
        <span key={b} className="bub" style={{ '--a': `${i * 60 - 90}deg`, animationDelay: `${i * 0.08}s` } as CSSProperties}>
          <Icon name={b} size={20} />
        </span>
      ))}
    </div>
  );
}

function CardsArt() {
  const cards = [
    { n: 'Quiet Oak Library', p: '₹40', r: '4.8', c: 'a' },
    { n: 'Lakeview Study Hub', p: '₹55', r: '4.6', c: 'b' },
    { n: 'Nook 24×7', p: '₹35', r: '4.7', c: 'c' },
  ];
  return (
    <div className="ta-cards">
      {cards.map((k, i) => (
        <div key={k.n} className={`mc ${k.c}`} style={{ '--i': i } as CSSProperties}>
          <div className="ph"><span className="rt">★ {k.r}/5</span><span className="ht"><Icon name="heart" size={14} /></span></div>
          <div className="bd">
            <b>{k.n}</b>
            <div className="am"><Icon name="wifi" size={12} /><Icon name="wind" size={12} /><Icon name="coffee" size={12} /></div>
            <div className="pr"><b>{k.p}</b><small>/hour</small></div>
          </div>
        </div>
      ))}
    </div>
  );
}

function SeatsArt() {
  const taken = new Set([1, 4, 5, 9, 14, 15, 18, 22]);
  return (
    <div className="ta-seats">
      <div className="screen">Entrance · Window side</div>
      <div className="grid">
        {Array.from({ length: 24 }, (_, i) => (
          <i key={i} className={i === 10 ? 'sel' : taken.has(i) ? 'tk' : i % 6 === 0 ? 'pw' : ''}>{i === 10 ? 'B5' : ''}</i>
        ))}
      </div>
      <div className="lg"><span><i /> Free</span><span><i className="tk" /> Taken</span><span><i className="pw" /> Power</span></div>
      <div className="pick"><Icon name="check" size={14} /> Seat B5 · Morning · ₹160</div>
    </div>
  );
}

function PayArt() {
  return (
    <div className="ta-pay">
      <div className="opt on"><span className="tt-tile"><Icon name="card" size={16} /></span><div className="grow"><b>Pay online</b><small>UPI · cards · netbanking</small></div><span className="rd" /></div>
      <div className="opt"><span className="tt-tile"><Icon name="wallet" size={16} /></span><div className="grow"><b>Wallet</b><small>Balance ₹1,240</small></div><span className="rd" /></div>
      <div className="opt"><span className="tt-tile"><Icon name="home" size={16} /></span><div className="grow"><b>Pay at desk</b><small>Cash or UPI at the library</small></div><span className="rd" /></div>
      <div className="pass"><Icon name="tag" size={14} /> Month pass · save 20%</div>
    </div>
  );
}

function TicketArt() {
  return (
    <div className="ta-ticket">
      <div className="tk">
        <div className="tp"><small>Seat</small><b>B5</b><small>Today · 8–12</small></div>
        <div className="cut" />
        <div className="qr">
          {Array.from({ length: 49 }, (_, i) => <i key={i} className={(i * 37 + (i >> 2)) % 3 === 0 || [0, 1, 7, 8, 5, 6, 12, 13, 35, 36, 42, 43].includes(i) ? 'on' : ''} />)}
        </div>
      </div>
      <div className="gps"><span className="ping" /><Icon name="pin" size={16} /> You're at the library · 18 m</div>
    </div>
  );
}

function StudyArt() {
  return (
    <div className="ta-study">
      <svg viewBox="0 0 120 120" className="ringsvg">
        <circle cx="60" cy="60" r="50" className="bg" />
        <circle cx="60" cy="60" r="50" className="fg" />
      </svg>
      <div className="tm"><b>42:18</b><small>Focus</small></div>
      <div className="st s1"><Icon name="flame" size={16} /> 12-day streak</div>
      <div className="st s2"><Icon name="chart" size={16} /> 26 h this week</div>
    </div>
  );
}

function OwnerArt() {
  const bars = [38, 62, 48, 80, 70, 92, 66];
  return (
    <div className="ta-owner">
      <div className="dash">
        <div className="row"><b className="grow">Earnings</b><span className="up">+18%</span></div>
        <div className="big">₹48,250</div>
        <div className="bars">{bars.map((h, i) => <i key={i} style={{ height: `${h}%`, animationDelay: `${i * 0.06}s` }} />)}</div>
      </div>
      <div className="mdock">
        {['home', 'grid', 'cal', 'chart', 'shield'].map((n, i) => <span key={n} className={i === 0 ? 'on' : ''}><Icon name={n} size={18} /></span>)}
      </div>
    </div>
  );
}

const SLIDES: Slide[] = [
  { hue: 8, kicker: 'Welcome to ReadNest', title: ['Find your ', 'quiet', ' corner'], text: 'Verified libraries and study spaces near you, with Wi-Fi, AC, silence and coffee, all in one place.', chips: [{ icon: 'shield', label: 'Verified' }, { icon: 'pin', label: 'Near you' }, { icon: 'sliders', label: 'Filters' }], art: OrbitArt },
  { hue: 204, kicker: 'Explore', title: ['Compare at a ', 'glance', ''], text: 'Photos, 360° tours, ratings and honest prices per hour. Save favourites and see them on the map.', chips: [{ icon: 'star', label: 'Reviews' }, { icon: 'globe', label: 'Map view' }, { icon: 'heart', label: 'Saved' }], art: CardsArt },
  { hue: 152, kicker: 'Book', title: ['Pick your exact ', 'seat', ''], text: 'A live seat map shows what is free. Choose a power desk, a cubicle or a women-only seat and book in seconds.', chips: [{ icon: 'zap', label: 'Power desks' }, { icon: 'grid', label: 'Live map' }, { icon: 'lock', label: 'No double booking' }], art: SeatsArt },
  { hue: 262, kicker: 'Pay', title: ['Pay the way ', 'you like', ''], text: 'Pay online with UPI or a card, use your wallet, or pay at the desk. Month passes and offers bring the price down.', chips: [{ icon: 'card', label: 'UPI & cards' }, { icon: 'wallet', label: 'Wallet' }, { icon: 'gift', label: 'Offers' }], art: PayArt },
  { hue: 30, kicker: 'Check in', title: ['Scan. ', 'Sit.', ' Study.'], text: 'Your QR ticket is ready instantly. At the library, scan the desk code and we confirm you are really there.', chips: [{ icon: 'qr', label: 'QR ticket' }, { icon: 'loc', label: 'GPS check' }, { icon: 'clock', label: 'On time' }], art: TicketArt },
  { hue: 330, kicker: 'Study mode', title: ['Stay in the ', 'zone', ''], text: 'A focus timer, daily streaks and weekly hours keep you going. Your progress follows you to every library.', chips: [{ icon: 'flame', label: 'Streaks' }, { icon: 'clock', label: 'Focus timer' }, { icon: 'chart', label: 'Stats' }], art: StudyArt },
  { hue: 182, kicker: 'For owners & admins', title: ['Run your library ', 'calmly', ''], text: 'Owners manage seats, prices, offers and earnings. Admins verify libraries, payouts and keep everyone safe.', chips: [{ icon: 'grid', label: 'Seat manager' }, { icon: 'trend', label: 'Earnings' }, { icon: 'shield', label: 'Approvals' }], art: OwnerArt },
];

/* ---------- loader ---------- */

function Loader({ done }: { done: () => void }) {
  const [pct, setPct] = useState(0);
  const bg = useRef(duskScene(11));
  useEffect(() => {
    const reduce = typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    const total = reduce ? 350 : 1700;
    const start = performance.now();
    let raf = 0;
    const tick = (t: number) => {
      const p = Math.min(1, (t - start) / total);
      const eased = 1 - Math.pow(1 - p, 3);
      setPct(Math.round(eased * 100));
      if (p < 1) raf = requestAnimationFrame(tick);
      else setTimeout(done, reduce ? 0 : 280);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [done]);
  return (
    <div className="tl" style={{ backgroundImage: `url("${bg.current}")` }} onClick={done}>
      <div className="tl-line" style={{ width: `${pct}%` }} />
      <div className="tl-brand">Read<b>Nest</b></div>
      <div className="tl-copy">
        <span>Your seat.</span>
        <span className="dim">Your silence.</span>
        <span>Your streak.</span>
      </div>
      <div className="tl-pct">{pct}<small>%</small></div>
      <div className="tl-hint">Loading your library guide…</div>
    </div>
  );
}

/* ---------- tour ---------- */

export default function IntroTour({ done }: { done: () => void }) {
  const [loading, setLoading] = useState(true);
  const [i, setI] = useState(0);
  const [dir, setDir] = useState(1);
  const touch = useRef<number | null>(null);
  const last = SLIDES.length - 1;
  const s = SLIDES[i];

  const go = (n: number) => {
    if (n < 0) return;
    if (n > last) return done();
    setDir(n > i ? 1 : -1);
    setI(n);
  };

  useEffect(() => {
    if (loading) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'ArrowRight') go(i + 1);
      if (e.key === 'ArrowLeft') go(i - 1);
      if (e.key === 'Escape') done();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  if (loading) return <Loader done={() => setLoading(false)} />;

  const Art = s.art;
  return (
    <div
      className="tour"
      style={{ '--h': s.hue } as CSSProperties}
      onTouchStart={(e) => (touch.current = e.touches[0].clientX)}
      onTouchEnd={(e) => {
        if (touch.current == null) return;
        const dx = e.changedTouches[0].clientX - touch.current;
        touch.current = null;
        if (Math.abs(dx) > 50) go(dx < 0 ? i + 1 : i - 1);
      }}
      role="dialog"
      aria-label="ReadNest intro"
    >
      <div className="tour-top">
        <span className="cnt">{i + 1} / {SLIDES.length}</span>
        <span className="kick">{s.kicker}</span>
        <button className="skip" onClick={done}>Skip</button>
      </div>

      <div className="tour-stage" key={i} style={{ '--d': dir } as CSSProperties}>
        <div className="tour-art"><Art /></div>
        <div className="tour-copy">
          <h1>{s.title[0]}<em>{s.title[1]}</em>{s.title[2]}</h1>
          <p>{s.text}</p>
          <div className="tour-chips">
            {s.chips.map((c) => <span key={c.label} className="tchip">{tile(c.icon, 14)}{c.label}</span>)}
          </div>
        </div>
      </div>

      <div className="tour-foot">
        <div className="tdots">
          {SLIDES.map((_, k) => <button key={k} className={k === i ? 'on' : ''} onClick={() => go(k)} aria-label={`Slide ${k + 1}`} />)}
        </div>
        <div className="tour-btns">
          <button className="back" onClick={() => go(i - 1)} disabled={i === 0}>Back</button>
          <button className="next" onClick={() => go(i + 1)}>
            {i === last ? "Let's begin" : 'Next'} <Icon name="chev-r" size={18} />
          </button>
        </div>
      </div>
    </div>
  );
}
