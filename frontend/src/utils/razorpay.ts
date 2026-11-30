import { isDemo } from '../api/client';
import { paymentsApi } from '../api/payments';
import type { Checkout, PaymentResult } from '../types';

/**
 * Opens Razorpay Checkout (UPI, cards, net banking, wallets) and, when the student pays,
 * sends Razorpay's signature to OUR server, which verifies it before anything is marked paid.
 * Resolves with the server's result; rejects with Error('cancelled') if the student closes the window.
 */

interface RazorpaySuccess { razorpay_order_id: string; razorpay_payment_id: string; razorpay_signature: string }
interface RazorpayInstance { open(): void; on(event: string, cb: (r: { error?: { description?: string } }) => void): void }
declare global {
  interface Window { Razorpay?: new (options: Record<string, unknown>) => RazorpayInstance }
}

let loading: Promise<void> | null = null;

/** Razorpay's own script, loaded only when someone pays. */
function loadScript(): Promise<void> {
  if (window.Razorpay) return Promise.resolve();
  loading ??= new Promise<void>((resolve, reject) => {
    const s = document.createElement('script');
    s.src = 'https://checkout.razorpay.com/v1/checkout.js';
    s.async = true;
    s.onload = () => resolve();
    s.onerror = () => {
      loading = null;
      reject(new Error('Could not load Razorpay. Check your internet connection.'));
    };
    document.body.appendChild(s);
  });
  return loading;
}

function openRazorpay(c: Checkout): Promise<RazorpaySuccess> {
  return new Promise((resolve, reject) => {
    if (!window.Razorpay) return reject(new Error('Razorpay is not available'));
    const rz = new window.Razorpay({
      key: c.keyId,
      order_id: c.orderId,
      amount: c.amountPaise,
      currency: c.currency,
      name: c.name,
      description: c.description,
      image: `${window.location.origin}/icon.png`,
      prefill: { name: c.prefillName, email: c.prefillEmail },
      theme: { color: '#e4574b' },
      handler: (r: RazorpaySuccess) => resolve(r),
      modal: { ondismiss: () => reject(new Error('cancelled')), confirm_close: true },
    });
    rz.on('payment.failed', (r) => reject(new Error(r.error?.description ?? 'Payment failed')));
    rz.open();
  });
}

/** Demo mode only: a pretend payment sheet, so the flow can be tried without real keys. */
function openDemoCheckout(c: Checkout): Promise<RazorpaySuccess> {
  return new Promise((resolve, reject) => {
    const ov = document.createElement('div');
    ov.className = 'ov';
    const rupees = (c.amountPaise / 100).toLocaleString('en-IN');
    ov.innerHTML = `<div class="sheet" role="dialog" aria-modal="true"><div class="grab"></div>
      <span class="pill dark">DEMO PAYMENT</span>
      <h2 style="margin-top:10px">Pay ₹${rupees}</h2>
      <p class="mut sm" style="margin:6px 0 14px">${c.description}. In the real app, Razorpay opens here with UPI, cards and net banking.</p>
      <div class="pay-o on"><b class="grow">UPI · demo@upi</b><span class="rd"></span></div>
      <div class="row" style="margin-top:16px"><button class="btn-ghost grow" data-x="cancel">Cancel</button>
      <button class="btn-primary grow" data-x="pay">Pay ₹${rupees}</button></div></div>`;
    const done = (ok: boolean) => {
      ov.remove();
      if (ok) resolve({ razorpay_order_id: c.orderId, razorpay_payment_id: 'pay_demo_' + Date.now(), razorpay_signature: 'demo' });
      else reject(new Error('cancelled'));
    };
    ov.addEventListener('click', (e) => {
      const x = (e.target as HTMLElement).closest('[data-x]')?.getAttribute('data-x');
      if (x === 'pay') done(true);
      else if (x === 'cancel' || e.target === ov) done(false);
    });
    document.body.appendChild(ov);
  });
}

export async function payWithRazorpay(checkout: Checkout): Promise<PaymentResult> {
  let r: RazorpaySuccess;
  if (isDemo()) {
    r = await openDemoCheckout(checkout);
  } else {
    await loadScript();
    r = await openRazorpay(checkout);
  }
  return paymentsApi.verify(r.razorpay_order_id, r.razorpay_payment_id, r.razorpay_signature);
}

export const isCancelled = (e: unknown) => e instanceof Error && e.message === 'cancelled';
