import { useState, useEffect, useRef, useCallback } from 'react';
import LocationPicker from './LocationPicker';
import {
  REFRESH_AFTER_MS,
  REQUEST_GPS_EVENT,
  REQUEST_PICK_EVENT,
  cityChanged,
  clearLiveLocation,
  describeAge,
  detectLocation,
  emitLocationChange,
  getLiveLocation,
  getLocationChoice,
  getPermissionState,
  labelFor,
  needsUpdate,
  saveLiveLocation,
  setLocationChoice,
  watchPermission,
} from '../services/locationService';

// Your LIVE location. It never touches your saved (home) city.
function LocationGate() {
  const [choice, setChoice] = useState(getLocationChoice());   // 'gps' | 'manual' | 'off' | ''
  const [live, setLive] = useState(getLiveLocation());
  const [permission, setPermission] = useState('unknown');     // granted | prompt | denied | unsupported | unknown
  const [snoozed, setSnoozed] = useState(sessionStorage.getItem('locallens_location_later') === '1');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [open, setOpen] = useState(false);
  const [picking, setPicking] = useState(false);
  const running = useRef(false);
  const lastRun = useRef(0);

  // store the new place; only tell the rest of the app when something really changed
  const apply = (next, newChoice) => {
    const before = getLiveLocation();
    const changed = needsUpdate(before, next);

    if (changed) saveLiveLocation(next);
    else saveLiveLocation({ ...before, at: Date.now() });   // same place: only refresh the time

    setLocationChoice(newChoice);
    setChoice(newChoice);
    setLive(getLiveLocation());
    lastRun.current = Date.now();

    if (changed) {
      emitLocationChange();
      // the pages read the city when they open, so reload once when the CITY changed
      if (cityChanged(before, next) && sessionStorage.getItem('locallens_city_reloaded') !== next.city) {
        sessionStorage.setItem('locallens_city_reloaded', next.city);
        window.location.reload();
      }
    }
  };

  const detect = useCallback(async (force) => {
    if (running.current) return;

    // a recent GPS reading is reused: no new lookup, no new network request
    const current = getLiveLocation();
    if (!force && current && current.source === 'gps' && Date.now() - current.at < REFRESH_AFTER_MS) {
      lastRun.current = current.at;
      return;
    }

    running.current = true;
    setBusy(true);
    setMessage('');
    try {
      const next = await detectLocation();
      apply(next, 'gps');
      setPermission('granted');
    } catch (e) {
      if (e.message === 'denied') {
        setPermission('denied');
        setLocationChoice('off');
        setChoice('off');
        setLive(null);
        setOpen(true);
      } else {
        setMessage(e.message);
      }
    } finally {
      running.current = false;
      setBusy(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const allow = () => {
    sessionStorage.removeItem('locallens_location_later');
    setSnoozed(false);
    setLocationChoice('gps');
    setChoice('gps');
    detect(true);
  };

  const chooseManual = (place) => {
    apply({ ...place, at: Date.now(), source: 'manual' }, 'manual');
    setPicking(false);
    setOpen(false);
  };

  const later = () => {
    sessionStorage.setItem('locallens_location_later', '1');
    setSnoozed(true);
  };

  const turnOff = () => {
    const hadLive = !!getLiveLocation();
    setLocationChoice('off');
    clearLiveLocation();
    setChoice('off');
    setLive(null);
    setOpen(false);
    setPicking(false);
    if (hadLive) {
      emitLocationChange();
      window.location.reload();
    }
  };

  // browser permission state (and changes the user makes in the browser settings)
  useEffect(() => {
    let alive = true;
    getPermissionState().then((s) => alive && setPermission(s));
    const stop = watchPermission((s) => setPermission(s));
    return () => {
      alive = false;
      stop();
    };
  }, []);

  useEffect(() => {
    if (choice === 'gps') detect(false);
  }, [choice, detect]);

  useEffect(() => {
    const onVisible = () => {
      if (
        document.visibilityState === 'visible' &&
        getLocationChoice() === 'gps' &&
        Date.now() - lastRun.current > REFRESH_AFTER_MS
      ) {
        detect(false);
      }
    };
    const onRequestGps = () => allow();
    const onRequestPick = () => {
      setOpen(true);
      setPicking(true);
    };
    document.addEventListener('visibilitychange', onVisible);
    window.addEventListener(REQUEST_GPS_EVENT, onRequestGps);
    window.addEventListener(REQUEST_PICK_EVENT, onRequestPick);
    return () => {
      document.removeEventListener('visibilitychange', onVisible);
      window.removeEventListener(REQUEST_GPS_EVENT, onRequestGps);
      window.removeEventListener(REQUEST_PICK_EVENT, onRequestPick);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // 1) never asked: a friendly explanation
  if (choice === '' && !snoozed) {
    return (
      <div className="fixed left-3 right-3 bottom-20 md:left-auto md:right-6 md:bottom-24 md:w-96 z-[250] bg-[#0f172a] border border-cyan-500/40 rounded-3xl p-5 shadow-2xl text-white">
        <p className="font-black text-lg">&#128205; Show what is happening around you?</p>
        <p className="text-gray-300 text-sm mt-1">
          Allow your location and LocalLens shows a second summary for the place you are in right now. Your saved home city stays
          exactly as it is. Your position stays in this browser and is never saved or shown to anyone.
        </p>
        <div className="flex flex-wrap gap-2 mt-4">
          <button onClick={allow} className="flex-1 bg-gradient-to-r from-cyan-500 to-blue-600 py-2 rounded-xl text-sm font-bold hover:scale-105 transition">
            Allow location
          </button>
          <button
            onClick={() => {
              later();
              setOpen(true);
              setPicking(true);
            }}
            className="flex-1 bg-white/10 py-2 rounded-xl text-sm hover:bg-white/20 transition"
          >
            Choose a place
          </button>
          <button onClick={later} className="px-3 text-gray-400 text-sm hover:text-white transition">Not now</button>
        </div>
      </div>
    );
  }

  let pillText;
  if (live && live.source === 'manual') pillText = `Viewing ${live.city} (chosen)`;
  else if (live) pillText = `${live.area ? live.area + ', ' : ''}${live.city} \u00B7 live`;
  else if (choice === 'gps') pillText = busy ? 'Finding your place...' : 'Looking for your location';
  else pillText = 'Live location off';

  return (
    <div className="fixed left-3 bottom-20 md:bottom-5 z-[70] max-w-[90vw]">
      {open && (
        <div className="absolute bottom-full left-0 mb-2 w-80 max-w-[90vw] bg-[#0f172a] border border-white/10 rounded-2xl p-4 shadow-2xl text-white">
          <p className="font-bold text-sm">Your live location</p>

          {live ? (
            <>
              <p className="text-cyan-300 text-sm mt-1">{labelFor(live)}</p>
              {live.source === 'gps' ? (
                <p className="text-gray-400 text-xs mt-1">
                  From your device &middot; updated {describeAge(live.at)}
                  <br />
                  Approximate position: {live.lat}, {live.lng}
                </p>
              ) : (
                <p className="text-gray-400 text-xs mt-1">Chosen by you, not from GPS.</p>
              )}
              <p className="text-gray-500 text-[11px] mt-1">
                &#128274; Only you can see this. It stays in this browser and is never saved on our servers.
              </p>
            </>
          ) : permission === 'denied' ? (
            <p className="text-yellow-300 text-xs mt-1">
              Your browser is blocking location for this site. Click the lock icon next to the address bar, set Location to
              Allow, then press Try again. Or choose a place by name.
            </p>
          ) : (
            <p className="text-gray-400 text-xs mt-1">Live location is off. Your home city summary is not affected.</p>
          )}

          {message && <p className="text-yellow-300 text-xs mt-2">{message}</p>}

          {picking && (
            <div className="mt-3">
              <LocationPicker autoFocus placeholder="Search a city or area" onSelect={chooseManual} />
            </div>
          )}

          <div className="flex flex-wrap gap-2 mt-3">
            {(choice === 'gps' || permission === 'denied') && (
              <button onClick={() => detect(true)} disabled={busy} className="bg-white/10 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-white/20 transition disabled:opacity-50">
                {busy ? 'Checking...' : permission === 'denied' ? 'Try again' : 'Update now'}
              </button>
            )}
            {choice !== 'gps' && permission !== 'denied' && permission !== 'unsupported' && (
              <button onClick={allow} className="bg-cyan-500/20 text-cyan-300 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-cyan-500/30 transition">
                Use my GPS
              </button>
            )}
            <button onClick={() => setPicking(!picking)} className="bg-white/10 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-white/20 transition">
              {picking ? 'Cancel' : 'Choose a place'}
            </button>
            {live && (
              <button onClick={turnOff} className="bg-red-500/10 text-red-300 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-red-500/20 transition">
                Turn off
              </button>
            )}
          </div>
        </div>
      )}

      <button
        onClick={() => setOpen(!open)}
        className="flex items-center gap-2 bg-[#0f172a]/95 border border-cyan-500/30 rounded-full pl-3 pr-3 py-1.5 text-xs text-cyan-200 shadow-lg hover:border-cyan-400/60 transition"
      >
        <span>&#128205; {pillText}</span>
      </button>
    </div>
  );
}

export default LocationGate;