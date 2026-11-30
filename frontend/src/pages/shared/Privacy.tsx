import { Link, useNavigate } from 'react-router-dom';
import Icon from '../../components/Icon';

/**
 * Plain-language privacy notice. DRAFT: have a lawyer review it against India's
 * Digital Personal Data Protection Act, 2023 and its rules before real users sign up.
 */
const SECTIONS: { icon: string; title: string; body: string[] }[] = [
  { icon: 'user', title: 'What we collect', body: [
    'Students: name, email, phone (optional), city and location you choose to share, bookings, wallet, study sessions, reviews and support tickets.',
    'Library owners: name, email, phone, library details and photos, Aadhaar (last 4 digits only), PAN number, UPI ID and payment QR, bank account (last 4 digits only).',
  ] },
  { icon: 'shield', title: 'Why we use it', body: [
    'To let you find and book seats, check you in, take payments, pay owners, prevent fraud and answer support questions.',
    'Owner identity documents are used only to verify that a real person runs the library and to pay them.',
  ] },
  { icon: 'lock', title: 'How we protect it', body: [
    'Passwords are stored only as secure hashes. Login codes are stored only as hashes and expire in 10 minutes.',
    'We never keep the full Aadhaar number. Aadhaar and PAN images are deleted once an admin has verified them.',
    'Card and UPI payments are handled by Razorpay; ReadNest never sees your card number or UPI PIN.',
    'Location is used only when you search nearby or check in, and is not tracked in the background.',
  ] },
  { icon: 'users', title: 'Who can see it', body: [
    'Library owners see the name and booking details of students who book their library.',
    'ReadNest admins can see account and booking details to run the service and handle complaints.',
    'We do not sell your data.',
  ] },
  { icon: 'clock', title: 'How long we keep it', body: [
    'Account data is kept while your account is active. Booking and payment records are kept as long as tax and accounting law requires.',
  ] },
  { icon: 'edit', title: 'Your choices', body: [
    'You can see and edit your profile, withdraw consent, and ask us to correct or delete your data by raising a ticket in the Help centre.',
  ] },
];

export default function Privacy() {
  const navigate = useNavigate();
  return (
    <div className="app">
      <div className="page narrow" style={{ margin: '0 auto', paddingTop: 20 }}>
        <div className="row">
          <button className="icon-btn flat" onClick={() => navigate(-1)} aria-label="Back"><Icon name="chev-l" /></button>
          <Link to="/welcome" className="brand grow" style={{ fontSize: 20 }}>Read<b>Nest</b></Link>
        </div>
        <h1 className="mt16">Your <em>privacy</em></h1>
        <p className="mut mt8">What ReadNest stores, why, and what you can do about it. Last updated November 2026.</p>
        <div className="banner mt12"><Icon name="info" /><div className="xs">Draft notice for review by a lawyer before launch.</div></div>
        <div className="stack mt16">
          {SECTIONS.map((s) => (
            <div key={s.title} className="card" style={{ boxShadow: 'none' }}>
              <div className="row"><span className="ico-tile c3"><Icon name={s.icon} size={18} /></span><h2 className="grow">{s.title}</h2></div>
              <ul className="rules mt8">{s.body.map((b) => <li key={b}>{b}</li>)}</ul>
            </div>
          ))}
        </div>
        <p className="hint tc mt16">Questions? Raise a ticket in the Help centre.</p>
      </div>
    </div>
  );
}
