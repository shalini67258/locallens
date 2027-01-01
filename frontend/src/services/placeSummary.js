import { SERVER_URL } from './postService';
import { roundCoord } from './locationService';
import { nearbyBody } from './nearbyService';

// the levels of a place, from the smallest to the largest:  area < locality < city < district < state
export const levelsFor = (place) => {
  if (!place) return [];
  const out = [];
  if (place.lat != null && place.lng != null) out.push({ key: 'near', label: 'Nearby', name: '' });
  if (place.neighbourhood) out.push({ key: 'area', label: place.neighbourhood, name: place.neighbourhood });
  if (place.area) out.push({ key: 'locality', label: place.area, name: place.area });
  if (place.city) out.push({ key: 'city', label: place.city, name: place.city });
  if (place.district) out.push({ key: 'district', label: place.district, name: place.district });
  if (place.state) out.push({ key: 'state', label: place.state, name: place.state });
  return out;
};

// the level to show first: "nearby" when asked (and possible), otherwise the smallest named place
export const defaultLevel = (place, preferNear) => {
  const keys = levelsFor(place).map((l) => l.key);
  if (preferNear && keys.includes('near')) return 'near';
  return ['area', 'locality', 'city', 'district', 'state'].find((k) => keys.includes(k)) || 'city';
};

// how to ask the server for one level. A position is sent in the request body, rounded, and never stored.
export const buildSpec = (place, level, radius) => {
  if (!place) return null;

  if (level === 'near') {
    if (place.lat == null || place.lng == null) return null;
    return { url: `${SERVER_URL}/api/nearby/summary`, body: nearbyBody(place, radius) };
  }

  const item = levelsFor(place).find((l) => l.key === level);
  if (!item || !item.name || item.name.length < 3) return null;

  const body = {
    level,
    name: item.name,
    city: place.city || '',
    district: place.district || '',
    state: place.state || '',
  };
  // a position only helps tell same-named localities apart; a city's centre is worked out by the server
  if ((level === 'area' || level === 'locality') && place.lat != null && place.lng != null) {
    body.lat = roundCoord(place.lat, 2);
    body.lng = roundCoord(place.lng, 2);
  }
  return { url: `${SERVER_URL}/api/summary/place`, body };
};