import { useEffect, useState, type FormEvent } from 'react';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import { Alert, Loader, PageHeader, Sheet, Stat, toast } from '../../components/ui';
import type { Earnings as EarningsData } from '../../types';
import { fdate, inr } from '../../utils/format';

/** Owner money: what you collected, ReadNest commission, weekly settlements and bank details. */
export default function Earnings() {
  const [e, setE] = useState<EarningsData | null>(null);
  const [error, setError] = useState('');
  const [bankOpen, setBankOpen] = useState(false);
  const [bank, setBank] = useState({ holderName: '', bankName: '', ifsc: '', accountNumber: '' });
  const [busy, setBusy] = useState(false);

  const load = () => ownerApi.earnings().then(setE).catch((x) => setError(errMsg(x)));
  useEffect(() => {
    load();
  }, []);

  const saveBank = async (ev: FormEvent) => {
    ev.preventDefault();
    setBusy(true);
    try {
      await ownerApi.saveBank(bank);
      toast('Bank account saved', 'ok');
      setBankOpen(false);
      load();
    } catch (x) {
      toast(errMsg(x), 'bad');
    } finally {
      setBusy(false);
    }
  };

  if (!e) return error ? <Alert>{error}</Alert> : <Loader />;

  return (
    <div>
      <PageHeader title="Earnings" subtitle={`ReadNest commission: ${e.commissionPercent}% of each paid booking`} />

      <div className="wallet-card">
        <small>Net earnings (after commission)</small>
        <div className="big-num">{inr(e.netEarnings)}</div>
        <div className="row mt8" style={{ position: 'relative', zIndex: 1 }}>
          <small className="grow">Next payout {fdate(e.nextPayoutDate)}</small>
          <b>{e.nextPayout >= 0 ? inr(e.nextPayout) : `You owe ${inr(-e.nextPayout)}`}</b>
        </div>
      </div>

      <div className="stats4 wide mt12">
        <Stat label="Collected by you" value={inr(e.collectedByYou)} sub="cash + UPI" color="c3" />
        <Stat label="Collected by ReadNest" value={inr(e.collectedByReadNest)} sub="wallet bookings" color="c6" />
        <Stat label="Commission" value={inr(e.commission)} color="c5" />
        <Stat label="Not paid yet" value={inr(e.unpaidAmount)} sub="mark paid at the desk" color="c2" />
      </div>
      {e.refundsDue > 0 && (
        <div className="banner mt12"><Icon name="alert" /><div className="sm">Refunds due to students: <b>{inr(e.refundsDue)}</b>. ReadNest support settles these with you.</div></div>
      )}

      <div className="tip mt16 c6">
        <Icon name="info" />
        <div className="sm">
          <b>How payouts work.</b> Cash and UPI go straight to you. Wallet payments are collected by ReadNest.
          Every Monday we pay you: wallet money − commission on all paid bookings.
        </div>
      </div>

      <div className="sec"><h2>Weekly settlements</h2></div>
      <div className="card" style={{ padding: '6px 14px', overflowX: 'auto' }}>
        <table className="tbl">
          <thead><tr><th>Week</th><th>Bookings</th><th>By you</th><th>By ReadNest</th><th>Commission</th><th>Payout</th><th /></tr></thead>
          <tbody>
            {e.weeks.map((w) => (
              <tr key={w.weekStart}>
                <td>{fdate(w.weekStart).replace(/,.*/, '')} – {fdate(w.weekEnd).replace(/,.*/, '')}</td>
                <td>{w.bookings}</td>
                <td>{inr(w.collectedByYou)}</td>
                <td>{inr(w.collectedByReadNest)}</td>
                <td>−{inr(w.commission)}</td>
                <td><b className={w.payout < 0 ? 'bad-text' : ''}>{inr(w.payout)}</b></td>
                <td><span className={`pill ${w.status === 'SETTLED' ? 'ok' : 'warn'}`}>{w.status === 'SETTLED' ? 'Settled' : 'This week'}</span></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="sec"><h2>Bank account</h2></div>
      <div className="card row">
        <span className="ico-tile c1"><Icon name="card" /></span>
        <div className="grow">
          {e.bank.saved ? (
            <>
              <b>{e.bank.holderName}</b>
              <div className="xs mut">{e.bank.bankName} · {e.bank.accountMasked} · {e.bank.ifsc}</div>
            </>
          ) : (
            <><b>No bank account yet</b><div className="xs mut">Add one so we can send your weekly payouts</div></>
          )}
        </div>
        <button className="btn-sm" onClick={() => setBankOpen(true)}>{e.bank.saved ? 'Change' : 'Add'}</button>
      </div>

      <Sheet open={bankOpen} onClose={() => setBankOpen(false)} title="Bank details">
        <form onSubmit={saveBank}>
          <label className="field"><span>Account holder name</span><input required value={bank.holderName} onChange={(x) => setBank({ ...bank, holderName: x.target.value })} /></label>
          <label className="field"><span>Bank name</span><input placeholder="e.g. State Bank of India" value={bank.bankName} onChange={(x) => setBank({ ...bank, bankName: x.target.value })} /></label>
          <div className="grid2">
            <label className="field"><span>Account number</span><input required inputMode="numeric" value={bank.accountNumber} onChange={(x) => setBank({ ...bank, accountNumber: x.target.value.replace(/\D/g, '') })} /></label>
            <label className="field"><span>IFSC</span><input required placeholder="SBIN0001234" value={bank.ifsc} onChange={(x) => setBank({ ...bank, ifsc: x.target.value.toUpperCase() })} /></label>
          </div>
          <p className="hint">We only keep the last 4 digits of your account number.</p>
          <button className="btn-primary btn-block mt12" disabled={busy}>{busy ? 'Saving…' : 'Save bank account'}</button>
        </form>
      </Sheet>
    </div>
  );
}
