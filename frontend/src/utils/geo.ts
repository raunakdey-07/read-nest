/**
 * Turns coordinates into a city name using OpenStreetMap's free Nominatim service.
 * Fine for development (max ~1 request per second). Returns null if it fails.
 */
export async function reverseGeocodeCity(lat: number, lng: number): Promise<string | null> {
  try {
    const url = `https://nominatim.openstreetmap.org/reverse?format=json&lat=${lat}&lon=${lng}&zoom=10`;
    const res = await fetch(url, { headers: { 'Accept-Language': 'en' } });
    if (!res.ok) return null;
    const data = await res.json();
    const a = data.address ?? {};
    return a.city ?? a.town ?? a.village ?? a.state_district ?? a.county ?? null;
  } catch {
    return null;
  }
}
