import { api } from './client';
import { idemHeader } from '../utils/idempotency';
import type { Checkout, PaymentConfig, PaymentResult } from '../types';

/** Razorpay online payments. The server creates orders and checks every signature. */
export const paymentsApi = {
  config: () => api.get<PaymentConfig>('/payments/config').then((r) => r.data),
  forBooking: (bookingId: number, key?: string) => api.post<Checkout>(`/payments/booking/${bookingId}`, undefined, idemHeader(key)).then((r) => r.data),
  forWallet: (amount: number, key?: string) => api.post<Checkout>('/payments/wallet', { amount }, idemHeader(key)).then((r) => r.data),
  verify: (orderId: string, paymentId: string, signature: string) =>
    api.post<PaymentResult>('/payments/verify', { orderId, paymentId, signature }).then((r) => r.data),
};
