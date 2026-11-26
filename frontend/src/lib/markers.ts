import L from 'leaflet';
import { Tier } from '../types';

export function createToiletMarkerIcon(tier: Tier, stars: number, hasGoldenCrown: boolean, isNearest = false): L.DivIcon {
  const tierClass = `tier-${tier.toLowerCase()}-solid`;
  const formattedStars = stars > 0 ? stars.toFixed(1) : '—';

  // Crisp SVG crown icon instead of emoji
  const crownSvg = `
    <div class="crown-icon-badge" title="Baño del Mes">
      <svg viewBox="0 0 24 24" fill="currentColor" stroke="none">
        <path d="M5 16L3 5l5.5 5L12 4l3.5 6L21 5l-2 11H5zm14 3c0 .6-.4 1-1 1H6c-.6 0-1-.4-1-1v-1h14v1z"/>
      </svg>
    </div>
  `;

  const html = `
    <div class="marker-wrapper">
      ${hasGoldenCrown ? crownSvg : ''}
      <div class="marker-pin-modern ${tierClass}">
        <span class="marker-score">${formattedStars}</span>
      </div>
    </div>
  `;

  return L.divIcon({
    html,
    className: isNearest ? 'custom-leaflet-marker nearest-toilet-marker' : 'custom-leaflet-marker',
    iconSize: [38, 48],
    iconAnchor: [19, 44],
    popupAnchor: [0, -44],
  });
}
