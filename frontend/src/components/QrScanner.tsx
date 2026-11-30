import { useEffect, useRef, useState } from 'react';

/**
 * Camera QR scanner using the browser's built-in BarcodeDetector (Chrome / Edge on Android and desktop).
 * No extra library. Where it isn't supported (e.g. iPhone Safari), the page shows the "type the code" box instead.
 * The camera only works on https:// or localhost.
 */
interface Detector { detect(src: CanvasImageSource): Promise<{ rawValue: string }[]> }
declare global {
  interface Window { BarcodeDetector?: new (o: { formats: string[] }) => Detector }
}

export const canScan = () => typeof window !== 'undefined' && !!window.BarcodeDetector && !!navigator.mediaDevices?.getUserMedia;

export default function QrScanner({ onResult, onError }: { onResult: (text: string) => void; onError: (msg: string) => void }) {
  const video = useRef<HTMLVideoElement | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let stream: MediaStream | null = null;
    let timer: ReturnType<typeof setInterval> | null = null;
    let stopped = false;
    (async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false });
        if (stopped || !video.current) return;
        video.current.srcObject = stream;
        await video.current.play();
        setReady(true);
        const detector = new window.BarcodeDetector!({ formats: ['qr_code'] });
        timer = setInterval(async () => {
          if (!video.current || video.current.readyState < 2) return;
          try {
            const found = await detector.detect(video.current);
            if (found[0]?.rawValue) {
              if (timer) clearInterval(timer);
              onResult(found[0].rawValue);
            }
          } catch {
            /* keep trying */
          }
        }, 300);
      } catch {
        onError('Camera not available. Allow camera access, or type the code printed under the QR.');
      }
    })();
    return () => {
      stopped = true;
      if (timer) clearInterval(timer);
      stream?.getTracks().forEach((t) => t.stop());
    };
  }, [onResult, onError]);

  return (
    <div className="scanner">
      <video ref={video} playsInline muted />
      <div className="scan-frame"><i /><i /><i /><i /></div>
      {!ready && <div className="scan-hint">Starting camera…</div>}
      {ready && <div className="scan-hint">Point at the ReadNest QR on the desk</div>}
    </div>
  );
}
