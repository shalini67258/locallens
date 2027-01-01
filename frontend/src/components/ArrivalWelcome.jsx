import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { getUser, isLoggedIn } from '../services/authService';
import { LOCATION_EVENT, getLiveLocation } from '../services/locationService';
import { fetchNearbySummary, getRadius, sendArrival } from '../services/nearbyService';

const SHOWN_KEY = 'locallens_arrival_shown';          // { city, at }
const COOLDOWN_MS = 12 * 60 * 60 * 1000;

// "Welcome to Tirupati": appears when your GPS puts you in a city that is not your home city
const shouldWelcome = (live) => {
  if (!live || live.source !== 'gps' || !live.city) return false;
  if (!isLoggedIn()) return false;

  const home = (getUser()?.city || '').trim().toLowerCase();
  const here = live.city.trim().toLowerCase();
  if (!home) return false;                                    // no home city: we cannot tell if you travelled
  if (home.includes(here) || here.includes(home)) return false;

  try {
    const shown = JSON.parse(localStorage.getItem(SHOWN_KEY) || 'null');
    if (shown && shown.city === here && Date.now() - shown.at < COOLDOWN_MS) return false;
  } catch (e) {}
  return true;
};

function ArrivalWelcome() {
  const navigate = useNavigate();
  const [place, setPlace] = useState(null);
  const [summary, setSummary] = useState(null);
  const [emailed, setEmailed] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    const check = () => {
      const live = getLiveLocation();
      if (shouldWelcome(live)) setPlace(live);
    };
    check();
    window.addEventListener(LOCATION_EVENT, check);
    return () => window.removeEventListener(LOCATION_EVENT, check);
  }, []);

  useEffect(() => {
    if (!place) return;

    // remember at once, so a reload never shows this twice
    localStorage.setItem(SHOWN_KEY, JSON.stringify({ city: place.city.trim().toLowerCase(), at: Date.now() }));

    const radius = getRadius();
    fetchNearbySummary(place, radius)
      .then(setSummary)
      .catch((e) => setError(e.message));

    sendArrival(place, radius)
      .then((r) => setEmailed(r.sent ? 'We also emailed you this summary.' : ''))
      .catch(() => {});
  }, [place]);

  if (!place) return null;

  const close = () => setPlace(null);

  return (
    <div className="fixed inset-x-3 bottom-24 md:bottom-8 md:left-1/2 md:-translate-x-1/2 md:w-[30rem] z-[260] bg-[#0f172a] border border-cyan-500/40 rounded-3xl p-5 shadow-2xl text-white max-h-[70vh] overflow-y-auto">
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="font-black text-lg">&#128205; Welcome to {place.city}</p>
          <p className="text-gray-400 text-xs">What neighbours reported within {getRadius()} km of you</p>
        </div>
        <button onClick={close} className="text-gray-400 hover:text-white" title="Close">&#10005;</button>
      </div>

      {error ? (
        <p className="text-red-300 text-sm mt-3">{error}</p>
      ) : !summary ? (
        <p className="text-gray-300 text-sm mt-3 animate-pulse">Reading the latest reports around you...</p>
      ) : (
        <>
          <p className="text-gray-300 text-sm mt-3">{String(summary.summary).replace(/\s*\[\d{1,2}\]/g, '')}</p>

          {summary.highlights?.length > 0 && (
            <ul className="mt-3 space-y-1">
              {summary.highlights.slice(0, 3).map((h, i) => (
                <li key={i} className="text-xs text-gray-300">
                  {h.emoji} <span className="font-semibold">{h.category}</span> &middot; {h.locality}
                  {h.severity === 'High' && <span className="text-red-400"> &middot; High priority</span>}
                  <span className="text-gray-400"> &mdash; {h.content}</span>
                </li>
              ))}
            </ul>
          )}

          {summary.pendingLocation > 0 && (
            <p className="text-gray-500 text-[11px] mt-2">
              {summary.pendingLocation} report(s) in {place.city} are still being placed on the map.
            </p>
          )}
        </>
      )}

      {emailed && <p className="text-green-400 text-xs mt-3">&#128231; {emailed}</p>}

      <div className="flex gap-2 mt-4">
        <button
          onClick={() => {
            close();
            navigate('/feed');
          }}
          className="flex-1 bg-gradient-to-r from-cyan-500 to-blue-600 py-2 rounded-xl text-sm font-bold hover:scale-105 transition"
        >
          See reports near me
        </button>
        <button onClick={close} className="px-4 bg-white/10 rounded-xl text-sm hover:bg-white/20 transition">Close</button>
      </div>
    </div>
  );
}

export default ArrivalWelcome;