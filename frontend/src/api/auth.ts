import { api } from './client';
import type { AuthResponse, OtpSent, Profile, RegisterRequest, Role } from '../types';

export const authApi = {
  login: (role: Role, email: string, password: string) =>
    api.post<AuthResponse>('/auth/login', { role, email, password }).then((r) => r.data),

  register: (req: RegisterRequest) =>
    api.post<AuthResponse>('/auth/register', req).then((r) => r.data),

  /** Email me a 6-digit login code (same answer whether or not the email exists). */
  otpRequest: (role: Role, email: string) => api.post<OtpSent>('/auth/otp/request', { role, email }).then((r) => r.data),
  otpLogin: (role: Role, email: string, code: string) =>
    api.post<AuthResponse>('/auth/otp/login', { role, email, code }).then((r) => r.data),

  /** Verify my own email address. */
  verifyEmailSend: () => api.post<OtpSent>('/me/verify-email').then((r) => r.data),
  verifyEmailConfirm: (code: string) => api.post<Profile>('/me/verify-email/confirm', { code }).then((r) => r.data),

  me: () => api.get<Profile>('/me').then((r) => r.data),

  updateMe: (p: { name: string; phone?: string | null; city?: string | null; lat?: number | null; lng?: number | null }) =>
    api.put<Profile>('/me', p).then((r) => r.data),
};
