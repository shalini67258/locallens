import { SERVER_URL } from './postService';
import { roundCoord, labelFor } from './locationService';

export const RADIUS_OPTIONS = [5, 10, 15, 25];
const RADIUS_KEY = 'locallens_nearby_radius';
const API = `${SERVER_URL}/api/nearby`;

export const getRadius = () => {
  const v = parseInt(localStorage.getItem(RADIUS_KEY), 10);
  return RADIUS_OPTIONS.includes(v) ? v : 10;
};
export const setRadius = (km) => localStorage.setItem(RADIUS_KEY, String(km));

// The position is sent in the request BODY (not the web address), rounded to about 1 km.
// The server uses it for one calculation and never stores it.
export const nearbyBody = (live, radiusKm) => ({
  lat: roundCoord(live.lat, 2),
  lng: roundCoord(live.lng, 2),
  radiusKm,
  label: labelFor(live),
  city: live.city,
});

const authHeader = () => {
  const token = localStorage.getItem('locallens_token');
  return token ? { Authorization: `Bearer ${token}` } : {};
};

const handle = async (res, fallback) => {
  let data = {};
  try {
    data = await res.json();
  } catch (e) {}
  if (!res.ok) throw new Error(data.error || fallback);
  return data;
};

export const fetchNearbySummary = async (live, radiusKm) =>
  handle(
    await fetch(`${API}/summary`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(nearbyBody(live, radiusKm)),
    }),
    'Could not load the summary'
  );

// asks the server to email the arrival summary (it decides whether to: once per city per 12 hours)
export const sendArrival = async (live, radiusKm) =>
  handle(
    await fetch(`${API}/arrival`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...authHeader() },
      body: JSON.stringify(nearbyBody(live, radiusKm)),
    }),
    'Could not send the summary'
  );

export const getNearbyPrefs = async () =>
  handle(await fetch(`${API}/preferences`, { headers: authHeader() }), 'Could not load your settings');

export const saveNearbyPrefs = async (arrivalEmails) =>
  handle(
    await fetch(`${API}/preferences`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', ...authHeader() },
      body: JSON.stringify({ arrivalEmails }),
    }),
    'Could not save your settings'
  );