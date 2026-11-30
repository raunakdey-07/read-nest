import { useCallback, useEffect, useState } from 'react';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import { Alert, Loader, PageHeader } from '../../components/ui';
import type { Role, UserRow } from '../../types';
import { initials, ROLE_LABEL } from '../../utils/format';

/** All users from both databases. Students come from MongoDB, librarians/admins from SQLite. */
export default function Users() {
  const [rows, setRows] = useState<UserRow[] | null>(null);
  const [filter, setFilter] = useState<Role | 'ALL'>('ALL');
  const [error, setError] = useState('');

  const load = useCallback(() => {
    adminApi.users().then(setRows).catch((e) => setError(errMsg(e)));
  }, []);
  useEffect(load, [load]);

  const toggle = async (u: UserRow) => {
    try {
      await adminApi.setActive(u.role, u.id, !u.active);
      load();
    } catch (e) {
      setError(errMsg(e));
    }
  };

  const shown = (rows ?? []).filter((r) => filter === 'ALL' || r.role === filter);

  return (
    <div>
      <PageHeader title="Users" subtitle={rows ? `${rows.length} accounts` : undefined} />
      <div className="chips">
        {(['ALL', 'CONSUMER', 'LIBRARIAN', 'ADMIN'] as const).map((f) => (
          <button key={f} className={`chip ${filter === f ? 'on' : ''}`} onClick={() => setFilter(f)}>
            {f === 'ALL' ? 'All' : ROLE_LABEL[f]}
          </button>
        ))}
      </div>
      <Alert>{error}</Alert>
      {!rows ? (
        <Loader />
      ) : (
        <div className="card mt12" style={{ padding: '4px 16px' }}>
          {shown.map((u) => (
            <div key={u.role + u.id} className="list-row">
              <div className="avatar">{initials(u.name)}</div>
              <div className="grow" style={{ minWidth: 0 }}>
                <b className="sm">{u.name}</b>
                <div className="xs mut" style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>{u.email}</div>
                <div className="row mt8" style={{ gap: 6 }}>
                  <span className="pill">{ROLE_LABEL[u.role]}</span>
                  <span className={`pill ${u.store === 'MongoDB' ? 'ok' : 'blue'}`}>{u.store}</span>
                  {!u.active && <span className="pill bad">Blocked</span>}
                </div>
              </div>
              {u.role !== 'ADMIN' && (
                <button className={`btn-sm ${u.active ? 'btn-danger' : 'btn-teal'}`} onClick={() => toggle(u)}>
                  {u.active ? 'Block' : 'Unblock'}
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
