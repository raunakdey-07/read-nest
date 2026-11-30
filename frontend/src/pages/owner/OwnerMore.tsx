import { useNavigate } from 'react-router-dom';
import Icon from '../../components/Icon';
import { MenuItem } from '../../components/ui';
import VerifyEmailCard from '../../components/VerifyEmailCard';
import { useAuth } from '../../context/AuthContext';
import { initials } from '../../utils/format';

/** Owner "More" tab: everything that doesn't fit in the dock. */
export default function OwnerMore() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  if (!user) return null;
  return (
    <div className="narrow">
      <div className="profile-card">
        <div className="av">{initials(user.name)}</div>
        <div className="grow"><h2>{user.name}</h2><div className="sm" style={{ opacity: 0.75 }}>Library owner · {user.email}</div></div>
        <button className="icon-btn flat" onClick={() => navigate('/o/profile')} aria-label="Edit profile"><Icon name="edit" /></button>
      </div>

      <div className="mt12"><VerifyEmailCard /></div>

      <div className="sec"><h2>Your library</h2></div>
      <div className="menu">
        <MenuItem icon="home" color="c2" title="Library profile & setup" sub="Details, location, amenities, rules" onClick={() => navigate('/o/libraries')} />
        <MenuItem icon="camera" color="c6" title="Photos & 360° tour" onClick={() => navigate('/o/libraries')} />
        <MenuItem icon="grid" color="c3" title="Seats & zones" onClick={() => navigate('/o/seats')} />
        <MenuItem icon="qr" color="c2" title="Desk check-in QR" sub="Print it for students to scan" onClick={() => navigate('/o/checkin-qr')} />
        <MenuItem icon="cal" color="c5" title="Closed days" onClick={() => navigate('/o/closures')} />
      </div>

      <div className="sec"><h2>Grow</h2></div>
      <div className="menu">
        <MenuItem icon="percent" color="c2" title="Plans & pricing" sub="Peak, weekend, passes, seat types" onClick={() => navigate('/o/pricing')} />
        <MenuItem icon="tag" color="c5" title="Offers & coupons" onClick={() => navigate('/o/offers')} />
        <MenuItem icon="star" color="c4" title="Reviews" onClick={() => navigate('/o/reviews')} />
        <MenuItem icon="trend" color="c1" title="Insights" onClick={() => navigate('/o/insights')} />
      </div>

      <div className="sec"><h2>Money & trust</h2></div>
      <div className="menu">
        <MenuItem icon="wallet" color="c3" title="Earnings & settlements" onClick={() => navigate('/o/earnings')} />
        <MenuItem icon="card" color="c6" title="Bank account" onClick={() => navigate('/o/earnings')} />
        <MenuItem icon="shield" color="c1" title="Identity documents" sub="Aadhaar, PAN, UPI QR" onClick={() => navigate('/o/kyc')} />
        <MenuItem icon="bell" color="c2" title="Notifications" onClick={() => navigate('/o/notifications')} />
        <MenuItem icon="lock" color="c3" title="Privacy" onClick={() => navigate('/privacy')} />
      </div>

      <button className="btn-danger btn-block mt24" onClick={() => { logout(); navigate('/welcome', { replace: true }); }}>
        <Icon name="logout" size={16} /> Log out
      </button>
    </div>
  );
}
