import { APP, APP_TITLE, appUrl } from '../appRole';
import { useAuth } from '../context/AuthContext';
import type { Role } from '../types';

/** Shown when someone is logged in to the wrong app (e.g. a student account in the owner app). */
const NAME: Record<Role, string> = { CONSUMER: 'student', LIBRARIAN: 'library owner', ADMIN: 'admin' };

export default function WrongApp({ role }: { role: Role }) {
  const { logout } = useAuth();
  const url = appUrl(role);
  return (
    <div className="app">
      <div className="page" style={{ paddingTop: 48, textAlign: 'center' }}>
        <img className="logo" src="/icon.png" alt="" style={{ width: 56, height: 56, borderRadius: 16 }} />
        <h1 className="mt16" style={{ fontSize: 24 }}>This is {APP_TITLE[APP]}</h1>
        <p className="mut mt8">You are logged in with {role === 'ADMIN' ? 'an' : 'a'} {NAME[role]} account, which uses a different app.</p>
        <a className="btn btn-primary mt24" href={url}>Open the {NAME[role]} app</a>
        <button className="btn-ghost mt12" onClick={logout}>Log out</button>
      </div>
    </div>
  );
}
