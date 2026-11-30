import type { ReactNode } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import type { Role } from '../types';
import { homeFor } from '../utils/format';
import { Loader } from './ui';
import { servesRole } from '../appRole';
import WrongApp from './WrongApp';

/**
 * Guards a group of pages:
 *  - not logged in        -> go to the role-select screen
 *  - logged in, wrong role -> go to YOUR role's home (a student can't open /a admin pages)
 */
export default function ProtectedRoute({ role, children }: { role: Role; children: ReactNode }) {
  const { user, ready } = useAuth();
  if (!ready) return <Loader />;
  if (!user) return <Navigate to="/welcome" replace />;
  if (!servesRole(user.role)) return <WrongApp role={user.role} />;   // separate apps per role
  if (user.role !== role) return <Navigate to={homeFor(user.role)} replace />;
  return <>{children}</>;
}
