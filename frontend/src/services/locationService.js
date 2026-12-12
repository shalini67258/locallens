// Live location: where is the user RIGHT NOW? (city level, from the browser's GPS + OpenStreetMap)

const LOCATION_KEY = 'locallens_live_location';
const CHOICE_KEY = 'locallens_location_choice';   // 'allowed' | 'off' | '' (never asked)
const MAX_AGE_MS = 12 * 60 * 60 * 1000;           // a stored location is trusted for 12 hours

export const getLocationChoice = () => localStorage.getItem(CHOICE_KEY) || '';
export const setLocationChoice = (choice) => localStorage.setItem(CHOICE_KEY, choice);

export const getLiveLocation = () => {
  if (getLocationChoice() === 'off') return null;
  try {
    const value = JSON.parse(localStorage.getItem(LOCATION_KEY) || 'null');
    if (!value || !value.city) return null;
    if (Date.now() - value.at > MAX_AGE_MS) return null;
    return value;
  } catch (e) {
    return null;
  }
};

// the city name the rest of the app should use ('' when location is off)
export const getLiveCity = () => {
  const live = getLiveLocation();
  return live ? live.city : '';
};

export const saveLiveLocation = (location) => localStorage.setItem(LOCATION_KEY, JSON.stringify(location));
export const clearLiveLocation = () => localStorage.removeItem(LOCATION_KEY);

// "Greater Hyderabad Municipal Corporation" -> "Hyderabad"
const clean = (name) =>
  (name || '')
    .replace(/\s*(Municipal Corporation|Metropolitan Region|Mandal|District)\s*$/i, '')
    .replace(/^Greater\s+/i, '')
    .trim();

export const reverseGeocode = async (lat, lng) => {
  const res = await fetch(
    `https://nominatim.openstreetmap.org/reverse?lat=${lat}&lon=${lng}&format=json&addressdetails=1&zoom=10&accept-language=en`
  );
  if (!res.ok) throw new Error('Could not find the name of your place');

  const data = await res.json();
  const a = data.address || {};
  const city = clean(a.city || a.town || a.municipality || a.village || a.state_district || a.county || a.state);
  if (!city) throw new Error('Could not find the name of your place');

  return { city, state: a.state || '', lat, lng, at: Date.now() };
};

export const detectLocation = () =>
  new Promise((resolve, reject) => {
    if (!navigator.geolocation) {
      reject(new Error('This browser cannot share your location'));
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
      (err) => reject(new Error(err.code === 1 ? 'denied' : 'Could not get your location')),
      { enableHighAccuracy: false, timeout: 12000, maximumAge: 10 * 60 * 1000 }
    );
  });