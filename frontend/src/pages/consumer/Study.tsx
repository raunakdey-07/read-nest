import { useCallback, useEffect, useState } from 'react';
import { errMsg } from '../../api/client';
import { studentApi } from '../../api/student';
import Icon from '../../components/Icon';
import { Alert, Bars, Loader, PageHeader, Ring, Sheet, Stat, toast } from '../../components/ui';
import type { Study as StudyData } from '../../types';
import { timeAgo } from '../../utils/format';

/** Timer state is kept in localStorage, so it keeps running if you switch pages. */
interface TimerState { total: number; endsAt: number | null; left: number; label: string }
const KEY = 'rn_timer';
const PRESETS = [25, 50, 90];
const loadTimer = (): TimerState => {
  try {
    const t = JSON.parse(localStorage.getItem(KEY) ?? 'null');
    if (t && typeof t.total === 'number') return t;
  } catch {
    /* ignore */
  }
  return { total: 25 * 60, endsAt: null, left: 25 * 60, label: '' };
};
const saveTimer = (t: TimerState) => {
  try {
    localStorage.setItem(KEY, JSON.stringify(t));
  } catch {
    /* ignore */
  }
};
const hm = (min: number) => (min >= 60 ? `${Math.floor(min / 60)}h ${min % 60 ? `${min % 60}m` : ''}`.trim() : `${min}m`);

/** Study: focus timer, daily goal, streak, weekly chart and achievements (stored in MongoDB). */
export default function Study() {
  const [data, setData] = useState<StudyData | null>(null);
  const [error, setError] = useState('');
  const [timer, setTimer] = useState<TimerState>(loadTimer);
  const [now, setNow] = useState(Date.now());
  const [goalOpen, setGoalOpen] = useState(false);
  const [goal, setGoal] = useState(120);

  useEffect(() => {
    studentApi.study().then((d) => {
      setData(d);
      setGoal(d.goalMinutes);
    }).catch((e) => setError(errMsg(e)));
  }, []);

  const running = timer.endsAt != null;
  const left = running ? Math.max(0, Math.round((timer.endsAt! - now) / 1000)) : timer.left;

  const update = useCallback((t: TimerState) => {
    setTimer(t);
    saveTimer(t);
  }, []);

  const log = useCallback(async (minutes: number, label: string) => {
    if (minutes < 1) return;
    try {
      setData(await studentApi.logSession(minutes, label || 'Focus'));
      toast(`Logged ${hm(minutes)} of focus`, 'ok');
    } catch (e) {
      setError(errMsg(e));
    }
  }, []);

  // tick every second while running; when it reaches 0, log the session
  useEffect(() => {
    if (!running) return;
    const h = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(h);
  }, [running]);
  useEffect(() => {
    if (running && left === 0) {
      const mins = Math.round(timer.total / 60);
      update({ ...timer, endsAt: null, left: timer.total });
      log(mins, timer.label);
      try {
        navigator.vibrate?.([200, 100, 200]);
      } catch {
        /* ignore */
      }
    }
  }, [running, left, timer, update, log]);

  const start = () => update({ ...timer, endsAt: Date.now() + left * 1000 });
  const pause = () => update({ ...timer, endsAt: null, left });
  const reset = () => update({ ...timer, endsAt: null, left: timer.total });
  const preset = (m: number) => update({ ...timer, total: m * 60, left: m * 60, endsAt: null });
  const finishEarly = () => {
    const mins = Math.floor((timer.total - left) / 60);
    update({ ...timer, endsAt: null, left: timer.total });
    if (mins >= 1) log(mins, timer.label);
    else toast('Study at least a minute to log it', 'bad');
  };
  const saveGoal = async () => {
    try {
      setData(await studentApi.setGoal(goal));
      setGoalOpen(false);
      toast('Daily goal updated', 'ok');
    } catch (e) {
      setError(errMsg(e));
    }
  };

  const mm = String(Math.floor(left / 60)).padStart(2, '0');
  const ss = String(left % 60).padStart(2, '0');
  const pct = ((timer.total - left) / timer.total) * 100;
  const R = 100;
  const C = 2 * Math.PI * R;

  return (
    <div>
      <PageHeader title={<>Study <em>mode</em></>} subtitle="Focus, keep your streak, unlock achievements" />
      <Alert>{error}</Alert>

      <div className="two">
        <div className="card">
          <div className="seg">
            {PRESETS.map((m) => (
              <button key={m} className={timer.total === m * 60 ? 'on' : ''} onClick={() => preset(m)} disabled={running}>{m} min</button>
            ))}
          </div>
          <div className="timer-ring">
            <svg width="220" height="220" viewBox="0 0 220 220">
              <circle cx="110" cy="110" r={R} fill="none" stroke="var(--gbtn)" strokeWidth="12" />
              <circle cx="110" cy="110" r={R} fill="none" stroke="var(--ac)" strokeWidth="12" strokeLinecap="round"
                strokeDasharray={C} strokeDashoffset={C * (1 - pct / 100)} style={{ transition: 'stroke-dashoffset 1s linear' }} />
            </svg>
            <div className="center">
              <div className="timer">{mm}:{ss}</div>
              <div className="xs mut">{running ? 'Stay focused…' : left < timer.total ? 'Paused' : 'Ready'}</div>
            </div>
          </div>
          <input placeholder="What are you studying? e.g. Physics" value={timer.label} onChange={(e) => update({ ...timer, label: e.target.value })} />
          <div className="row mt12">
            {running ? (
              <button className="btn-ghost grow" onClick={pause}><Icon name="pause" size={16} /> Pause</button>
            ) : (
              <button className="btn-primary grow btn-lg" onClick={start}><Icon name="play" size={16} /> {left < timer.total ? 'Resume' : 'Start focus'}</button>
            )}
            {left < timer.total && <button className="btn-ghost" onClick={finishEarly}>Finish & log</button>}
            {left < timer.total && !running && <button className="icon-btn flat" onClick={reset} aria-label="Reset"><Icon name="refresh" /></button>}
          </div>
          <p className="hint">Phones down, timer up. When it ends the session is saved to your study log.</p>
        </div>

        <div>
          {!data ? <Loader /> : (
            <>
              <div className="card row" style={{ gap: 18 }}>
                <Ring percent={(data.todayMinutes / data.goalMinutes) * 100} size={104}>{hm(data.todayMinutes)}</Ring>
                <div className="grow">
                  <b>Daily goal</b>
                  <p className="sm mut">{hm(data.todayMinutes)} of {hm(data.goalMinutes)} today</p>
                  <button className="btn-ghost btn-sm mt8" onClick={() => setGoalOpen(true)}><Icon name="edit" size={14} /> Change goal</button>
                </div>
              </div>
              <div className="stats4 mt12">
                <Stat label="Streak" value={`${data.streakDays} 🔥`} color="c5" />
                <Stat label="Total focus" value={hm(data.totalMinutes)} color="c3" />
              </div>
              <div className="card mt12">
                <b>This week</b>
                <Bars data={data.week.map((d) => ({
                  label: new Date(d.date + 'T00:00').toLocaleDateString('en-IN', { weekday: 'narrow' }),
                  value: d.minutes,
                  title: `${d.date}: ${hm(d.minutes)}`,
                }))} />
              </div>
            </>
          )}
        </div>
      </div>

      {data && (
        <>
          <div className="sec"><Icon name="award" size={18} /><h2 className="grow">Achievements</h2>
            <span className="pill">{data.achievements.filter((a) => a.unlocked).length}/{data.achievements.length}</span>
          </div>
          <div className="ach">
            {data.achievements.map((a) => (
              <div key={a.key} className={a.unlocked ? 'on' : ''}>
                <Icon name={a.icon} size={22} />
                <b>{a.title}</b>
                <small>{a.unlocked ? 'Unlocked' : a.detail}</small>
              </div>
            ))}
          </div>

          <div className="sec"><Icon name="clock" size={18} /><h2>Recent sessions</h2></div>
          {data.recent.length === 0 ? (
            <div className="card mut sm">No sessions yet. Start the timer above.</div>
          ) : (
            <div className="card" style={{ padding: '4px 16px' }}>
              {data.recent.map((s) => (
                <div key={s.id} className="list-row">
                  <span className="ico-tile c1"><Icon name="book" size={16} /></span>
                  <div className="grow"><b className="sm">{s.label}</b><div className="xs mut">{timeAgo(s.createdAt)}</div></div>
                  <b>{hm(s.minutes)}</b>
                </div>
              ))}
            </div>
          )}
        </>
      )}

      <Sheet open={goalOpen} onClose={() => setGoalOpen(false)} title="Daily study goal">
        <div className="center big-num">{hm(goal)}</div>
        <input type="range" min={30} max={600} step={15} value={goal} onChange={(e) => setGoal(Number(e.target.value))} style={{ width: '100%' }} aria-label="Goal" />
        <div className="chips mt12">
          {[60, 120, 240, 360].map((m) => <button key={m} className={`chip ${goal === m ? 'on' : ''}`} onClick={() => setGoal(m)}>{hm(m)}</button>)}
        </div>
        <button className="btn-primary btn-block mt16" onClick={saveGoal}>Save goal</button>
      </Sheet>
    </div>
  );
}
