import { useEffect, useState } from 'react';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import { Alert, Empty, Loader, PageHeader } from '../../components/ui';
import type { Ticket, TicketStatus } from '../../types';
import { timeAgo } from '../../utils/format';

const TABS: { key: TicketStatus | ''; label: string }[] = [
  { key: 'OPEN', label: 'Open' },
  { key: 'IN_PROGRESS', label: 'In progress' },
  { key: 'RESOLVED', label: 'Resolved' },
  { key: '', label: 'All' },
];

/** Admin: complaint / support queue from students (MongoDB "complaints"). */
export default function Support() {
  const [status, setStatus] = useState<TicketStatus | ''>('OPEN');
  const [list, setList] = useState<Ticket[] | null>(null);
  const [selected, setSelected] = useState<string | null>(null);
  const [reply, setReply] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setList(null);
    adminApi.tickets(status || undefined).then(setList).catch((e) => setError(errMsg(e)));
  }, [status]);

  const send = async (t: Ticket, newStatus?: TicketStatus) => {
    setBusy(true);
    setError('');
    try {
      const updated = await adminApi.replyTicket(t.id, reply.trim(), newStatus);
      setReply('');
      setList((l) => (l ?? []).map((x) => (x.id === updated.id ? updated : x)).filter((x) => !status || x.status === status));
      if (status && updated.status !== status) setSelected(null);
    } catch (e) {
      setError(errMsg(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <PageHeader title="Support" subtitle="Student tickets and complaints" />
      <div className="tabs">
        {TABS.map((t) => (
          <button key={t.label} className={status === t.key ? 'on' : ''} onClick={() => setStatus(t.key)}>{t.label}</button>
        ))}
      </div>
      <div className="mt12">
        <Alert>{error}</Alert>
        {!list ? (
          <Loader />
        ) : list.length === 0 ? (
          <Empty icon="check" title="Nothing here" />
        ) : (
          <div className="stack">
            {list.map((t) => {
              const open = selected === t.id;
              return (
                <div key={t.id} className="card">
                  <button className="row faq-q" onClick={() => setSelected(open ? null : t.id)}>
                    <div className="grow" style={{ textAlign: 'left' }}>
                      <b className="sm">{t.subject}</b>
                      <div className="xs mut">
                        {t.consumerName}{t.consumerEmail ? ` <${t.consumerEmail}>` : ''} · {t.category.toLowerCase()}
                        {t.bookingCode ? ` · ${t.bookingCode}` : ''}{t.libraryName ? ` · ${t.libraryName}` : ''} · {timeAgo(t.updatedAt)}
                      </div>
                    </div>
                    <span className={`pill ${t.status === 'RESOLVED' ? 'ok' : t.status === 'OPEN' ? 'warn' : 'blue'}`}>{t.status.replace('_', ' ').toLowerCase()}</span>
                  </button>
                  {open && (
                    <div className="mt12">
                      {t.messages.map((m, i) => (
                        <div key={i} className={`bubble ${m.from === 'ADMIN' ? 'me' : 'them'}`}>
                          <div className="xs mut">{m.name} · {timeAgo(m.at)}</div>
                          <div className="sm">{m.text}</div>
                        </div>
                      ))}
                      <textarea className="mt8" rows={3} placeholder="Reply to the student…" value={reply} onChange={(e) => setReply(e.target.value)} />
                      <div className="row mt8" style={{ gap: 8 }}>
                        <button className="btn-ghost grow" disabled={busy || !reply.trim()} onClick={() => send(t)}>Reply</button>
                        <button className="btn-primary grow" disabled={busy} onClick={() => send(t, 'RESOLVED')}>
                          {reply.trim() ? 'Reply & resolve' : 'Mark resolved'}
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
