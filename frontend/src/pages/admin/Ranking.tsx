import { useEffect, useState } from 'react';
import { adminApi } from '../../api/admin';
import { errMsg } from '../../api/client';
import Icon from '../../components/Icon';
import { Alert, Loader, PageHeader, RatingBadge, toast } from '../../components/ui';
import type { RankRow } from '../../types';

/** Admin: library ranking with boost (shown higher in "Recommended") and per-library commission. */
export default function Ranking() {
  const [rows, setRows] = useState<RankRow[] | null>(null);
  const [error, setError] = useState('');

  const load = () => adminApi.ranking().then(setRows).catch((e) => setError(errMsg(e)));
  useEffect(() => {
    load();
  }, []);

  const boost = async (r: RankRow, d: number) => {
    try {
      await adminApi.setBoost(r.libraryId, Math.max(0, Math.min(3, r.boost + d)));
      load();
    } catch (e) {
      toast(errMsg(e), 'bad');
    }
  };
  const commission = async (r: RankRow) => {
    const v = window.prompt(`Commission % for ${r.name} (empty = platform default)`, String(r.commissionPercent));
    if (v === null) return;
    try {
      await adminApi.setCommission(r.libraryId, v.trim() === '' ? null : Number(v));
      toast('Commission updated', 'ok');
      load();
    } catch (e) {
      toast(errMsg(e), 'bad');
    }
  };

  if (!rows) return error ? <Alert>{error}</Alert> : <Loader />;
  return (
    <div>
      <PageHeader title="Top libraries" subtitle="Score = rating 40% + bookings 30% + show-up rate 20% + boost" />
      <div className="stack">
        {rows.map((r, i) => (
          <div key={r.libraryId} className="card row" style={{ alignItems: 'center' }}>
            <div className="big-num" style={{ width: 36, fontSize: 22, color: i < 3 ? 'var(--ac)' : 'var(--mut)' }}>#{i + 1}</div>
            <div className="grow">
              <b>{r.name}</b>
              <div className="row xs mut" style={{ gap: 8, flexWrap: 'wrap' }}>
                <span>{r.city}</span>
                <RatingBadge rating={r.rating} count={r.reviews} />
                <span>{r.bookings30} bookings / 30d</span>
                <span>{r.checkInRate}% show-up</span>
                <button className="pill" onClick={() => commission(r)} style={{ border: 0, cursor: 'pointer' }}>{r.commissionPercent}% fee ✎</button>
              </div>
            </div>
            <div className="center">
              <b style={{ fontSize: 18 }}>{r.score}</b>
              <div className="counter mt8">
                <button onClick={() => boost(r, -1)} disabled={r.boost === 0} aria-label="Less boost"><Icon name="minus" size={16} /></button>
                <b title="Boost">{r.boost}</b>
                <button onClick={() => boost(r, 1)} disabled={r.boost === 3} aria-label="More boost"><Icon name="plus" size={16} /></button>
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
