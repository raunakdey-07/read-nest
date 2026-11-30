import { Link } from 'react-router-dom';
import { isDemo } from '../api/client';
import { exitDemo, startDemo } from '../demo/demoApi';
import type { Role } from '../types';
import Icon from './Icon';

/** Strip shown on every screen in demo mode: switch role, see all features, or exit. */
export default function DemoBanner({ role }: { role: Role }) {
  if (!isDemo()) return null;
  const roles: [Role, string][] = [['CONSUMER', 'Student'], ['LIBRARIAN', 'Owner'], ['ADMIN', 'Admin']];
  return (
    <div className="demo-banner" role="note">
      <span className="pill dark">DEMO</span>
      <span className="xs grow ell">Sample data · nothing is saved</span>
      <div className="demo-roles">
        {roles.map(([r, label]) => (
          <button key={r} className={r === role ? 'on' : ''} onClick={() => r !== role && startDemo(r)}>{label}</button>
        ))}
      </div>
      <Link to="/demo" className="btn btn-sm btn-ghost" title="All features"><Icon name="list" size={14} /></Link>
      <button className="btn-sm" onClick={exitDemo}>Exit</button>
    </div>
  );
}
