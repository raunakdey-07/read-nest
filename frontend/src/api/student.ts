import { api } from './client';
import { idemHeader } from '../utils/idempotency';
import type { Study, Wallet } from '../types';

/** Student wallet + study tracker (both stored in MongoDB). */
export const studentApi = {
  wallet: () => api.get<Wallet>('/consumer/wallet').then((r) => r.data),
  topUp: (amount: number, key?: string) => api.post<Wallet>('/consumer/wallet/topup', { amount }, idemHeader(key)).then((r) => r.data),

  study: () => api.get<Study>('/consumer/study').then((r) => r.data),
  logSession: (minutes: number, label: string) => api.post<Study>('/consumer/study/sessions', { minutes, label }).then((r) => r.data),
  setGoal: (minutes: number) => api.put<Study>('/consumer/study/goal', { minutes }).then((r) => r.data),
};
