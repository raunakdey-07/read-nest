import { api } from './client';
import type { Bank, CheckinCode, Booking, Closure, Coupon, CouponRequest, Earnings, Insights, Kyc, Library, LibraryRequest, Media, MediaKind, OwnerStats, Review, Seat, SeatStatus, SeatType, Slot } from '../types';

/** Everything a librarian can do. All calls go to /api/owner/** (LIBRARIAN role only). */
export const ownerApi = {
  libraries: () => api.get<Library[]>('/owner/libraries').then((r) => r.data),
  library: (id: number | string) => api.get<Library>(`/owner/libraries/${id}`).then((r) => r.data),
  create: (req: LibraryRequest) => api.post<Library>('/owner/libraries', req).then((r) => r.data),
  update: (id: number | string, req: LibraryRequest) => api.put<Library>(`/owner/libraries/${id}`, req).then((r) => r.data),

  seats: (libraryId: number | string) => api.get<Seat[]>(`/owner/libraries/${libraryId}/seats`).then((r) => r.data),
  generateSeats: (libraryId: number | string, body: { rowStart: string; rows: number; cols: number; type: SeatType; priceMultiplier: number; zone?: string }) =>
    api.post<Seat[]>(`/owner/libraries/${libraryId}/seats/generate`, body).then((r) => r.data),
  setSeatActive: (seatId: number, active: boolean) => api.patch<Seat>(`/owner/seats/${seatId}`, { active }).then((r) => r.data),

  // Day 6
  bookings: (date?: string) => api.get<Booking[]>('/owner/bookings', { params: date ? { date } : {} }).then((r) => r.data),
  checkIn: (code: string) => api.post<Booking>(`/owner/bookings/${encodeURIComponent(code)}/check-in`).then((r) => r.data),
  checkOut: (code: string) => api.post<Booking>(`/owner/bookings/${encodeURIComponent(code)}/check-out`).then((r) => r.data),

  // Day 7
  stats: () => api.get<OwnerStats>('/owner/stats').then((r) => r.data),

  // Day 8: live seats, payments, identity documents, photos
  occupancy: (libraryId: number | string, date: string, slot: Slot) =>
    api.get<SeatStatus[]>(`/owner/libraries/${libraryId}/occupancy`, { params: { date, slot } }).then((r) => r.data),
  markPaid: (code: string) => api.post<Booking>(`/owner/bookings/${encodeURIComponent(code)}/mark-paid`).then((r) => r.data),

  kyc: () => api.get<Kyc>('/owner/kyc').then((r) => r.data),
  /** FormData fields: fullName, aadhaarNumber, panNumber, upiId + files aadhaarFile, panFile, upiQrFile */
  submitKyc: (form: FormData) => api.post<Kyc>('/owner/kyc', form).then((r) => r.data),

  uploadMedia: (libraryId: number | string, kind: MediaKind, file: File) => {
    const form = new FormData();
    form.append('kind', kind);
    form.append('file', file);
    return api.post<Media>(`/owner/libraries/${libraryId}/media`, form).then((r) => r.data);
  },
  deleteMedia: (mediaId: number) => api.delete(`/owner/media/${mediaId}`).then((r) => r.data),

  // Phase A: coupons and reviews
  offers: () => api.get<Coupon[]>('/owner/offers').then((r) => r.data),
  createOffer: (req: CouponRequest) => api.post<Coupon>('/owner/offers', req).then((r) => r.data),
  updateOffer: (id: number, req: CouponRequest) => api.put<Coupon>(`/owner/offers/${id}`, req).then((r) => r.data),
  deleteOffer: (id: number) => api.delete(`/owner/offers/${id}`).then((r) => r.data),
  reviews: () => api.get<Review[]>('/owner/reviews').then((r) => r.data),
  reply: (reviewId: string, text: string) => api.post<Review>(`/owner/reviews/${reviewId}/reply`, { text }).then((r) => r.data),

  // seats: zones, types, prices, delete
  bulkSeats: (libraryId: number | string, body: { seatIds: number[]; active?: boolean; zone?: string; type?: SeatType; priceMultiplier?: number }) =>
    api.post<Seat[]>(`/owner/libraries/${libraryId}/seats/bulk`, body).then((r) => r.data),
  deleteSeats: (libraryId: number | string, seatIds: number[]) =>
    api.post<Seat[]>(`/owner/libraries/${libraryId}/seats/delete`, { seatIds }).then((r) => r.data),

  // closed days
  closures: (libraryId: number | string) => api.get<Closure[]>(`/owner/libraries/${libraryId}/closures`).then((r) => r.data),
  addClosure: (libraryId: number | string, date: string, reason: string) =>
    api.post<Closure>(`/owner/libraries/${libraryId}/closures`, { date, reason }).then((r) => r.data),
  deleteClosure: (id: number) => api.delete(`/owner/closures/${id}`).then((r) => r.data),

  // desk QR poster for self check-in
  checkinCode: (libraryId: number | string) => api.get<CheckinCode>(`/owner/libraries/${libraryId}/checkin-code`).then((r) => r.data),
  rotateCheckinCode: (libraryId: number | string) =>
    api.post<CheckinCode>(`/owner/libraries/${libraryId}/checkin-code/rotate`).then((r) => r.data),

  // money + insights
  earnings: () => api.get<Earnings>('/owner/earnings').then((r) => r.data),
  insights: () => api.get<Insights>('/owner/insights').then((r) => r.data),
  bank: () => api.get<Bank>('/owner/bank').then((r) => r.data),
  saveBank: (b: { holderName: string; bankName: string; ifsc: string; accountNumber: string }) =>
    api.put<Bank>('/owner/bank', b).then((r) => r.data),
};
