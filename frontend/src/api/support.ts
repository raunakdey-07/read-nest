import { api } from './client';
import type { Ticket, TicketCategory } from '../types';

/** Student help centre: raise a ticket, follow up on it. */
export const supportApi = {
  mine: () => api.get<Ticket[]>('/consumer/tickets').then((r) => r.data),
  create: (body: { category: TicketCategory; subject: string; text: string; bookingCode?: string }) =>
    api.post<Ticket>('/consumer/tickets', body).then((r) => r.data),
  followUp: (id: string, text: string) => api.post<Ticket>(`/consumer/tickets/${id}/messages`, { text }).then((r) => r.data),
};
