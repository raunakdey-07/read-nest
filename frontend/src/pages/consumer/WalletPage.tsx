import { useEffect, useState } from 'react';
import { useIdempotencyKey } from '../../utils/idempotency';
import { useNavigate } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { studentApi } from '../../api/student';
import { paymentsApi } from '../../api/payments';
import { isCancelled, payWithRazorpay } from '../../utils/razorpay';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, Sheet, toast } from '../../components/ui';
import type { PaymentConfig, Wallet, WalletTx } from '../../types';
import { inr, timeAgo } from '../../utils/format';

const TX_ICON: Record<WalletTx['type'], [string, string]> = {
  TOPUP: ['plus', 'c3'],
  PAYMENT: ['card', 'c5'],
  REFUND: ['refresh', 'c6'],
  CASHBACK: ['gift', 'c2'],
};

/** Wallet: balance, add money (test mode) and every transaction. Balance lives in MongoDB. */
export default function WalletPage() {
  const navigate = useNavigate();
  const [w, setW] = useState<Wallet | null>(null);
  const [error, setError] = useState('');
  const [open, setOpen] = useState(false);
  const [amount, setAmount] = useState(500);
  const [busy, setBusy] = useState(false);
  const [payCfg, setPayCfg] = useState<PaymentConfig | null>(null);

  useEffect(() => {
    studentApi.wallet().then(setW).catch((e) => setError(errMsg(e)));
    paymentsApi.config().then(setPayCfg).catch(() => {});
  }, []);

  const idem = useIdempotencyKey();

  const add = async () => {
    setBusy(true);
    try {
      if (payCfg?.enabled) {
        const checkout = await paymentsApi.forWallet(amount, idem.get());
        idem.done();
        await payWithRazorpay(checkout);   // server credits only after verifying
        setW(await studentApi.wallet());
      } else {
        setW(await studentApi.topUp(amount, idem.get()));   // test mode: no real money
        idem.done();
      }
      setOpen(false);
      toast(`${inr(amount)} added to your wallet`, 'ok');
    } catch (e) {
      idem.settle(e);
      if (!isCancelled(e)) toast(errMsg(e), 'bad');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="narrow">
      <PageHeader title="Wallet" back={() => navigate(-1)} />
      <Alert>{error}</Alert>
      {!w ? <Loader /> : (
        <>
          <div className="wallet-card">
            <small>Available balance</small>
            <div className="big-num">{inr(w.balance)}</div>
            <div className="row mt12" style={{ position: 'relative', zIndex: 1 }}>
              <button className="btn-primary" onClick={() => setOpen(true)}><Icon name="plus" size={16} /> Add money</button>
              <small className="grow" style={{ textAlign: 'right' }}>Pay for seats in one tap · 2% cashback</small>
            </div>
          </div>

          <div className="sec"><h2>Transactions</h2></div>
          {w.transactions.length === 0 ? (
            <Empty icon="wallet" title="No transactions yet">Add money, then choose "ReadNest wallet" when you book.</Empty>
          ) : (
            <div className="card" style={{ padding: '4px 16px' }}>
              {w.transactions.map((t) => (
                <div key={t.id} className="tx">
                  <span className={`ico-tile ${TX_ICON[t.type][1]}`}><Icon name={TX_ICON[t.type][0]} size={16} /></span>
                  <div className="grow">
                    <b className="sm">{t.note}</b>
                    <div className="xs mut">{timeAgo(t.createdAt)}{t.bookingCode ? ` · ${t.bookingCode}` : ''}</div>
                  </div>
                  <div style={{ textAlign: 'right' }}>
                    <b className={t.amount > 0 ? 'ok-text' : ''}>{t.amount > 0 ? '+' : '−'}{inr(Math.abs(t.amount))}</b>
                    <div className="xs mut">bal {inr(t.balanceAfter)}</div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </>
      )}

      <Sheet open={open} onClose={() => setOpen(false)} title="Add money">
        <div className="center big-num">{inr(amount)}</div>
        <div className="grid3 mt12">
          {[100, 200, 500, 1000, 2000, 5000].map((a) => (
            <button key={a} className={amount === a ? '' : 'btn-ghost'} onClick={() => setAmount(a)}>{inr(a)}</button>
          ))}
        </div>
        <label className="field mt12"><span>Or type an amount</span>
          <input type="number" min={10} max={10000} value={amount} onChange={(e) => setAmount(Number(e.target.value))} />
        </label>
        {payCfg?.enabled ? (
          <div className="banner"><Icon name="lock" /><div className="sm">Pay securely with UPI, card or net banking through Razorpay{payCfg.testMode ? ' (test mode - use Razorpay test cards/UPI, no real money)' : ''}.</div></div>
        ) : (
          <div className="banner"><Icon name="info" /><div className="sm">Test mode: no real money moves. Add Razorpay keys on the server to take real payments.</div></div>
        )}
        <button className="btn-primary btn-block btn-lg mt16" onClick={add} disabled={busy || amount < 10}>{busy ? 'Adding…' : `Add ${inr(amount)}`}</button>
      </Sheet>
    </div>
  );
}
