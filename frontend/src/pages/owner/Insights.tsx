import { useEffect, useState } from 'react';
import { errMsg } from '../../api/client';
import { ownerApi } from '../../api/owner';
import Icon from '../../components/Icon';
import { Alert, Bars, HBars, Loader, PageHeader, RatingBadge, Ring, Stat } from '../../components/ui';
import type { Insights as InsightsData } from '../../types';
import { inr } from '../../utils/format';

/** Owner insights: last 14 days, busiest slots, plans, zone occupancy and tips. */
export default function Insights() {
  const [d, setD] = useState<InsightsData | null>(null);
  const [error, setError] = useState('');
  const [metric, setMetric] = useState<'bookings' | 'revenue'>('bookings');

  useEffect(() => {
    ownerApi.insights().then(setD).catch((e) => setError(errMsg(e)));
  }, []);

  if (!d) return error ? <Alert>{error}</Alert> : <Loader />;
  const total = d.daily.reduce((s, x) => s + x.revenue, 0);

  return (
    <div>
      <PageHeader title="Insights" subtitle="Last 14 days of your library" />

      <div className="stats4 wide">
        <Stat label="Revenue (14 days)" value={inr(total)} color="c3" />
        <Stat label="Students" value={d.uniqueStudents} sub={`${d.repeatStudents} came back`} color="c1" />
        <Stat label="Show-up rate" value={`${d.checkInRate}%`} color="c2" />
        <Stat label="Cancelled" value={`${d.cancelRate}%`} color="c5" />
      </div>

      <div className="card mt16">
        <div className="row">
          <b className="grow">Daily {metric}</b>
          <div className="seg" style={{ width: 200 }}>
            <button className={metric === 'bookings' ? 'on' : ''} onClick={() => setMetric('bookings')}>Bookings</button>
            <button className={metric === 'revenue' ? 'on' : ''} onClick={() => setMetric('revenue')}>Revenue</button>
          </div>
        </div>
        <Bars alt={metric === 'revenue'} data={d.daily.map((x) => ({
          label: String(Number(x.date.slice(8))),
          value: metric === 'bookings' ? x.bookings : x.revenue,
          title: `${x.date}: ${x.bookings} bookings, ${inr(x.revenue)}`,
        }))} />
      </div>

      <div className="two mt16">
        <div className="card"><b>Busiest slots</b><HBars data={d.bySlot} /></div>
        <div className="card"><b>Plans students buy</b><HBars data={d.byPlan} /></div>
      </div>

      <div className="sec"><h2>Zones today</h2></div>
      <div className="grid4" style={{ gridTemplateColumns: 'repeat(auto-fill, minmax(150px, 1fr))' }}>
        {d.zones.map((z) => (
          <div key={z.zone} className="card center">
            <Ring percent={z.percent} size={80} color="var(--ac2)" />
            <b className="sm" style={{ display: 'block', marginTop: 8 }}>{z.zone}</b>
            <span className="xs mut">{z.bookedToday}/{z.seats} seats booked</span>
          </div>
        ))}
      </div>

      <div className="sec"><Icon name="cpu" size={18} /><h2 className="grow">Tips for you</h2><RatingBadge rating={d.rating} count={d.reviewCount} /></div>
      <div className="stack">
        {d.tips.map((t) => (
          <div key={t} className="tip c2"><Icon name="zap" /><div className="sm">{t}</div></div>
        ))}
      </div>
    </div>
  );
}
