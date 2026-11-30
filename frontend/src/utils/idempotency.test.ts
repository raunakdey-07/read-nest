import { describe, expect, it } from 'vitest';
import { AxiosError, AxiosHeaders } from 'axios';
import { idemHeader, newIdempotencyKey, shouldKeepKey } from './idempotency';

describe('Do-it-once keys for money actions (IDM)', () => {
  it('TC-IDM-009 · Every tap gets a new, valid key', () => {
    const a = newIdempotencyKey();
    const b = newIdempotencyKey();
    expect(a).not.toBe(b);
    expect(a).toMatch(/^[A-Za-z0-9_-]{8,100}$/);
    expect(idemHeader(a)).toEqual({ headers: { 'Idempotency-Key': a } });
    expect(idemHeader(undefined)).toBeUndefined();
  });

  it('TC-IDM-010 · The key is kept only when the connection dropped (no answer from the server)', () => {
    const dropped = new AxiosError('Network Error', 'ERR_NETWORK');
    const answered = new AxiosError('Bad request', 'ERR_BAD_REQUEST', undefined, undefined, {
      status: 400, statusText: 'Bad Request', data: {}, headers: {}, config: { headers: new AxiosHeaders() },
    });
    expect(shouldKeepKey(dropped)).toBe(true);
    expect(shouldKeepKey(answered)).toBe(false);
    expect(shouldKeepKey(new Error('other'))).toBe(false);
  });
});
