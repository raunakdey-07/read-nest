import { useState } from 'react';
import { Link } from 'react-router-dom';
import { isDemo } from '../../api/client';
import Icon from '../../components/Icon';
import { exitDemo, startDemo } from '../../demo/demoApi';
import type { Role } from '../../types';
import { libraryArt } from '../../utils/art';
import { appRoles } from '../../appRole';

interface Feature { icon: string; title: string; text: string; path: string }

/** Everything each role can do, with a button that opens that exact screen in the demo. */
const FEATURES: Record<Role, { title: string; color: string; intro: string; items: Feature[] }> = {
  CONSUMER: {
    title: 'Student', color: 'c3', intro: 'Find a quiet library near you, book an exact seat and track your study.',
    items: [
      { icon: 'search', title: 'Explore nearby libraries', text: 'Your location or a city, search, categories, filters, sort, map view and real libraries from OpenStreetMap.', path: '/c' },
      { icon: 'cpu', title: 'Picked for you', text: 'Suggestions based on what you saved and what is close and highly rated.', path: '/c' },
      { icon: 'book', title: 'Library page', text: 'Photos, 360° tour, live free seats per zone, plans, offers, house rules, reviews and directions.', path: '/c/library/1' },
      { icon: 'grid', title: 'Book an exact seat', text: 'Day, week or month pass, time slot, seat map with zones, coupon codes and a price breakdown.', path: '/c/library/1/book' },
      { icon: 'card', title: 'Pay online', text: 'UPI, cards and net banking through Razorpay. The seat is held for 20 minutes while you pay.', path: '/c/library/1/book' },
      { icon: 'wallet', title: 'Wallet', text: 'Add money once, pay in one tap and get 2% cashback. Refunds come back instantly.', path: '/c/wallet' },
      { icon: 'qr', title: 'QR ticket & self check-in', text: 'Show your QR at the desk, or scan the library\'s desk QR + GPS to check in yourself (demo code: DEMO42).', path: '/c/bookings' },
      { icon: 'mail', title: 'Email code login', text: 'Log in with a 6-digit code instead of a password, and verify your email.', path: '/c/me' },
      { icon: 'flame', title: 'Study mode', text: 'Focus timer, daily goal, streak, weekly chart and achievements.', path: '/c/study' },
      { icon: 'star', title: 'Reviews', text: 'Rate a library after you checked in. Owners can reply.', path: '/c/bookings' },
      { icon: 'heart', title: 'Saved libraries', text: 'Tap the heart to keep favourites in one place.', path: '/c/saved' },
      { icon: 'headset', title: 'Help centre', text: 'FAQ and support tickets answered by the ReadNest team.', path: '/c/help' },
      { icon: 'bell', title: 'Notifications', text: 'Booking confirmed, payment received, replies and more.', path: '/c/notifications' },
    ],
  },
  LIBRARIAN: {
    title: 'Library owner', color: 'c2', intro: 'List one library, manage seats live, run offers and get paid every week.',
    items: [
      { icon: 'home', title: 'Dashboard', text: 'Revenue, occupancy, bookings and who is arriving today.', path: '/o' },
      { icon: 'shield', title: 'Identity check', text: 'Aadhaar, PAN and UPI QR are verified by an admin before the library goes live.', path: '/o/kyc' },
      { icon: 'grid', title: 'Live seat layout', text: 'See booked and checked-in seats live. Edit zones, seat types and prices, switch seats off.', path: '/o/seats' },
      { icon: 'list', title: 'Bookings & check-in', text: 'Type or scan the booking code, check in, check out and mark paid.', path: '/o/bookings' },
      { icon: 'qr', title: 'Desk check-in QR', text: 'Print a poster students scan to check themselves in. Make a new code any time.', path: '/o/checkin-qr' },
      { icon: 'percent', title: 'Pricing', text: 'Hourly price, peak slot, weekend extra, week/month pass discounts, seat-type prices.', path: '/o/pricing' },
      { icon: 'cal', title: 'Closed days', text: 'Holidays and maintenance days that students cannot book.', path: '/o/closures' },
      { icon: 'tag', title: 'Offers', text: 'Create coupon codes with a limit, minimum amount and end date.', path: '/o/offers' },
      { icon: 'star', title: 'Reviews', text: 'Rating summary, filters and reply to students.', path: '/o/reviews' },
      { icon: 'wallet', title: 'Earnings & payouts', text: 'What you collected, commission, weekly settlements and bank details.', path: '/o/earnings' },
      { icon: 'trend', title: 'Insights', text: '14-day charts, busiest slots, zone occupancy and tips.', path: '/o/insights' },
    ],
  },
  ADMIN: {
    title: 'Admin', color: 'c1', intro: 'Keep the platform trusted: approve libraries, handle money, risk and support.',
    items: [
      { icon: 'chart', title: 'Platform overview', text: 'Students, owners, libraries, bookings and 30-day analytics.', path: '/a' },
      { icon: 'check', title: 'Approvals', text: 'Check owner documents and photos, then approve, reject or suspend libraries.', path: '/a/approvals' },
      { icon: 'wallet', title: 'Payments', text: 'Refunds to send, all transactions, commission and wallet cashback settings.', path: '/a/money' },
      { icon: 'shield', title: 'Risk & fraud', text: 'Alerts for cancellations, no-shows, seat hoarding, unpaid visits and low ratings.', path: '/a/risk' },
      { icon: 'award', title: 'Library ranking', text: 'Score each library, boost the best ones, set a commission per library.', path: '/a/ranking' },
      { icon: 'users', title: 'Users', text: 'Students (MongoDB) and staff (SQLite) in one list; block or unblock.', path: '/a/users' },
      { icon: 'headset', title: 'Support', text: 'Reply to student tickets and resolve them.', path: '/a/support' },
      { icon: 'dl', title: 'Reports', text: 'Download bookings, transactions, libraries and users as CSV for Excel.', path: '/a/more' },
    ],
  },
};

/** "See what ReadNest can do" - a separate demo with sample data. Never touches the real databases. */
export default function DemoTour() {
  const [tab, setTab] = useState<Role>(appRoles()[0]);
  const f = FEATURES[tab];

  return (
    <div className="app">
      <div className="page" style={{ paddingTop: 24 }}>
        <div className="row">
          <Link to="/welcome" className="row grow">
            <img className="logo" src="/icon.png" alt="" style={{ width: 40, height: 40, borderRadius: 13 }} />
            <div className="brand" style={{ fontSize: 22 }}>Read<b>Nest</b></div>
          </Link>
          {isDemo() ? (
            <button className="btn-ghost btn-sm" onClick={exitDemo}>Exit demo</button>
          ) : (
            <Link to="/welcome" className="btn btn-ghost btn-sm">Back</Link>
          )}
        </div>

        <div className="demo-hero mt16">
          <img src={libraryArt('demo-tour', 0, 3)} alt="" />
          <div>
            <span className="pill dark">DEMO</span>
            <h1 className="mt8">See what <em>ReadNest</em> can do</h1>
            <p className="mut mt8">Pick a role and open any screen. Everything uses <b>sample data that lives only in this browser tab</b>. Nothing is saved to your real database, and it resets when you exit.</p>
          </div>
        </div>

        {appRoles().length > 1 && (
        <div className="seg mt16">
          {appRoles().map((r) => (
            <button key={r} className={tab === r ? 'on' : ''} onClick={() => setTab(r)}>{FEATURES[r].title}</button>
          ))}
        </div>
        )}

        <div className={`role-card ${f.color} mt16`}>
          <span className="ico-tile"><Icon name={tab === 'CONSUMER' ? 'book' : tab === 'LIBRARIAN' ? 'home' : 'shield'} size={24} /></span>
          <div className="grow">
            <h3>{f.title}</h3>
            <p className="sm" style={{ opacity: 0.75 }}>{f.intro}</p>
          </div>
          <button className="btn-primary" onClick={() => startDemo(tab)}>Start as {f.title.toLowerCase()}</button>
        </div>

        <div className="demo-grid mt16">
          {f.items.map((it) => (
            <button key={it.title} className="demo-feature" onClick={() => startDemo(tab, it.path)}>
              <span className={`ico-tile ${f.color}`}><Icon name={it.icon} size={20} /></span>
              <b>{it.title}</b>
              <span className="sm mut">{it.text}</span>
              <span className="xs ac-text">Open in demo <Icon name="chev-r" size={12} /></span>
            </button>
          ))}
        </div>

        <div className="tip c6 mt24">
          <Icon name="info" />
          <div className="sm">
            In the demo you can book seats, cancel, add wallet money, run the timer, check students in and approve libraries.
            Uploads and real payments are switched off. To use real data, exit the demo and log in normally.
          </div>
        </div>
      </div>
    </div>
  );
}
