import { Navigate, Route, Routes } from 'react-router-dom';
import AppLayout from './components/AppLayout';
import ProtectedRoute from './components/ProtectedRoute';
import { Loader } from './components/ui';
import { useAuth } from './context/AuthContext';
import { homeFor } from './utils/format';
import { APP, servesRole } from './appRole';
import WrongApp from './components/WrongApp';

import RoleSelect from './pages/auth/RoleSelect';
import DemoTour from './pages/demo/DemoTour';
import Login from './pages/auth/Login';
import Register from './pages/auth/Register';
import Profile from './pages/shared/Profile';
import Notifications from './pages/shared/Notifications';
import Privacy from './pages/shared/Privacy';

import Explore from './pages/consumer/Explore';
import LibraryDetail from './pages/consumer/LibraryDetail';
import BookSeat from './pages/consumer/BookSeat';
import MyBookings from './pages/consumer/MyBookings';
import Ticket from './pages/consumer/Ticket';
import Help from './pages/consumer/Help';
import Saved from './pages/consumer/Saved';
import Study from './pages/consumer/Study';
import Me from './pages/consumer/Me';
import WalletPage from './pages/consumer/WalletPage';

import OwnerHome from './pages/owner/OwnerHome';
import OwnerLibraries from './pages/owner/OwnerLibraries';
import LibraryForm from './pages/owner/LibraryForm';
import SeatManager, { OwnerSeats } from './pages/owner/SeatManager';
import OwnerBookings from './pages/owner/OwnerBookings';
import OwnerKyc from './pages/owner/OwnerKyc';
import LibraryMediaPage from './pages/owner/LibraryMediaPage';
import OwnerOffers from './pages/owner/OwnerOffers';
import OwnerReviews from './pages/owner/OwnerReviews';
import Earnings from './pages/owner/Earnings';
import Insights from './pages/owner/Insights';
import Pricing from './pages/owner/Pricing';
import Closures from './pages/owner/Closures';
import OwnerMore from './pages/owner/OwnerMore';
import CheckinPoster from './pages/owner/CheckinPoster';

import AdminHome from './pages/admin/AdminHome';
import Approvals from './pages/admin/Approvals';
import Users from './pages/admin/Users';
import Support from './pages/admin/Support';
import Money from './pages/admin/Money';
import Risk from './pages/admin/Risk';
import Ranking from './pages/admin/Ranking';
import AdminMore from './pages/admin/AdminMore';

/** "/" sends you to your role's home if logged in, otherwise to the role picker. */
function RootRedirect() {
  const { user, ready } = useAuth();
  if (!ready) return <Loader />;
  if (user && !servesRole(user.role)) return <WrongApp role={user.role} />;
  return <Navigate to={user ? homeFor(user.role) : '/welcome'} replace />;
}

/**
 * Three route groups = three apps:
 *   /c/*  student      /o/*  library owner      /a/*  admin
 * A single-role build (npm run dev:owner etc., see appRole.ts) only contains its own group,
 * so the owner app has no student or admin screens at all.
 */
export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRedirect />} />
      <Route path="/welcome" element={APP === 'admin' ? <Navigate to="/login/admin" replace /> : <RoleSelect />} />
      <Route path="/demo" element={<DemoTour />} />
      <Route path="/privacy" element={<Privacy />} />
      <Route path="/login/:role" element={<Login />} />
      <Route path="/register/:role" element={<Register />} />

      {servesRole('CONSUMER') && (
      <Route path="/c" element={<ProtectedRoute role="CONSUMER"><AppLayout /></ProtectedRoute>}>
        <Route index element={<Explore />} />
        <Route path="library/:id" element={<LibraryDetail />} />
        <Route path="library/:id/book" element={<BookSeat />} />
        <Route path="saved" element={<Saved />} />
        <Route path="bookings" element={<MyBookings />} />
        <Route path="bookings/:id" element={<Ticket />} />
        <Route path="study" element={<Study />} />
        <Route path="me" element={<Me />} />
        <Route path="wallet" element={<WalletPage />} />
        <Route path="help" element={<Help />} />
        <Route path="notifications" element={<Notifications />} />
        <Route path="profile" element={<Profile />} />
      </Route>
      )}

      {servesRole('LIBRARIAN') && (
      <Route path="/o" element={<ProtectedRoute role="LIBRARIAN"><AppLayout /></ProtectedRoute>}>
        <Route index element={<OwnerHome />} />
        <Route path="seats" element={<OwnerSeats />} />
        <Route path="libraries" element={<OwnerLibraries />} />
        <Route path="libraries/new" element={<LibraryForm />} />
        <Route path="libraries/:id/edit" element={<LibraryForm />} />
        <Route path="libraries/:id/seats" element={<SeatManager />} />
        <Route path="libraries/:id/media" element={<LibraryMediaPage />} />
        <Route path="kyc" element={<OwnerKyc />} />
        <Route path="bookings" element={<OwnerBookings />} />
        <Route path="earnings" element={<Earnings />} />
        <Route path="insights" element={<Insights />} />
        <Route path="pricing" element={<Pricing />} />
        <Route path="closures" element={<Closures />} />
        <Route path="offers" element={<OwnerOffers />} />
        <Route path="reviews" element={<OwnerReviews />} />
        <Route path="more" element={<OwnerMore />} />
        <Route path="checkin-qr" element={<CheckinPoster />} />
        <Route path="notifications" element={<Notifications />} />
        <Route path="profile" element={<Profile />} />
      </Route>
      )}

      {servesRole('ADMIN') && (
      <Route path="/a" element={<ProtectedRoute role="ADMIN"><AppLayout /></ProtectedRoute>}>
        <Route index element={<AdminHome />} />
        <Route path="approvals" element={<Approvals />} />
        <Route path="money" element={<Money />} />
        <Route path="risk" element={<Risk />} />
        <Route path="ranking" element={<Ranking />} />
        <Route path="users" element={<Users />} />
        <Route path="support" element={<Support />} />
        <Route path="more" element={<AdminMore />} />
        <Route path="notifications" element={<Notifications />} />
        <Route path="profile" element={<Profile />} />
      </Route>
      )}

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
