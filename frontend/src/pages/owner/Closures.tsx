import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import { Alert, Empty, Loader, PageHeader, toast } from '../../components/ui';
import type { Closure, Library } from '../../types';
import { fdate, todayISO } from '../../utils/format';

/** Owner: days the library is closed. Students can't book those dates. */
export default function Closures() {
  const [lib, setLib] = useState<Library | null | undefined>(undefined);
  const [list, setList] = useState<Closure[]>([]);
  const [date, setDate] = useState(todayISO(1));
  const [reason, setReason] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    ownerApi.libraries().then((ls) => {
      const l = ls[0] ?? null;
      setLib(l);
      if (l) ownerApi.closures(l.id).then(setList);
    }).catch((e) => setError(errMsg(e)));
  }, []);

  if (lib === undefined) return error ? <Alert>{error}</Alert> : <Loader />;
  if (lib === null) return <Empty icon="cal" title="Add your library first"><Link to="/o/libraries" className="btn btn-primary mt12">Set up</Link></Empty>;

  const add = async (e: FormEvent) => {
    e.preventDefault();
    try {
      const c = await ownerApi.addClosure(lib.id, date, reason);
      setList((l) => [...l, c].sort((a, b) => a.date.localeCompare(b.date)));
      setReason('');
      toast(`Closed on ${fdate(c.date)}`, 'ok');
    } catch (x) {
      toast(errMsg(x), 'bad');
    }
  };
  const remove = async (c: Closure) => {
    try {
      await ownerApi.deleteClosure(c.id);
      setList((l) => l.filter((x) => x.id !== c.id));
      toast('Open again', 'ok');
    } catch (x) {
      toast(errMsg(x), 'bad');
    }
  };

  return (
    <div className="narrow">
      <PageHeader title="Closed days" subtitle="Holidays and maintenance. Students can't book these dates." />
      <form className="card" onSubmit={add}>
        <div className="grid2">
          <label className="field"><span>Date</span><input type="date" required min={todayISO()} value={date} onChange={(e) => setDate(e.target.value)} /></label>
          <label className="field"><span>Reason</span><input placeholder="e.g. Diwali" value={reason} onChange={(e) => setReason(e.target.value)} /></label>
        </div>
        <button className="btn-primary btn-block"><Icon name="plus" size={16} /> Close this day</button>
        <p className="hint">Already-booked students on that day are not cancelled automatically — check Bookings first.</p>
      </form>

      <div className="sec"><h2>Upcoming</h2></div>
      {list.length === 0 ? (
        <div className="card mut sm">No closed days. You're open every day.</div>
      ) : (
        <div className="card" style={{ padding: '4px 16px' }}>
          {list.map((c) => (
            <div key={c.id} className="list-row">
              <span className="ico-tile c5"><Icon name="cal" size={16} /></span>
              <div className="grow"><b className="sm">{fdate(c.date)}</b><div className="xs mut">{c.reason}</div></div>
              <button className="btn-ghost btn-sm" onClick={() => remove(c)}>Re-open</button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
