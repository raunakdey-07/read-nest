import { useEffect, useState } from 'react';
import { api } from '../api/client';

/**
 * Private files (Aadhaar, PAN) need the login token, but <img src="..."> can't send it.
 * So we download the file with axios (which adds the token) and turn it into a temporary local URL.
 */
export function useAuthedFile(path: string | null) {
  const [url, setUrl] = useState<string | null>(null);
  const [type, setType] = useState<string>('');
  const [error, setError] = useState(false);

  useEffect(() => {
    if (!path) return;
    let objectUrl: string | null = null;
    let cancelled = false;
    setError(false);
    api
      .get(path.replace(/^\/api/, ''), { responseType: 'blob' })
      .then((r) => {
        if (cancelled) return;
        const blob = r.data as Blob;
        objectUrl = URL.createObjectURL(blob);
        setType(blob.type);
        setUrl(objectUrl);
      })
      .catch(() => !cancelled && setError(true));
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [path]);

  return { url, type, error };
}
