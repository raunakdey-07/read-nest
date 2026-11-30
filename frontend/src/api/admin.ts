import { api } from './client';
import type { AdminStats, Analytics, Kyc, Library, LibraryStatus, PlatformSettings, RankRow, RiskAlert, Role, Ticket, TicketStatus, TxRow, UserRow } from '../types';

/** Admin-only calls (/api/admin/**). */
export const adminApi = {
  stats: () => api.get<AdminStats>('/admin/stats').then((r) => r.data),
  libraries: (status?: LibraryStatus) =>
    api.get<Library[]>('/admin/libraries', { params: status ? { status } : {} }).then((r) => r.data),
  approve: (id: number) => api.post<Library>(`/admin/libraries/${id}/approve`).then((r) => r.data),
  reject: (id: number, reason: string) => api.post<Library>(`/admin/libraries/${id}/reject`, { reason }).then((r) => r.data),
  suspend: (id: number) => api.post<Library>(`/admin/libraries/${id}/suspend`).then((r) => r.data),
  users: () => api.get<UserRow[]>('/admin/users').then((r) => r.data),
  setActive: (role: Role, id: string, active: boolean) =>
    api.patch(`/admin/users/${role}/${id}/active`, { active }).then((r) => r.data),

  // Day 8: owner identity documents
  kyc: (ownerId: number) => api.get<Kyc>(`/admin/kyc/${ownerId}`).then((r) => r.data),
  verifyKyc: (ownerId: number) => api.post<Kyc>(`/admin/kyc/${ownerId}/verify`).then((r) => r.data),
  rejectKyc: (ownerId: number, reason: string) => api.post<Kyc>(`/admin/kyc/${ownerId}/reject`, { reason }).then((r) => r.data),

  // Phase A: support tickets (MongoDB)
  tickets: (status?: TicketStatus) =>
    api.get<Ticket[]>('/admin/tickets', { params: status ? { status } : {} }).then((r) => r.data),
  replyTicket: (id: string, text: string, status?: TicketStatus) =>
    api.post<Ticket>(`/admin/tickets/${id}/reply`, { text, status }).then((r) => r.data),

  // money
  settings: () => api.get<PlatformSettings>('/admin/settings').then((r) => r.data),
  saveSettings: (s: PlatformSettings) => api.put<PlatformSettings>('/admin/settings', s).then((r) => r.data),
  setCommission: (id: number, percent: number | null) => api.patch<Library>(`/admin/libraries/${id}/commission`, { percent }).then((r) => r.data),
  setBoost: (id: number, boost: number) => api.patch<Library>(`/admin/libraries/${id}/boost`, { boost }).then((r) => r.data),
  transactions: () => api.get<TxRow[]>('/admin/transactions').then((r) => r.data),
  refunds: () => api.get<TxRow[]>('/admin/refunds').then((r) => r.data),
  markRefunded: (bookingId: number) => api.post<TxRow>(`/admin/refunds/${bookingId}/done`).then((r) => r.data),

  // risk, ranking, analytics, reports
  alerts: () => api.get<RiskAlert[]>('/admin/alerts').then((r) => r.data),
  actionAlert: (key: string, note: string) => api.post('/admin/alerts/action', { key, note }).then((r) => r.data),
  ranking: () => api.get<RankRow[]>('/admin/ranking').then((r) => r.data),
  analytics: () => api.get<Analytics>('/admin/analytics').then((r) => r.data),
  report: (type: 'bookings' | 'transactions' | 'libraries' | 'users') =>
    api.get<string>(`/admin/reports/${type}`, { responseType: 'text' }).then((r) => r.data),
};
