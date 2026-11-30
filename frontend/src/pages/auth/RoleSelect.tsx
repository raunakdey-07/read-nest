import { useMemo, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import Icon from '../../components/Icon';
import IntroTour from '../../components/IntroTour';
import { useAuth } from '../../context/AuthContext';
import { homeFor } from '../../utils/format';
import { APP, appRoles, appUrl, SLUG_OF } from '../../appRole';
import { cloudPuff, duskScene } from '../../utils/scenery';

const ALL_ROLES = [
  { slug: 'consumer', icon: 'book', title: 'Student', text: 'Find libraries near you, book a seat and track your study.' },
  { slug: 'librarian', icon: 'home', title: 'Owner', text: 'List your library, manage seats, bookings and earnings.' },
  { slug: 'admin', icon: 'shield', title: 'Admin', text: 'Approve libraries, payments, risk and reports.' },
];
/** Only the roles this app serves (all three in the all-in-one app, one in the student / owner app). */
const ROLES = ALL_ROLES.filter((r) => appRoles().some((role) => SLUG_OF[role] === r.slug));

/** First screen: the intro once, then a cinematic welcome with "Continue as Student / Owner / Admin". */
export default function RoleSelect() {
  const { user, ready } = useAuth();
  const [role, setRole] = useState(0);
  const [onb, setOnb] = useState(() => {
    try {
      return localStorage.getItem('rn_onb') !== '1';
    } catch {
      return false;
    }
  });
  const scene = useMemo(() => duskScene(7), []);
  const puff = useMemo(() => cloudPuff(4), []);

  if (ready && user) return <Navigate to={homeFor(user.role)} replace />;
  if (onb) {
    return (
      <IntroTour
        done={() => {
          try {
            localStorage.setItem('rn_onb', '1');
          } catch {
            /* private mode */
          }
          setOnb(false);
        }}
      />
    );
  }

  const r = ROLES[role];
  return (
    <div className="welcome">
      <div className="glass-frame" style={{ backgroundImage: `url("${scene}")` }}>
        <img className="fog-puff l" src={puff} alt="" />
        <img className="fog-puff r" src={puff} alt="" />

        <nav className="gf-nav">
          <div className="row" style={{ gap: 8 }}>
            <img src="/icon.png" alt="" className="gf-logo" />
            <span className="brand">Read<b>Nest</b></span>
          </div>
          <div className="gf-links">
            <Link to="/demo" className="on">Demo</Link>
            <button onClick={() => setOnb(true)}>Intro</button>
            <Link to="/privacy">Privacy</Link>
          </div>
        </nav>

        <div className="gf-hero">
          <h1 className="stack">
            <span>Your seat.</span>
            <span className="dim">Your silence.</span>
            <span>Your streak.</span>
          </h1>
          <p>Book a quiet seat in a verified library near you. Pay your way, scan in, and study.</p>
        </div>

        <div className="frost-card">
          {ROLES.length > 1 && (
          <div className="seg" role="tablist" aria-label="Continue as">
            {ROLES.map((x, k) => (
              <button key={x.slug} role="tab" aria-selected={k === role} className={k === role ? 'on' : ''} onClick={() => setRole(k)}>
                <Icon name={x.icon} size={16} /> {x.title}
              </button>
            ))}
          </div>
          )}
          <p className="fc-text">{r.text}</p>
          <Link to={`/login/${r.slug}`} className="btn-white">Log in as {r.title.toLowerCase()} <Icon name="chev-r" size={18} /></Link>
          <Link to={`/register/${r.slug}`} className="btn-frost">Create account</Link>
          {APP === 'student' && (
            <a className="fc-other" href={appUrl('LIBRARIAN')}>Own a library? Open the owner app</a>
          )}
          {APP === 'owner' && (
            <a className="fc-other" href={appUrl('CONSUMER')}>Looking for a seat? Open the student app</a>
          )}
        </div>

        <Link to="/demo" className="frost-demo">
          <span className="pl"><Icon name="play" size={16} /></span>
          <div className="grow">
            <b>New here? Try the demo</b>
            <small>Every feature with sample data. Your real data is never touched.</small>
          </div>
          <Icon name="chev-r" />
        </Link>

        <button className="gf-intro" onClick={() => setOnb(true)}>
          <Icon name="play" size={13} /> Watch the intro again
        </button>
      </div>
    </div>
  );
}
