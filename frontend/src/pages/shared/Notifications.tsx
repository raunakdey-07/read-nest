import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { notificationsApi } from '../../api/notifications';
import { Alert, Empty, Loader, PageHeader } from '../../components/ui';
import type { AppNotification } from '../../types';
import { timeAgo } from '../../utils/format';

/** Same page for all three roles - the server returns only YOUR notifications (stored in MongoDB). */
export default function Notifications() {
  const [list, setList] = useState<AppNotification[] | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    notificationsApi
      .list()
      .then((l) => {
        setList(l);
        if (l.some((n) => !n.read)) notificationsApi.readAll().catch(() => {});   // opening the page = read
      })
      .catch((e) => setError(errMsg(e)));
  }, []);

  if (!list) return error ? <Alert>{error}</Alert> : <Loader />;

  return (
    <div>
      <PageHeader title="Notifications" subtitle="Bookings, payments, approvals and replies" />
      {list.length === 0 ? (
        <Empty icon="🔔" title="You're all caught up" />
      ) : (
        <div className="card" style={{ padding: '4px 16px' }}>
          {list.map((n) => {
            const body = (
              <>
                {!n.read && <span className="dot" />}
                <div className="grow">
                  <b className="sm">{n.title}</b>
                  <div className="xs mut">{n.body}</div>
                </div>
                <span className="xs mut" style={{ whiteSpace: 'nowrap' }}>{timeAgo(n.createdAt)}</span>
              </>
            );
            return n.link ? (
              <Link key={n.id} to={n.link} className={`list-row notif ${n.read ? '' : 'unread'}`}>{body}</Link>
            ) : (
              <div key={n.id} className={`list-row notif ${n.read ? '' : 'unread'}`}>{body}</div>
            );
          })}
        </div>
      )}
    </div>
  );
}
