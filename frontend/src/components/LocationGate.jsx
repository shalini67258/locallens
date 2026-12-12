import { useState, useEffect, useRef } from 'react';
import {
  detectLocation,
  getLiveLocation,
  getLocationChoice,
  setLocationChoice,
  saveLiveLocation,
  clearLiveLocation,
} from '../services/locationService';

const REFRESH_MS = 15 * 60 * 1000;   // check again after 15 minutes when you come back to the tab

function LocationGate() {
  const [choice, setChoice] = useState(getLocationChoice());   // 'allowed' | 'off' | ''
  const [live, setLive] = useState(getLiveLocation());
  const [snoozed, setSnoozed] = useState(sessionStorage.getItem('locallens_location_later') === '1');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const lastRun = useRef(0);

  const run = async () => {
    setBusy(true);
    setMessage('');
    try {
      const location = await detectLocation();
      const before = getLiveLocation();
      saveLiveLocation(location);
      setLive(location);
      lastRun.current = Date.now();

      // the pages read the city when they open, so reload ONCE when the city changed
      const changed = !before || before.city.toLowerCase() !== location.city.toLowerCase();
      if (changed && sessionStorage.getItem('locallens_city_reloaded') !== location.city) {
        sessionStorage.setItem('locallens_city_reloaded', location.city);
        window.location.reload();
      }
    } catch (e) {
      if (e.message === 'denied') {
        setLocationChoice('off');
        setChoice('off');
        setMessage('Location is blocked in your browser. Allow it from the lock icon next to the address bar.');
      } else {
        setMessage(e.message);
      }
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => {
    if (choice === 'allowed') run();

    const onVisible = () => {
      if (
        document.visibilityState === 'visible' &&
        getLocationChoice() === 'allowed' &&
        Date.now() - lastRun.current > REFRESH_MS
      ) {
        run();
      }
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [choice]);

  const allow = () => {
    setLocationChoice('allowed');
    setChoice('allowed');
  };

  const later = () => {
    sessionStorage.setItem('locallens_location_later', '1');
    setSnoozed(true);
  };

  const turnOff = () => {
    setLocationChoice('off');
    clearLiveLocation();
    setChoice('off');
    setLive(null);
    window.location.reload();
  };

  // 1) never asked: friendly explanation + Allow button
  if (choice === '' && !snoozed) {
    return (
      <div className="fixed left-3 right-3 bottom-20 md:left-auto md:right-6 md:bottom-24 md:w-96 z-[250] bg-[#0f172a] border border-cyan-500/40 rounded-3xl p-5 shadow-2xl text-white">
        <p className="font-black text-lg">📍 Show what's happening around you?</p>
        <p className="text-gray-300 text-sm mt-1">
          Allow your location and LocalLens shows reports and the area summary for the city you are in right now.
          When you travel to another city, it follows you. Your exact position is never saved or shared.
        </p>
        <div className="flex gap-2 mt-4">
          <button
            onClick={allow}
            disabled={busy}
            className="flex-1 bg-gradient-to-r from-cyan-500 to-blue-600 py-2 rounded-xl text-sm font-bold hover:scale-105 transition disabled:opacity-50"
          >
            ✅ Allow location
          </button>
          <button onClick={later} className="px-4 bg-white/10 rounded-xl text-sm hover:bg-white/20 transition">
            Not now
          </button>
        </div>
      </div>
    );
  }

  // 2) small pill showing the state
  return (
    <div className="fixed left-3 bottom-20 md:bottom-5 z-[70] max-w-[85vw]">
      {choice === 'allowed' && live && (
        <div className="flex items-center gap-2 bg-[#0f172a]/95 border border-cyan-500/30 rounded-full pl-3 pr-1 py-1 text-xs text-cyan-200 shadow-lg">
          <span>📍 {live.city} · live</span>
          <button onClick={turnOff} title="Turn off live location" className="w-6 h-6 rounded-full bg-white/10 hover:bg-white/20 transition">
            ✕
          </button>
        </div>
      )}

      {choice === 'allowed' && !live && (
        <div className="bg-[#0f172a]/95 border border-white/10 rounded-full px-3 py-1 text-xs text-gray-300 shadow-lg">
          {busy ? '📍 Finding your city...' : '📍 Location on'}
        </div>
      )}

      {choice !== 'allowed' && (
        <button
          onClick={allow}
          className="bg-[#0f172a]/95 border border-white/10 rounded-full px-3 py-1 text-xs text-gray-300 shadow-lg hover:border-cyan-400/50 transition"
        >
          📍 Location off · Turn on
        </button>
      )}

      {message && <p className="mt-1 text-[11px] text-yellow-300 bg-black/70 rounded-xl px-2 py-1">{message}</p>}
    </div>
  );
}

export default LocationGate;