import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { MenuItem, toast } from '../../components/ui';
import VerifyEmailCard from '../../components/VerifyEmailCard';
import { useAuth } from '../../context/AuthContext';
import { downloadText, todayISO } from '../../utils/format';

type Report = 'bookings' | 'transactions' | 'libraries' | 'users';

/** Admin "More": users, support, ranking, CSV reports. */
export default function AdminMore() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [busy, setBusy] = useState<Report | null>(null);

  const download = async (type: Report) => {
    setBusy(type);
    try {
      downloadText(`readnest-${type}-${todayISO()}.csv`, await adminApi.report(type));
      toast('Report downloaded', 'ok');
    } catch (e) {
      toast(errMsg(e), 'bad');
    } finally {
      setBusy(null);
    }
  };

  return (
    <div className="narrow">
      <div className="profile-card">
        <div className="av"><Icon name="shield" /></div>
        <div className="grow"><h2>{user?.name}</h2><div className="sm" style={{ opacity: 0.75 }}>Admin · {user?.email}</div></div>
      </div>

      <div className="mt12"><VerifyEmailCard /></div>

      <div className="sec"><h2>Manage</h2></div>
      <div className="menu">
        <MenuItem icon="users" color="c3" title="Users" sub="Students (MongoDB) and staff (SQLite)" onClick={() => navigate('/a/users')} />
        <MenuItem icon="headset" color="c6" title="Support tickets" onClick={() => navigate('/a/support')} />
        <MenuItem icon="award" color="c2" title="Top libraries & boost" sub="Ranking and per-library commission" onClick={() => navigate('/a/ranking')} />
        <MenuItem icon="bell" color="c1" title="Notifications" onClick={() => navigate('/a/notifications')} />
      </div>

      <div className="sec"><Icon name="dl" size={18} /><h2>Reports (CSV for Excel)</h2></div>
      <div className="menu">
        {(['bookings', 'transactions', 'libraries', 'users'] as Report[]).map((r) => (
          <MenuItem key={r} icon="file" color="c4" title={r[0].toUpperCase() + r.slice(1)}
            sub={busy === r ? 'Preparing…' : 'Download CSV'} onClick={() => download(r)} right={<Icon name="dl" size={18} />} />
        ))}
      </div>

      <button className="btn-danger btn-block mt24" onClick={() => { logout(); navigate('/welcome', { replace: true }); }}>
        <Icon name="logout" size={16} /> Log out
      </button>
    </div>
  );
}
