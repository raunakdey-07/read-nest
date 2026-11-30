import { api } from './client';
import { idemHeader } from '../utils/idempotency';
import type { Booking, CancelResult, PaymentMode, PlanDays, Quote, Review, Slot } from '../types';

export interface BookingRequest {
  libraryId: number;
  seatId: number;
  date: string;
  slot: Slot;
  paymentMode: PaymentMode;
  days: PlanDays;
  couponCode?: string;
}

export const bookingsApi = {
  /** Price breakdown (plan discount + coupon). Saves nothing. */
  quote: (body: BookingRequest) => api.post<Quote>('/bookings/quote', body).then((r) => r.data),

  /** key = Idempotency-Key, so a repeated tap never books twice */
  create: (body: BookingRequest, key?: string) => api.post<Booking>('/bookings', body, idemHeader(key)).then((r) => r.data),

  mine: () => api.get<Booking[]>('/bookings/mine').then((r) => r.data),

  cancel: (id: number) => api.post<CancelResult>(`/bookings/${id}/cancel`).then((r) => r.data),

  // Phase A
  /** code = the scanned desk QR text, or the 6 characters printed under it */
  selfCheckIn: (id: number, lat: number, lng: number, code: string) =>
    api.post<Booking>(`/bookings/${id}/self-check-in`, { lat, lng, code }).then((r) => r.data),
  review: (id: number, rating: number, text: string) =>
    api.post<Review>(`/bookings/${id}/review`, { rating, text }).then((r) => r.data),
};
