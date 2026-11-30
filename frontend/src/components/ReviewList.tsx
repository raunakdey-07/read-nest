import { useState } from 'react';
import type { Review } from '../types';
import { timeAgo } from '../utils/format';
import { Stars } from './ui';

interface Props {
  reviews: Review[];
  /** Owner mode: shows a reply box under reviews that have no reply yet. */
  onReply?: (review: Review, text: string) => Promise<void>;
  showLibrary?: boolean;
}

/** A list of reviews with the owner's replies. Used on the library page and the owner's Reviews page. */
export default function ReviewList({ reviews, onReply, showLibrary }: Props) {
  if (reviews.length === 0) return <div className="card mut sm">No reviews yet.</div>;
  return (
    <div className="stack">
      {reviews.map((r) => (
        <ReviewItem key={r.id} r={r} onReply={onReply} showLibrary={showLibrary} />
      ))}
    </div>
  );
}

function ReviewItem({ r, onReply, showLibrary }: { r: Review; onReply?: Props['onReply']; showLibrary?: boolean }) {
  const [text, setText] = useState('');
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  const send = async () => {
    if (!onReply || !text.trim()) return;
    setBusy(true);
    try {
      await onReply(r, text.trim());
      setOpen(false);
      setText('');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="card review">
      <div className="row">
        <div className="avatar">{r.consumerName.charAt(0).toUpperCase()}</div>
        <div className="grow">
          <b className="sm">{r.consumerName}</b>
          <div className="xs mut">
            {timeAgo(r.createdAt)}
            {showLibrary && r.libraryName ? ` · ${r.libraryName}` : ''}
          </div>
        </div>
        <Stars value={r.rating} size={14} />
      </div>
      {r.text && <p className="sm mt8">{r.text}</p>}
      {r.reply && (
        <div className="reply mt8">
          <b className="xs">Reply from the library</b>
          <p className="sm">{r.reply}</p>
        </div>
      )}
      {onReply && !r.reply && (
        open ? (
          <div className="mt8">
            <textarea rows={2} placeholder="Thank the student or answer their concern…" value={text} onChange={(e) => setText(e.target.value)} />
            <div className="row mt8" style={{ justifyContent: 'flex-end' }}>
              <button className="btn-ghost btn-sm" onClick={() => setOpen(false)}>Cancel</button>
              <button className="btn-primary btn-sm" onClick={send} disabled={busy || !text.trim()}>{busy ? 'Sending…' : 'Reply'}</button>
            </div>
          </div>
        ) : (
          <button className="btn-ghost btn-sm mt8" onClick={() => setOpen(true)}>💬 Reply</button>
        )
      )}
    </div>
  );
}
