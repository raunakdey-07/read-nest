import { api } from './client';
import type { AppNotification } from '../types';

/** Works for every role - the server knows who you are from the token. */
export const notificationsApi = {
  list: () => api.get<AppNotification[]>('/notifications').then((r) => r.data),
  unreadCount: () => api.get<{ count: number }>('/notifications/unread-count').then((r) => r.data.count),
  readAll: () => api.post('/notifications/read-all').then((r) => r.data),
};
