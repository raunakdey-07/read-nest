import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, Sheet, toast } from '../../components/ui';
import type { RiskAlert } from '../../types';

/** Admin fraud / risk alerts. Rules run on live data every time this page opens. */
export default function Risk() {
  const navigate = useNavigate();
  const [list, setList] = useState<RiskAlert[] | null>(null);
  const [error, setError] = useState('');
  const [acting, setActing] = useState<RiskAlert | null>(null);
  const [note, setNote] = useState('');
  const [showDone, setShowDone] = useState(false);

  const load = () => adminApi.alerts().then(setList).catch((e) => setError(errMsg(e)));
  useEffect(() => {
    load();
  }, []);

  const act = async () => {
    if (!acting) return;
    try {
      await adminApi.actionAlert(acting.key, note);
      setActing(null);
      setNote('');
      toast('Marked as handled', 'ok');
      load();
    } catch (e) {
      toast(errMsg(e), 'bad');
    }
  };

  if (!list) return error ? <Alert>{error}</Alert> : <Loader />;
  const open = list.filter((a) => !a.actioned);
  const done = list.filter((a) => a.actioned);

  return (
    <div>
      <PageHeader title="Risk & fraud" subtitle="Cancellations, no-shows, seat hoarding, unpaid visits and low ratings — last 30 days" />
      <div className="tip c6">
        <Icon name="cpu" />
        <div className="sm">Rules: 3+ cancellations · 2+ no-shows · 3+ seats on one day · 3+ completed visits never marked paid · 40%+ cancellation rate · rating ≤ 2.5</div>
      </div>

      <div className="sec"><h2 className="grow">Open alerts</h2><span className="pill bad">{open.length}</span></div>
      {open.length === 0 ? <Empty icon="shield" title="All clear">No suspicious activity right now.</Empty> : (
        <div className="stack">
          {open.map((a) => (
            <div key={a.key} className="card">
              <div className="row" style={{ alignItems: 'flex-start' }}>
                <span className={`ico-tile ${a.severity === 'HIGH' ? 'c5' : 'c2'}`}><Icon name={a.type === 'Library' ? 'home' : 'user'} size={18} /></span>
                <div className="grow">
                  <div className="row" style={{ gap: 6 }}>
                    <span className={`pill ${a.severity === 'HIGH' ? 'bad' : 'warn'}`}>{a.severity === 'HIGH' ? 'High' : 'Medium'}</span>
                    <span className="pill">{a.type}</span>
                  </div>
                  <b className="mt8" style={{ display: 'block' }}>{a.title}</b>
                  <p className="sm mut">{a.detail}</p>
                </div>
              </div>
              <div className="row mt12" style={{ justifyContent: 'flex-end' }}>
                <button className="btn-ghost btn-sm" onClick={() => navigate(a.link)}>Open</button>
                <button className="btn-sm" onClick={() => setActing(a)}>Mark handled</button>
              </div>
            </div>
          ))}
        </div>
      )}

      {done.length > 0 && (
        <>
          <button className="btn-ghost btn-sm mt16" onClick={() => setShowDone(!showDone)}>{showDone ? 'Hide' : 'Show'} handled ({done.length})</button>
          {showDone && (
            <div className="card mt12" style={{ padding: '4px 16px' }}>
              {done.map((a) => (
                <div key={a.key} className="list-row">
                  <Icon name="check" className="ok-text" />
                  <div className="grow"><b className="sm">{a.title}</b><div className="xs mut">{a.actionNote}</div></div>
                </div>
              ))}
            </div>
          )}
        </>
      )}

      <Sheet open={acting != null} onClose={() => setActing(null)} title="Mark as handled">
        <p className="sm mut">{acting?.title}</p>
        <textarea className="mt12" rows={3} placeholder="What did you do? e.g. Called the owner, warned the student" value={note} onChange={(e) => setNote(e.target.value)} />
        <button className="btn-primary btn-block mt12" onClick={act}>Save</button>
      </Sheet>
    </div>
  );
}
