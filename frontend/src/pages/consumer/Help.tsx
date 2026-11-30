import { useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { supportApi } from '../../api/support';
import { Alert, Loader, PageHeader } from '../../components/ui';
import type { Ticket, TicketCategory } from '../../types';
import { timeAgo } from '../../utils/format';

const FAQ: { q: string; a: string }[] = [
  { q: 'How do I check in?', a: 'Show the QR on your ticket at the desk, or tap "Check in" on the ticket when you are inside the library (we check you are within 300 m).' },
  { q: 'How do refunds work?', a: 'If you already paid: cancel 6+ hours before your slot for a 100% refund, 2–6 hours for 50%. Week and month passes that already started refund the unused days. Unpaid bookings cost nothing to cancel.' },
  { q: 'What is a week / month pass?', a: 'The same seat and time slot every day for 7 or 30 days, at a discount set by the library. You check in each day.' },
  { q: 'How do I pay?', a: 'Pay at the library desk, or scan the library\'s UPI QR on your ticket and write your booking code in the note. The library marks it paid.' },
  { q: 'Where do coupon codes come from?', a: 'Libraries publish them on their page under "Offers". Type the code on the booking screen to see the new price before you confirm.' },
  { q: 'Can I review a library?', a: 'Yes, after you check in. Open the ticket and rate your visit. Only real visitors can review.' },
];

const CATEGORIES: { key: TicketCategory; label: string }[] = [
  { key: 'BOOKING', label: 'Booking' },
  { key: 'PAYMENT', label: 'Payment' },
  { key: 'REFUND', label: 'Refund' },
  { key: 'LIBRARY', label: 'Library issue' },
  { key: 'APP', label: 'App problem' },
  { key: 'OTHER', label: 'Other' },
];

const STATUS_PILL: Record<string, [string, string]> = {
  OPEN: ['warn', 'Open'],
  IN_PROGRESS: ['blue', 'In progress'],
  RESOLVED: ['ok', 'Resolved'],
};

/** Help centre: FAQ + support tickets (stored in MongoDB, answered by admins). */
export default function Help() {
  const [params] = useSearchParams();
  const bookingFromTicket = params.get('booking') ?? '';
  const [open, setOpen] = useState<number | null>(null);
  const [tickets, setTickets] = useState<Ticket[] | null>(null);
  const [showForm, setShowForm] = useState(Boolean(bookingFromTicket));
  const [form, setForm] = useState({ category: 'BOOKING' as TicketCategory, subject: '', text: '', bookingCode: bookingFromTicket });
  const [openTicket, setOpenTicket] = useState<string | null>(null);
  const [followUp, setFollowUp] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    supportApi.mine().then(setTickets).catch((e) => setError(errMsg(e)));
  }, []);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const t = await supportApi.create({ ...form, bookingCode: form.bookingCode.trim() || undefined });
      setTickets((l) => [t, ...(l ?? [])]);
      setShowForm(false);
      setOpenTicket(t.id);
      setForm({ category: 'BOOKING', subject: '', text: '', bookingCode: '' });
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  };

  const sendFollowUp = async (id: string) => {
    if (!followUp.trim()) return;
    try {
      const t = await supportApi.followUp(id, followUp.trim());
      setTickets((l) => (l ?? []).map((x) => (x.id === t.id ? t : x)));
      setFollowUp('');
    } catch (e) {
      setError(errMsg(e));
    }
  };

  return (
    <div>
      <PageHeader title="Help centre" subtitle="Quick answers, or talk to the ReadNest team" />

      <h2 className="section-title">Frequently asked</h2>
      <div className="card" style={{ padding: '4px 16px' }}>
        {FAQ.map((f, i) => (
          <div key={f.q} className="faq">
            <button className="faq-q" onClick={() => setOpen(open === i ? null : i)}>
              <span className="grow">{f.q}</span>
              <span>{open === i ? '−' : '+'}</span>
            </button>
            {open === i && <p className="sm mut faq-a">{f.a}</p>}
          </div>
        ))}
      </div>

      <h2 className="section-title">
        <span className="grow">My tickets</span>
        {!showForm && <button className="btn-primary btn-sm" onClick={() => setShowForm(true)}>+ New ticket</button>}
      </h2>
      <Alert>{error}</Alert>

      {showForm && (
        <form className="card" onSubmit={submit} style={{ marginBottom: 12 }}>
          <div className="chips">
            {CATEGORIES.map((c) => (
              <button type="button" key={c.key} className={`chip ${form.category === c.key ? 'on' : ''}`} onClick={() => setForm({ ...form, category: c.key })}>
                {c.label}
              </button>
            ))}
          </div>
          <label className="field mt8"><span>Subject</span><input required maxLength={120} value={form.subject} onChange={(e) => setForm({ ...form, subject: e.target.value })} /></label>
          <label className="field"><span>Booking code (optional)</span><input placeholder="RN…" value={form.bookingCode} onChange={(e) => setForm({ ...form, bookingCode: e.target.value.toUpperCase() })} /></label>
          <label className="field"><span>What happened?</span><textarea required rows={4} maxLength={2000} value={form.text} onChange={(e) => setForm({ ...form, text: e.target.value })} /></label>
          <div className="row">
            <button type="button" className="btn-ghost grow" onClick={() => setShowForm(false)}>Cancel</button>
            <button className="btn-primary grow" disabled={busy}>{busy ? 'Sending…' : 'Send'}</button>
          </div>
        </form>
      )}

      {!tickets ? (
        <Loader />
      ) : tickets.length === 0 ? (
        <div className="card mut sm">No tickets. If something goes wrong with a booking, raise one here.</div>
      ) : (
        <div className="stack">
          {tickets.map((t) => {
            const [cls, label] = STATUS_PILL[t.status] ?? ['', t.status];
            const expanded = openTicket === t.id;
            return (
              <div key={t.id} className="card">
                <button className="row faq-q" onClick={() => setOpenTicket(expanded ? null : t.id)}>
                  <div className="grow" style={{ textAlign: 'left' }}>
                    <b className="sm">{t.subject}</b>
                    <div className="xs mut">
                      {t.category.toLowerCase()}{t.bookingCode ? ` · ${t.bookingCode}` : ''} · {timeAgo(t.updatedAt)}
                    </div>
                  </div>
                  <span className={`pill ${cls}`}>{label}</span>
                </button>
                {expanded && <Thread t={t} followUp={followUp} setFollowUp={setFollowUp} onSend={() => sendFollowUp(t.id)} />}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

function Thread({ t, followUp, setFollowUp, onSend }: { t: Ticket; followUp: string; setFollowUp: (s: string) => void; onSend: () => void }) {
  return (
    <div className="mt12">
      {t.messages.map((m, i) => (
        <div key={i} className={`bubble ${m.from === 'ADMIN' ? 'them' : 'me'}`}>
          <div className="xs mut">{m.name} · {timeAgo(m.at)}</div>
          <div className="sm">{m.text}</div>
        </div>
      ))}
      <div className="row mt8" style={{ gap: 8 }}>
        <input className="grow" placeholder={t.status === 'RESOLVED' ? 'Still a problem? Reply to reopen' : 'Add a message'} value={followUp} onChange={(e) => setFollowUp(e.target.value)} />
        <button className="btn-primary btn-sm" onClick={onSend} disabled={!followUp.trim()}>Send</button>
      </div>
    </div>
  );
}
