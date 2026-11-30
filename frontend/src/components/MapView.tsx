import { useEffect } from 'react';
import { MapContainer, Marker, TileLayer, useMap, useMapEvents } from 'react-leaflet';
import L from 'leaflet';
import type { LatLng } from '../types';

export interface MapMarker {
  id: number | string;
  lat: number;
  lng: number;
  label: string;
  /** 'osm' = real library from OpenStreetMap (grey pin, not bookable) */
  kind?: 'readnest' | 'osm';
}

interface Props {
  center: LatLng;
  zoom?: number;
  height?: number;
  markers?: MapMarker[];
  me?: LatLng | null;
  onMarkerClick?: (id: number | string) => void;
  /** If given, tapping the map moves a pin there (used by librarians to place their library). */
  onPick?: (p: LatLng) => void;
  picked?: LatLng | null;
}

const escapeHtml = (s: string) => s.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

// We draw pins with HTML (divIcon) so we don't need Leaflet's default image files.
const pinIcon = (label: string, kind: 'readnest' | 'osm' = 'readnest') =>
  L.divIcon({ className: '', html: `<span class="price-pin ${kind === 'osm' ? 'osm' : ''}">${escapeHtml(label)}</span>`, iconSize: [0, 0] });
const meIcon = L.divIcon({ className: '', html: '<div class="me-dot"></div>', iconSize: [0, 0] });
const pickIcon = L.divIcon({ className: '', html: '<span class="price-pin" style="background:#e4574b;color:#fff">📍 Here</span>', iconSize: [0, 0] });

function Recenter({ center, zoom }: { center: LatLng; zoom: number }) {
  const map = useMap();
  useEffect(() => {
    map.setView([center.lat, center.lng], zoom);
  }, [center.lat, center.lng, zoom, map]);
  return null;
}

function ClickToPick({ onPick }: { onPick: (p: LatLng) => void }) {
  useMapEvents({
    click(e) {
      onPick({ lat: e.latlng.lat, lng: e.latlng.lng });
    },
  });
  return null;
}

/** Real map using free OpenStreetMap tiles (no API key needed). */
export default function MapView({ center, zoom = 14, height = 320, markers = [], me, onMarkerClick, onPick, picked }: Props) {
  return (
    <div className="map-box" style={{ height }}>
      <MapContainer center={[center.lat, center.lng]} zoom={zoom} style={{ height: '100%', width: '100%' }} scrollWheelZoom>
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
        <Recenter center={center} zoom={zoom} />
        {me && <Marker position={[me.lat, me.lng]} icon={meIcon} />}
        {markers.map((m) => (
          <Marker
            key={m.id}
            position={[m.lat, m.lng]}
            icon={pinIcon(m.label, m.kind)}
            zIndexOffset={m.kind === 'osm' ? 0 : 1000}
            eventHandlers={{ click: () => onMarkerClick?.(m.id) }}
          />
        ))}
        {onPick && <ClickToPick onPick={onPick} />}
        {picked && <Marker position={[picked.lat, picked.lng]} icon={pickIcon} />}
      </MapContainer>
    </div>
  );
}
