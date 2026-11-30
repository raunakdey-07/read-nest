import { useEffect, useRef, useState, type PointerEvent } from 'react';

/**
 * Simple 360° viewer for a panorama photo (the wide image a phone makes in "Panorama" / "360" mode).
 * Drag left/right to look around; it slowly rotates by itself until you touch it.
 */
export default function Panorama({ src, height = 260 }: { src: string; height?: number }) {
  const [offset, setOffset] = useState(0);
  const [touched, setTouched] = useState(false);
  const drag = useRef<{ startX: number; startOffset: number } | null>(null);

  // gentle auto-rotation
  useEffect(() => {
    if (touched) return;
    let frame = 0;
    const tick = () => {
      setOffset((o) => o - 0.35);
      frame = requestAnimationFrame(tick);
    };
    frame = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame);
  }, [touched]);

  const down = (e: PointerEvent<HTMLDivElement>) => {
    setTouched(true);
    drag.current = { startX: e.clientX, startOffset: offset };
    e.currentTarget.setPointerCapture(e.pointerId);
  };
  const move = (e: PointerEvent<HTMLDivElement>) => {
    if (!drag.current) return;
    setOffset(drag.current.startOffset + (e.clientX - drag.current.startX));
  };
  const up = () => {
    drag.current = null;
  };

  return (
    <div
      className="pano"
      style={{ height, backgroundImage: `url("${src}")`, backgroundPosition: `${offset}px center` }}
      onPointerDown={down}
      onPointerMove={move}
      onPointerUp={up}
      onPointerCancel={up}
      role="img"
      aria-label="360 degree view of the library. Drag to look around."
    >
      <span className="pano-hint">↔ Drag to look around · 360°</span>
    </div>
  );
}
