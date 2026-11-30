import { useEffect, useState } from 'react';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import ReviewList from '../../components/ReviewList';
import { Alert, Loader, PageHeader, Stars } from '../../components/ui';
import type { Review } from '../../types';

/** Librarian: what students say, with a reply box. Reviews are stored in MongoDB. */
export default function OwnerReviews() {
  const [list, setList] = useState<Review[] | null>(null);
  const [filter, setFilter] = useState<'all' | 'unreplied' | 'low'>('all');
  const [error, setError] = useState('');

  useEffect(() => {
    ownerApi.reviews().then(setList).catch((e) => setError(errMsg(e)));
  }, []);

  const reply = async (r: Review, text: string) => {
    try {
      const updated = await ownerApi.reply(r.id, text);
      setList((l) => (l ?? []).map((x) => (x.id === updated.id ? updated : x)));
    } catch (e) {
      setError(errMsg(e));
    }
  };

  if (!list) return error ? <Alert>{error}</Alert> : <Loader />;

  const avg = list.length ? list.reduce((s, r) => s + r.rating, 0) / list.length : 0;
  const counts = [5, 4, 3, 2, 1].map((n) => list.filter((r) => r.rating === n).length);
  const shown = list.filter((r) => (filter === 'unreplied' ? !r.reply : filter === 'low' ? r.rating <= 3 : true));

  return (
    <div>
      <PageHeader title="Reviews" subtitle="Only students who checked in can review. Replying builds trust." />
      <Alert>{error}</Alert>

      <div className="card row" style={{ gap: 20, alignItems: 'center' }}>
        <div className="center">
          <div style={{ fontSize: 40, fontWeight: 600 }}>{list.length ? avg.toFixed(1) : '–'}</div>
          <Stars value={avg} size={14} />
          <div className="xs mut">{list.length} reviews</div>
        </div>
        <div className="grow">
          {counts.map((c, i) => (
            <div key={i} className="row xs" style={{ gap: 6 }}>
              <span style={{ width: 20 }}>{5 - i}★</span>
              <div className="bar grow"><div style={{ width: `${list.length ? (c * 100) / list.length : 0}%` }} /></div>
              <span className="mut" style={{ width: 20, textAlign: 'right' }}>{c}</span>
            </div>
          ))}
        </div>
      </div>

      <div className="chips mt12">
        <button className={`chip ${filter === 'all' ? 'on' : ''}`} onClick={() => setFilter('all')}>All</button>
        <button className={`chip ${filter === 'unreplied' ? 'on' : ''}`} onClick={() => setFilter('unreplied')}>
          Needs reply ({list.filter((r) => !r.reply).length})
        </button>
        <button className={`chip ${filter === 'low' ? 'on' : ''}`} onClick={() => setFilter('low')}>3★ and below</button>
      </div>

      <div className="mt12">
        <ReviewList reviews={shown} onReply={reply} />
      </div>
    </div>
  );
}
