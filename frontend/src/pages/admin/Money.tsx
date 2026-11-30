import { useEffect, useState } from 'react';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, StatusPill, toast } from '../../components/ui';
import type { PlatformSettings, TxRow } from '../../types';
import { fdate, inr, timeAgo } from '../../utils/format';

const MODE: Record<string, string> = { PAY_AT_LIBRARY: 'Desk', UPI_QR: 'UPI', WALLET: 'Wallet' };

/** Admin money: platform commission + cashback, refunds to pay, and every transaction. */
export default function Money() {
  const [tab, setTab] = useState<'refunds' | 'transactions' | 'settings'>('refunds');
  const [settings, setSettings] = useState<PlatformSettings | null>(null);
  const [refunds, setRefunds] = useState<TxRow[] | null>(null);
  const [tx, setTx] = useState<TxRow[] | null>(null);
  const [q, setQ] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    adminApi.settings().then(setSettings).catch((e) => setError(errMsg(e)));
    adminApi.refunds().then(setRefunds).catch(() => setRefunds([]));
    adminApi.transactions().then(setTx).catch(() => setTx([]));
  }, []);

  const saveSettings = async () => {
    if (!settings) return;
    try {
      setSettings(await adminApi.saveSettings(settings));
      toast('Settings saved - new bookings use them', 'ok');
    } catch (e) {
      toast(errMsg(e), 'bad');
    }
  };
  const refunded = async (r: TxRow) => {
    try {
      await adminApi.markRefunded(r.bookingId);
      setRefunds((l) => (l ?? []).filter((x) => x.bookingId !== r.bookingId));
      toast(`Refund of ${inr(r.refundAmount ?? 0)} marked as sent`, 'ok');
    } catch (e) {
      toast(errMsg(e), 'bad');
    }
  };

  const ql = q.toLowerCase();
  const shown = (tx ?? []).filter((t) => !ql || [t.code, t.libraryName, t.studentName].some((v) => v.toLowerCase().includes(ql)));
  const paidTotal = (tx ?? []).filter((t) => t.paid && t.status !== 'CANCELLED').reduce((s, t) => s + t.amount, 0);
  const commissionTotal = (tx ?? []).filter((t) => t.paid && t.status !== 'CANCELLED').reduce((s, t) => s + t.commission, 0);

  return (
    <div>
      <PageHeader title="Payments" subtitle={`${inr(paidTotal)} paid · ${inr(commissionTotal)} commission (latest 300 bookings)`} />
      <Alert>{error}</Alert>
      <div className="seg">
        <button className={tab === 'refunds' ? 'on' : ''} onClick={() => setTab('refunds')}>Refunds{refunds?.length ? ` · ${refunds.length}` : ''}</button>
        <button className={tab === 'transactions' ? 'on' : ''} onClick={() => setTab('transactions')}>Transactions</button>
        <button className={tab === 'settings' ? 'on' : ''} onClick={() => setTab('settings')}>Commission</button>
      </div>

      <div className="mt16">
        {tab === 'refunds' && (!refunds ? <Loader /> : refunds.length === 0 ? (
          <Empty icon="check" title="No refunds waiting">Wallet refunds are paid back automatically. Desk/UPI refunds appear here.</Empty>
        ) : (
          <div className="stack">
            {refunds.map((r) => (
              <div key={r.bookingId} className="card row">
                <span className="ico-tile c5"><Icon name="refresh" size={18} /></span>
                <div className="grow">
                  <b>{inr(r.refundAmount ?? 0)} to {r.studentName}</b>
                  <div className="xs mut">{r.code} · {r.libraryName} · paid {MODE[r.paymentMode] ?? r.paymentMode} · {fdate(r.date)}</div>
                </div>
                <button className="btn-primary btn-sm" onClick={() => refunded(r)}>Mark sent</button>
              </div>
            ))}
          </div>
        ))}

        {tab === 'transactions' && (!tx ? <Loader /> : (
          <>
            <div className="search" style={{ marginBottom: 12 }}>
              <Icon name="search" />
              <input placeholder="Search code, library or student" value={q} onChange={(e) => setQ(e.target.value)} />
            </div>
            <div className="card" style={{ padding: '6px 14px', overflowX: 'auto' }}>
              <table className="tbl">
                <thead><tr><th>Code</th><th>Library</th><th>Student</th><th>Amount</th><th>Fee</th><th>Pay</th><th>Status</th><th>When</th></tr></thead>
                <tbody>
                  {shown.map((t) => (
                    <tr key={t.bookingId}>
                      <td><b>{t.code}</b></td>
                      <td>{t.libraryName}</td>
                      <td>{t.studentName}</td>
                      <td>{inr(t.amount)}{t.days > 1 ? ` · ${t.days}d` : ''}</td>
                      <td>{inr(t.commission)}</td>
                      <td>{MODE[t.paymentMode] ?? t.paymentMode} {t.paid ? '✓' : ''}</td>
                      <td><StatusPill status={t.status} /></td>
                      <td className="mut">{timeAgo(t.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {shown.length === 0 && <p className="sm mut center" style={{ padding: 16 }}>No transactions</p>}
            </div>
          </>
        ))}

        {tab === 'settings' && (!settings ? <Loader /> : (
          <div className="card narrow">
            <h2>Platform commission</h2>
            <p className="sm mut mt8">Taken from every paid booking. You can override it per library in Ranking.</p>
            <div className="rng mt16">
              <input type="range" min={0} max={40} value={settings.commissionPercent} onChange={(e) => setSettings({ ...settings, commissionPercent: Number(e.target.value) })} />
              <b style={{ width: 50, textAlign: 'right' }}>{settings.commissionPercent}%</b>
            </div>
            <div className="hr" />
            <h2>Wallet cashback</h2>
            <p className="sm mut mt8">Given back to students who pay with the ReadNest wallet.</p>
            <div className="rng mt16">
              <input type="range" min={0} max={10} value={settings.walletCashbackPercent} onChange={(e) => setSettings({ ...settings, walletCashbackPercent: Number(e.target.value) })} />
              <b style={{ width: 50, textAlign: 'right' }}>{settings.walletCashbackPercent}%</b>
            </div>
            <button className="btn-primary btn-block mt16" onClick={saveSettings}>Save</button>
          </div>
        ))}
      </div>
    </div>
  );
}
