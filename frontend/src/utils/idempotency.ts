import { useRef } from 'react';
import axios from 'axios';

/**
 * "Do it once" keys for money actions (booking, wallet top-up, online payment).
 * One key per tap of the button. If the connection drops before the answer arrives, the next tap sends
 * the SAME key, so the server answers "already done" instead of booking or charging twice.
 */
export function newIdempotencyKey(): string {
  const c = globalThis.crypto as Crypto | undefined;
  if (c?.randomUUID) return c.randomUUID();
  return 'k' + Date.now().toString(36) + Math.random().toString(36).slice(2, 12);
}

/** Keep the key while the outcome is unknown (no answer); start fresh after any answer from the server. */
export function shouldKeepKey(error: unknown): boolean {
  return axios.isAxiosError(error) && !error.response;
}

export function useIdempotencyKey() {
  const key = useRef<string | null>(null);
  return {
    /** The key for this attempt (the same one again after a dropped connection). */
    get: () => (key.current ??= newIdempotencyKey()),
    /** Call after the server answered (success or a clear error): the next tap is a new action. */
    done: () => {
      key.current = null;
    },
    /** Call in catch: forgets the key unless the connection dropped. */
    settle: (error: unknown) => {
      if (!shouldKeepKey(error)) key.current = null;
    },
  };
}

export const idemHeader = (key?: string) => (key ? { headers: { 'Idempotency-Key': key } } : undefined);
