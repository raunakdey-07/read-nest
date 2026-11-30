import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { notificationsApi } from '../api/notifications';
import Icon from './Icon';

/** Bell with a red unread count. Checks the server every 30 seconds and whenever the page changes. */
export default function NotificationBell({ to }: { to: string }) {
  const [count, setCount] = useState(0);
  const { pathname } = useLocation();

  useEffect(() => {
    let alive = true;
    const check = () => notificationsApi.unreadCount().then((n) => alive && setCount(n)).catch(() => {});
    check();
    const t = setInterval(check, 30_000);
    return () => {
      alive = false;
      clearInterval(t);
    };
  }, [pathname]);

  return (
    <Link to={to} className="icon-btn bell" title="Notifications" aria-label={`Notifications, ${count} unread`}>
      <Icon name="bell" />
      {count > 0 && <span className="bdg">{count > 9 ? '9+' : count}</span>}
    </Link>
  );
}
