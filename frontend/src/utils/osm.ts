/**
 * Real libraries around the user from OpenStreetMap (free, no API key).
 * These are NOT bookable on ReadNest - they're real places whose owners haven't listed them yet.
 * We query the public Overpass API straight from the browser and cache results for the session.
 */
export interface OsmLibrary {
  id: string;
  name: string;
  lat: number;
  lng: number;
  address?: string;
  openingHours?: string;
  phone?: string;
  website?: string;
  distanceKm: number;
}

const ENDPOINT = 'https://overpass-api.de/api/interpreter';

function distanceKm(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return 2 * 6371 * Math.asin(Math.sqrt(a));
}

interface OverpassElement {
  type: string;
  id: number;
  lat?: number;
  lon?: number;
  center?: { lat: number; lon: number };
  tags?: Record<string, string>;
}

export async function fetchOsmLibraries(lat: number, lng: number, radiusKm: number): Promise<OsmLibrary[]> {
  const r = Math.round(Math.min(radiusKm, 25) * 1000);
  const key = `rn_osm_${lat.toFixed(3)}_${lng.toFixed(3)}_${r}`;
  try {
    const cached = sessionStorage.getItem(key);
    if (cached) return JSON.parse(cached) as OsmLibrary[];
  } catch {
    /* storage not available - just fetch */
  }

  // Public libraries + self-study / reading-room places that are tagged by name
  const around = `(around:${r},${lat},${lng})`;
  const query = `[out:json][timeout:25];
(
  nwr["amenity"="library"]${around};
  nwr["name"~"self study|study point|study centre|study center|reading room|study library",i]${around};
);
out center 150;`;

  const res = await fetch(ENDPOINT, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: 'data=' + encodeURIComponent(query),
  });
  if (!res.ok) throw new Error('OpenStreetMap is busy, try again in a minute');
  const data = (await res.json()) as { elements: OverpassElement[] };

  const seen = new Set<string>();
  const out: OsmLibrary[] = [];
  for (const el of data.elements) {
    const t = el.tags ?? {};
    const name = t.name ?? t['name:en'];
    const la = el.lat ?? el.center?.lat;
    const lo = el.lon ?? el.center?.lon;
    if (!name || la == null || lo == null) continue;
    if (t.amenity && ['school', 'college', 'university', 'kindergarten'].includes(t.amenity)) continue;
    const dedupe = name.toLowerCase() + la.toFixed(3) + lo.toFixed(3);
    if (seen.has(dedupe)) continue;
    seen.add(dedupe);
    const address =
      t['addr:full'] ??
      [t['addr:housenumber'], t['addr:street'], t['addr:suburb'] ?? t['addr:neighbourhood'], t['addr:city']]
        .filter(Boolean)
        .join(', ');
    out.push({
      id: `osm-${el.type}-${el.id}`,
      name,
      lat: la,
      lng: lo,
      address: address || undefined,
      openingHours: t.opening_hours,
      phone: t.phone ?? t['contact:phone'],
      website: t.website ?? t['contact:website'],
      distanceKm: Math.round(distanceKm(lat, lng, la, lo) * 10) / 10,
    });
  }
  out.sort((a, b) => a.distanceKm - b.distanceKm);

  try {
    sessionStorage.setItem(key, JSON.stringify(out));
  } catch {
    /* ignore */
  }
  return out;
}
