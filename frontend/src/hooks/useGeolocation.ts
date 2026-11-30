import { useCallback, useEffect, useState } from 'react';
import type { LatLng } from '../types';

/**
 * Gets the device's REAL current location from the browser.
 * Works on http://localhost. On a phone over Wi-Fi the browser needs HTTPS (see Day 7 notes).
 */
export function useGeolocation(auto = true) {
  const [pos, setPos] = useState<LatLng | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const locate = useCallback(() => {
    if (!('geolocation' in navigator)) {
      setError('This browser cannot share location');
      return;
    }
    setLoading(true);
    navigator.geolocation.getCurrentPosition(
      (p) => {
        setPos({ lat: p.coords.latitude, lng: p.coords.longitude });
        setError(null);
        setLoading(false);
      },
      (e) => {
        setError(e.code === e.PERMISSION_DENIED ? 'Location permission was denied' : 'Could not get your location');
        setLoading(false);
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 },
    );
  }, []);

  useEffect(() => {
    if (auto) locate();
  }, [auto, locate]);

  return { pos, error, loading, locate };
}
