import { api } from './client';
import type { Closure, Coupon, Library, PlanDays, Review, Seat, Slot, ZoneLive } from '../types';

export const librariesApi = {
  nearby: (params: { lat?: number; lng?: number; radiusKm?: number; q?: string }) =>
    api.get<Library[]>('/libraries/nearby', { params }).then((r) => r.data),

  get: (id: number | string) => api.get<Library>(`/libraries/${id}`).then((r) => r.data),

  /** days > 1 = seats free on EVERY day of a week / month pass */
  availability: (id: number | string, date: string, slot: Slot, days: PlanDays = 1) =>
    api.get<Seat[]>(`/libraries/${id}/availability`, { params: { date, slot, days } }).then((r) => r.data),

  // Consumer favourites (stored in MongoDB)
  favouriteIds: () => api.get<number[]>('/consumer/favourites/ids').then((r) => r.data),
  favourites: () => api.get<Library[]>('/consumer/favourites').then((r) => r.data),
  toggleFavourite: (id: number) => api.post<number[]>(`/consumer/favourites/${id}`).then((r) => r.data),

  // Phase A: public reviews (MongoDB) and offers (SQLite)
  reviews: (id: number | string) => api.get<Review[]>(`/libraries/${id}/reviews`).then((r) => r.data),
  offers: (id: number | string) => api.get<Coupon[]>(`/libraries/${id}/offers`).then((r) => r.data),

  // live seats per zone + closed days
  live: (id: number | string, date: string, slot: Slot) =>
    api.get<ZoneLive[]>(`/libraries/${id}/live`, { params: { date, slot } }).then((r) => r.data),
  closures: (id: number | string) => api.get<Closure[]>(`/libraries/${id}/closures`).then((r) => r.data),
};
