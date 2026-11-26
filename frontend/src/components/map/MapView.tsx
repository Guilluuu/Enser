import React, { useEffect, useState } from 'react';
import {
  MapContainer,
  TileLayer,
  Marker,
  useMap,
  useMapEvents,
} from 'react-leaflet';
import L from 'leaflet';
import { Toilet } from '../../types';
import { createToiletMarkerIcon } from '../../lib/markers';
import { Crosshair, Plus } from 'lucide-react';

interface MapViewProps {
  toilets: Toilet[];
  selectedToiletId: string | null;
  nearestToilet: Toilet | null;
  onSelectToilet: (toilet: Toilet) => void;
  onBoundsChange: (bounds: {
    minLat: number;
    maxLat: number;
    minLng: number;
    maxLng: number;
  }) => void;
  onMapClick?: (lat: number, lng: number) => void;
  isAddingToilet?: boolean;
}

// Subcomponent to watch map movements and trigger refetch
function MapEventsWatcher({
  onBoundsChange,
  onMapClick,
  isAddingToilet,
}: {
  onBoundsChange: (bounds: {
    minLat: number;
    maxLat: number;
    minLng: number;
    maxLng: number;
  }) => void;
  onMapClick?: (lat: number, lng: number) => void;
  isAddingToilet?: boolean;
}) {
  const map = useMapEvents({
    moveend: () => {
      const b = map.getBounds();
      onBoundsChange({
        minLat: b.getSouth(),
        maxLat: b.getNorth(),
        minLng: b.getWest(),
        maxLng: b.getEast(),
      });
    },
    click: (e) => {
      if (isAddingToilet && onMapClick) {
        onMapClick(e.latlng.lat, e.latlng.lng);
      }
    },
  });

  // Initial bounds reporting on map load
  useEffect(() => {
    const b = map.getBounds();
    onBoundsChange({
      minLat: b.getSouth(),
      maxLat: b.getNorth(),
      minLng: b.getWest(),
      maxLng: b.getEast(),
    });
  }, [map, onBoundsChange]);

  return null;
}

function NearestToiletFocus({ toilet }: { toilet: Toilet | null }) {
  const map = useMap();
  useEffect(() => {
    if (toilet) map.setView([toilet.latitude, toilet.longitude], 16, { animate: false });
  }, [map, toilet]);
  return null;
}

// User location locator button
function UserLocationControl() {
  const map = useMap();
  const [locating, setLocating] = useState(false);

  const handleLocate = () => {
    setLocating(true);
    map.locate({ setView: true, maxZoom: 16 });
    map.once('locationfound', (e) => {
      setLocating(false);
      L.circleMarker(e.latlng, {
        radius: 8,
        color: '#ffffff',
        fillColor: '#007aff',
        fillOpacity: 1,
        weight: 3,
      })
        .addTo(map)
        .bindPopup('Tu ubicación')
        .openPopup();
    });
    map.once('locationerror', () => {
      setLocating(false);
      alert('No se pudo acceder a la ubicación del dispositivo.');
    });
  };

  return (
    <div className="leaflet-top leaflet-right" style={{ marginTop: '90px', marginRight: '16px', pointerEvents: 'auto' }}>
      <button
        onClick={handleLocate}
        title="Mi ubicación"
        className="w-11 h-11 bg-white/90 backdrop-blur-md rounded-2xl shadow-lg border border-black/5 flex items-center justify-center text-zinc-700 hover:text-blue-600 hover:bg-white active:scale-95 transition-all cursor-pointer"
      >
        <Crosshair className={`w-5 h-5 ${locating ? 'animate-spin text-blue-500' : ''}`} />
      </button>
    </div>
  );
}

export const MapView: React.FC<MapViewProps> = ({
  toilets,
  nearestToilet,
  onSelectToilet,
  onBoundsChange,
  onMapClick,
  isAddingToilet,
}) => {
  // Default position: Santiago de Compostela
  const defaultCenter: [number, number] = [42.8782, -8.5448];
  const mapToilets = nearestToilet && !toilets.some((toilet) => toilet.id === nearestToilet.id)
    ? [...toilets, nearestToilet]
    : toilets;

  return (
    <div className="relative w-full h-full">
      <MapContainer
        center={defaultCenter}
        zoom={14}
        zoomControl={false}
        className="w-full h-full z-0"
      >
        {/* OpenStreetMap tiles (100% free, no API key required) */}
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />

        <MapEventsWatcher
          onBoundsChange={onBoundsChange}
          onMapClick={onMapClick}
          isAddingToilet={isAddingToilet}
        />

        <UserLocationControl />
        <NearestToiletFocus toilet={nearestToilet} />

        {mapToilets.map((toilet) => {
          const isNearest = toilet.id === nearestToilet?.id;
          return (
            <Marker
              key={toilet.id}
              position={[toilet.latitude, toilet.longitude]}
              interactive={true}
              title={toilet.city ? `Baño público en ${toilet.city}` : 'Baño público'}
              zIndexOffset={isNearest ? 1000 : 0}
              icon={createToiletMarkerIcon(toilet.tier, toilet.averageStars, toilet.hasGoldenCrown, isNearest)}
              eventHandlers={{
                click: () => onSelectToilet(toilet),
              }}
            />
          );
        })}
      </MapContainer>

      {/* Helper banner when in 'add toilet' placement mode */}
      {isAddingToilet && (
        <div className="absolute top-20 left-1/2 -translate-x-1/2 z-20 bg-zinc-900/90 text-white backdrop-blur-md px-4 py-2 rounded-full shadow-lg flex items-center gap-2 text-xs font-medium pointer-events-none border border-white/10">
          <Plus className="w-3.5 h-3.5 text-zinc-300" />
          Haz clic en el mapa para ubicar el baño
        </div>
      )}
    </div>
  );
};
