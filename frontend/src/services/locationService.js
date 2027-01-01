// Two separate places:
//  1) HOME location: saved in your profile in the database (your permanent location). Changed only by you.
//  2) LIVE location: this device, right now. Kept only in this browser, never saved in the database,
//     and never shown to other people. Its coordinates are rounded to about 100 m.

const LIVE_KEY = 'locallens_live_location';
const CHOICE_KEY = 'locallens_location_choice';       // 'gps' | 'manual' | 'off' | '' (never asked)
const GPS_MAX_AGE_MS = 12 * 60 * 60 * 1000;           // an old GPS reading is not trusted after 12 hours

export const REFRESH_AFTER_MS = 15 * 60 * 1000;       // look again only after 15 minutes
export const MOVE_THRESHOLD_KM = 2;                   // and only treat it as "moved" after 2 km
export const LOCATION_EVENT = 'locallens-location';              // the live place changed
export const REQUEST_GPS_EVENT = 'locallens-location-request';   // "please turn on GPS"
export const REQUEST_PICK_EVENT = 'locallens-location-pick';     // "please let me choose a place"

export const getLocationChoice = () => {
  const v = localStorage.getItem(CHOICE_KEY) || '';
  return v === 'allowed' ? 'gps' : v;                  // older versions stored "allowed"
};
export const setLocationChoice = (choice) => localStorage.setItem(CHOICE_KEY, choice);

export const getLiveLocation = () => {
  const choice = getLocationChoice();
  if (choice !== 'gps' && choice !== 'manual') return null;
  try {
    const value = JSON.parse(localStorage.getItem(LIVE_KEY) || 'null');
    if (!value || !value.city) return null;
    if (value.source !== 'manual' && Date.now() - value.at > GPS_MAX_AGE_MS) return null;
    return value;
  } catch (e) {
    return null;
  }
};

export const getLiveCity = () => {
  const live = getLiveLocation();
  return live ? live.city : '';
};

export const saveLiveLocation = (location) => localStorage.setItem(LIVE_KEY, JSON.stringify(location));
export const clearLiveLocation = () => localStorage.removeItem(LIVE_KEY);

export const emitLocationChange = () => window.dispatchEvent(new CustomEvent(LOCATION_EVENT));

// ---------- small helpers ----------
export const roundCoord = (value, decimals = 3) => {
  const f = 10 ** decimals;
  return Math.round(value * f) / f;
};

export const distanceKm = (a, b) => {
  if (!a || !b || a.lat == null || a.lng == null || b.lat == null || b.lng == null) return Infinity;
  const rad = (d) => (d * Math.PI) / 180;
  const dLat = rad(b.lat - a.lat);
  const dLng = rad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * 6371 * Math.asin(Math.sqrt(h));
};

const same = (x, y) => (x || '').trim().toLowerCase() === (y || '').trim().toLowerCase();

export const cityChanged = (before, after) => !before || !same(before.city, after.city);

// is the new reading different enough to bother the rest of the app?
export const needsUpdate = (before, after) =>
  !before ||
  before.source !== after.source ||
  !same(before.city, after.city) ||
  !same(before.area, after.area) ||
  distanceKm(before, after) > MOVE_THRESHOLD_KM;

// "Greater Hyderabad Municipal Corporation" -> "Hyderabad"
export const cleanName = (name) =>
  (name || '')
    .replace(/\s*(Municipal Corporation|Metropolitan Region|Mandal|District)\s*$/i, '')
    .replace(/^Greater\s+/i, '')
    .trim();

// turns an OpenStreetMap address into { city, area, state }
export const parseAddress = (a = {}, fallbackName = '') => {
  const city = cleanName(
    a.city || a.town || a.municipality || a.village || a.state_district || a.county || fallbackName || a.state
  );
  const below = (v) => {
    const n = cleanName(v || '');
    return n && !same(n, city) ? n : '';
  };
  const suburb = below(a.suburb || a.city_district);
  const small = below(a.neighbourhood || a.quarter || a.hamlet || (a.village && a.village !== city ? a.village : ''));
  const area = suburb || small;                                        // the best place name below the city
  const neighbourhood = suburb && small && !same(small, suburb) ? small : '';
  const district = cleanName(a.state_district || a.county || '');
  return {
    city,
    area,
    neighbourhood,
    district: district && !same(district, city) ? district : '',
    state: a.state || '',
  };
};

export const labelFor = (place) => {
  const parts = [];
  [place.area, place.city, place.state].forEach((p) => {
    if (p && !parts.some((x) => same(x, p))) parts.push(p);
  });
  return parts.join(', ');
};

export const describeAge = (at) => {
  if (!at) return '';
  const minutes = Math.round((Date.now() - at) / 60000);
  if (minutes < 1) return 'just now';
  if (minutes < 60) return `${minutes} min ago`;
  const hours = Math.round(minutes / 60);
  return `${hours} h ago`;
};

// ---------- OpenStreetMap lookups ----------
export const reverseGeocode = async (lat, lng) => {
  const res = await fetch(
    `https://nominatim.openstreetmap.org/reverse?lat=${lat}&lon=${lng}&format=json&addressdetails=1&zoom=14&accept-language=en`
  );
  if (!res.ok) throw new Error('Could not find the name of your place');
  const data = await res.json();
  if (data.error) throw new Error('Could not find the name of your place');

  const place = parseAddress(data.address || {}, data.name || '');
  if (!place.city) throw new Error('Could not find the name of your place');

  return { ...place, lat: roundCoord(lat), lng: roundCoord(lng), at: Date.now(), source: 'gps' };
};

// manual selection: search a place by name
export const searchPlaces = async (query, signal) => {
  const res = await fetch(
    `https://nominatim.openstreetmap.org/search?q=${encodeURIComponent(query)}&format=json&addressdetails=1&limit=6&countrycodes=in&accept-language=en`,
    { signal }
  );
  if (!res.ok) throw new Error('Search failed');
  const list = await res.json();

  const seen = new Set();
  const out = [];
  for (const r of list) {
    const place = parseAddress(r.address || {}, r.name || '');
    if (!place.city) continue;
    const label = labelFor(place);
    if (seen.has(label.toLowerCase())) continue;
    seen.add(label.toLowerCase());
    out.push({
      ...place,
      label,
      lat: roundCoord(parseFloat(r.lat)),
      lng: roundCoord(parseFloat(r.lon)),
      at: Date.now(),
      source: 'manual',
    });
  }
  return out;
};

// ---------- browser GPS ----------
export const getPermissionState = async () => {
  if (!navigator.geolocation) return 'unsupported';
  if (!navigator.permissions || !navigator.permissions.query) return 'unknown';
  try {
    const status = await navigator.permissions.query({ name: 'geolocation' });
    return status.state;                                // 'granted' | 'prompt' | 'denied'
  } catch (e) {
    return 'unknown';
  }
};

// calls back whenever the browser permission changes; returns a function that stops listening
export const watchPermission = (callback) => {
  let status = null;
  let handler = null;
  if (navigator.permissions && navigator.permissions.query) {
    navigator.permissions
      .query({ name: 'geolocation' })
      .then((s) => {
        status = s;
        handler = () => callback(s.state);
        s.addEventListener('change', handler);
      })
      .catch(() => {});
  }
  return () => {
    if (status && handler) status.removeEventListener('change', handler);
  };
};

export const detectLocation = () =>
  new Promise((resolve, reject) => {
    if (!navigator.geolocation) {
      reject(new Error('This browser cannot share your location.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          resolve(await reverseGeocode(pos.coords.latitude, pos.coords.longitude));
        } catch (e) {
          reject(e);
        }
      },
      (err) => {
        if (err.code === 1) reject(new Error('denied'));
        else if (err.code === 3) reject(new Error('Finding your location took too long. Please try again.'));
        else reject(new Error('Your device could not work out your location. Please try again.'));
      },
      { enableHighAccuracy: false, timeout: 12000, maximumAge: 10 * 60 * 1000 }
    );
  });