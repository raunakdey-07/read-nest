import type { Library, LibraryRequest } from '../../types';

/** Turn a library from the API back into the request body PUT /api/owner/libraries/{id} expects. */
export function toRequest(l: Library): LibraryRequest {
  return {
    name: l.name, description: l.description ?? '', address: l.address, city: l.city, lat: l.lat, lng: l.lng,
    pricePerHour: l.pricePerHour, openTime: l.openTime ?? '06:00', closeTime: l.closeTime ?? '22:00',
    open24x7: l.open24x7, amenities: l.amenities, phone: l.phone ?? '', tourUrl: l.tourUrl ?? '',
    weekDiscount: l.weekDiscount, monthDiscount: l.monthDiscount, rules: l.rules ?? '',
    peakPercent: l.peakPercent, peakSlot: l.peakSlot, weekendPercent: l.weekendPercent,
  };
}
