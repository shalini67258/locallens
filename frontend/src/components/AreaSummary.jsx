import { useState, useEffect, useRef, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { SERVER_URL } from '../services/postService';
import { isLoggedIn } from '../services/authService';
import {
  LOCATION_EVENT,
  REQUEST_GPS_EVENT,
  REQUEST_PICK_EVENT,
  describeAge,
  getLiveLocation,
  getLocationChoice,
  labelFor,
} from '../services/locationService';
import { RADIUS_OPTIONS, getRadius, nearbyBody, setRadius as saveRadius } from '../services/nearbyService';
import SummaryView from './SummaryView';
import ArrivalEmailToggle from './ArrivalEmailToggle';

// loads one summary; each card has its own copy, so one failing never affects the other.
// spec = null, or { url } for a normal request, or { url, body } for a POST (used for positions).
function useSummary(spec) {
  const [state, setState] = useState({ data: null, loading: !!spec, error: '' });
  const requestId = useRef(0);
  const specRef = useRef(spec);
  specRef.current = spec;
  const key = spec ? spec.url + '|' + (spec.body ? JSON.stringify(spec.body) : '') : '';

  const load = useCallback(async () => {
    const current = specRef.current;
    if (!current) {
      setState({ data: null, loading: false, error: '' });
      return;
    }
    const id = ++requestId.current;
    setState((s) => ({ ...s, loading: true, error: '' }));

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 40000);
    try {
      const token = localStorage.getItem('locallens_token');
      const options = { headers: token ? { Authorization: `Bearer ${token}` } : {}, signal: controller.signal };
      if (current.body) {
        options.method = 'POST';
        options.headers = { ...options.headers, 'Content-Type': 'application/json' };
        options.body = JSON.stringify(current.body);
      }
      const res = await fetch(current.url, options);
      const json = await res.json();
      if (id !== requestId.current) return;
      if (!res.ok) throw new Error(json.error || 'Could not load the summary');
      setState({ data: json, loading: false, error: '' });
    } catch (e) {
      if (id !== requestId.current) return;
      setState({
        data: null,
        loading: false,
        error:
          e.name === 'AbortError'
            ? 'This is taking too long. Tap Refresh to try again.'
            : e.message || 'Could not load the summary. Is the backend running?',
      });
    } finally {
      clearTimeout(timer);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  useEffect(() => {
    load();
  }, [load]);

  return { ...state, reload: load };
}

// one summary card: title, header line, the sentence, details, and its own Listen / Refresh / Translate
function SummaryCard({ title, tag, header, state, empty, selectedLang, onTranslate, notice }) {
  const [speaking, setSpeaking] = useState(false);

  useEffect(() => () => window.speechSynthesis && window.speechSynthesis.cancel(), []);

  const listen = async () => {
    if (!state.data || !state.data.summary) return;
    window.speechSynthesis.cancel();

    let text = state.data.summary;
    if (selectedLang && selectedLang.code !== 'en') {
      try {
        const res = await fetch(
          `https://api.mymemory.translated.net/get?q=${encodeURIComponent(text.slice(0, 450))}&langpair=en|${selectedLang.code}`
        );
        const json = await res.json();
        text = json.responseData.translatedText || text;
      } catch (e) {
        // speak English if translation fails
      }
    }

    const u = new SpeechSynthesisUtterance(text);
    const code = selectedLang ? selectedLang.code : 'en';
    const voice = window.speechSynthesis.getVoices().find((v) => v.lang.startsWith(code));
    if (voice) u.voice = voice;
    u.lang = code + '-IN';
    u.rate = 0.9;
    u.onend = () => setSpeaking(false);
    u.onerror = () => setSpeaking(false);
    window.speechSynthesis.speak(u);
    setSpeaking(true);
  };

  const stop = () => {
    window.speechSynthesis.cancel();
    setSpeaking(false);
  };

  return (
    <div className="bg-gradient-to-br from-purple-500/10 to-cyan-500/10 border border-white/10 rounded-[40px] p-6 md:p-8 backdrop-blur-xl shadow-2xl">
      <div className="inline-flex items-center gap-2 bg-purple-500/20 px-3 py-1.5 rounded-full text-xs text-purple-300 mb-3">{tag}</div>
      <h2 className="text-2xl md:text-3xl font-black leading-tight">{title}</h2>
      <div className="mt-1 mb-4">{header}</div>

      {empty ? (
        empty
      ) : (
        <>
          <div className="min-h-[56px]">
            {state.loading ? (
              <p className="text-gray-300 animate-pulse">Reading the latest reports...</p>
            ) : state.error ? (
              <p className="text-red-300">{state.error}</p>
            ) : (
              state.data && <p className="text-gray-300 text-lg leading-relaxed">{state.data.summary}</p>
            )}
          </div>

          {notice}

          {!state.loading && !state.error && <SummaryView data={state.data} />}

          <div className="flex flex-wrap gap-2 pt-4 mt-4 border-t border-white/10">
            {!speaking ? (
              <button onClick={listen} disabled={state.loading || !state.data} className="bg-gradient-to-r from-cyan-500 to-blue-600 px-4 py-2 rounded-full font-semibold text-xs hover:scale-105 transition disabled:opacity-40">
                &#128266; Listen
              </button>
            ) : (
              <button onClick={stop} className="bg-gradient-to-r from-red-500 to-red-600 px-4 py-2 rounded-full font-semibold text-xs animate-pulse">
                &#9209; Stop
              </button>
            )}
            <button onClick={state.reload} className="bg-white/10 border border-white/10 px-4 py-2 rounded-full font-semibold text-xs hover:bg-white/20 transition">
              &#128260; Refresh
            </button>
            <button onClick={onTranslate} className="bg-white/10 border border-white/10 px-4 py-2 rounded-full font-semibold text-xs hover:bg-white/20 transition">
              &#127760; Read in another language
            </button>
          </div>
        </>
      )}
    </div>
  );
}

// A) your HOME location, saved in your profile
function HomeSummary({ selectedLang, onTranslate }) {
  const navigate = useNavigate();
  const loggedIn = isLoggedIn();
  const state = useSummary(loggedIn ? { url: `${SERVER_URL}/api/summary?mine=true` } : null);

  const noCity = loggedIn && state.data && state.data.hasCity === false;

  let empty = null;
  if (!loggedIn) {
    empty = (
      <div className="bg-cyan-500/10 border border-cyan-500/20 rounded-2xl p-4 flex items-center justify-between gap-3 flex-wrap">
        <p className="text-cyan-200 text-sm">Log in and save a home city to see this summary.</p>
        <button onClick={() => navigate('/login')} className="bg-gradient-to-r from-cyan-500 to-blue-600 px-5 py-2 rounded-full text-sm font-bold hover:scale-105 transition">
          Log in
        </button>
      </div>
    );
  } else if (noCity) {
    empty = (
      <div className="bg-yellow-500/10 border border-yellow-500/20 rounded-2xl p-4 flex items-center justify-between gap-3 flex-wrap">
        <p className="text-yellow-200 text-sm">You have not saved a home city yet. Choose one in your profile.</p>
        <button onClick={() => navigate('/profile')} className="bg-yellow-500/20 text-yellow-200 px-5 py-2 rounded-full text-sm font-bold hover:bg-yellow-500/30 transition">
          Set home city
        </button>
      </div>
    );
  }

  const header = (
    <p className="text-gray-400 text-sm">
      &#127968; {state.data && !noCity ? state.data.area : 'Your saved home location'}
      {state.data && !noCity && state.data.count > 0 && ` \u00B7 ${state.data.count} incident${state.data.count === 1 ? '' : 's'} \u00B7 ${state.data.window}`}
      <span className="text-gray-500"> &middot; stays the same until you change it</span>
    </p>
  );

  return (
    <SummaryCard
      title="Your Normal Location Summary"
      tag="&#127968; HOME LOCATION"
      header={header}
      state={state}
      empty={empty}
      selectedLang={selectedLang}
      onTranslate={onTranslate}
    />
  );
}

// B) your LIVE location, from this device (never saved on the server)
function LiveSummary({ selectedLang, onTranslate }) {
  const [live, setLive] = useState(getLiveLocation());
  const [level, setLevel] = useState('near');   // 'near' (within a radius) | 'area' | 'city'
  const [radius, setRadius] = useState(getRadius());

  useEffect(() => {
    const update = () => {
      setLive(getLiveLocation());
      setLevel('near');
    };
    window.addEventListener(LOCATION_EVENT, update);
    return () => window.removeEventListener(LOCATION_EVENT, update);
  }, []);

  const hasPoint = live && live.lat != null && live.lng != null;
  const effective = level === 'near' && !hasPoint ? 'area' : level;

  let spec = null;
  if (live) {
    if (effective === 'near') {
      spec = { url: `${SERVER_URL}/api/nearby/summary`, body: nearbyBody(live, radius) };
    } else {
      const place = effective === 'area' && live.area ? live.area : live.city;
      if (place && place.length >= 3) spec = { url: `${SERVER_URL}/api/summary?area=${encodeURIComponent(place)}` };
    }
  }
  const state = useSummary(spec);

  const pill = (active) =>
    `px-3 py-1 rounded-full text-xs font-semibold transition ${active ? 'bg-cyan-500 text-white' : 'bg-white/10 text-gray-300 hover:bg-white/20'}`;

  let empty = null;
  if (!live) {
    const choice = getLocationChoice();
    empty = (
      <div className="bg-cyan-500/10 border border-cyan-500/20 rounded-2xl p-4">
        <p className="text-cyan-200 text-sm">
          {choice === 'off'
            ? 'Live location is off. Turn it on, or choose a place, to see what is happening around you.'
            : 'Allow your location, or choose a place, to see what is happening around you.'}
        </p>
        <div className="flex flex-wrap gap-2 mt-3">
          <button onClick={() => window.dispatchEvent(new CustomEvent(REQUEST_GPS_EVENT))} className="bg-gradient-to-r from-cyan-500 to-blue-600 px-4 py-2 rounded-full text-sm font-bold hover:scale-105 transition">
            Use my location
          </button>
          <button onClick={() => window.dispatchEvent(new CustomEvent(REQUEST_PICK_EVENT))} className="bg-white/10 px-4 py-2 rounded-full text-sm font-semibold hover:bg-white/20 transition">
            Choose a place
          </button>
        </div>
      </div>
    );
  }

  const header = live ? (
    <div>
      <p className="text-gray-300 text-sm">&#128205; {labelFor(live)}</p>
      <p className="text-gray-500 text-xs mt-0.5">
        {live.source === 'gps' ? `From your device \u00B7 updated ${describeAge(live.at)}` : 'Chosen by you, not from GPS'}
        {live.source === 'gps' && ` \u00B7 approx. ${live.lat}, ${live.lng}`}
        {' \u00B7 only you can see this'}
      </p>

      <div className="flex flex-wrap gap-2 mt-3">
        {hasPoint && (
          <button onClick={() => setLevel('near')} className={pill(effective === 'near')}>
            Within {radius} km
          </button>
        )}
        {live.area && (
          <button onClick={() => setLevel('area')} className={pill(effective === 'area')}>
            {live.area}
          </button>
        )}
        <button onClick={() => setLevel('city')} className={pill(effective === 'city')}>
          Whole {live.city}
        </button>
      </div>

      {effective === 'near' && (
        <div className="flex flex-wrap items-center gap-2 mt-2">
          <span className="text-gray-500 text-xs">Distance:</span>
          {RADIUS_OPTIONS.map((km) => (
            <button
              key={km}
              onClick={() => {
                setRadius(km);
                saveRadius(km);
              }}
              className={pill(radius === km)}
            >
              {km} km
            </button>
          ))}
        </div>
      )}

      {live.source === 'gps' && <ArrivalEmailToggle />}
    </div>
  ) : (
    <p className="text-gray-400 text-sm">&#128205; Not using a live location right now</p>
  );

  let notice = null;
  if (live && state.data) {
    if (effective === 'near' && state.data.pendingLocation > 0) {
      notice = (
        <p className="text-gray-500 text-xs mt-2">
          {state.data.pendingLocation} report(s) in {live.city} are still being placed on the map, so they may not appear yet.
        </p>
      );
    }
    if (state.data.count === 0 && effective !== 'city') {
      notice = (
        <div className="mt-2">
          {notice}
          <button onClick={() => setLevel('city')} className="text-cyan-400 text-sm font-semibold hover:text-cyan-300 transition">
            Nothing reported here yet. Show all of {live.city} &rarr;
          </button>
        </div>
      );
    }
  }

  return (
    <SummaryCard
      title="Your Live Location Summary"
      tag="&#128225; LIVE LOCATION"
      header={header}
      state={state}
      empty={empty}
      notice={notice}
      selectedLang={selectedLang}
      onTranslate={onTranslate}
    />
  );
}

// Home page section: two summaries that work independently
function AreaSummary({ selectedLang, onTranslate }) {
  return (
    <section id="ai-summary-section" className="w-full px-6 lg:px-16 pb-20">
      <div className="max-w-5xl mx-auto grid gap-6">
        <HomeSummary selectedLang={selectedLang} onTranslate={onTranslate} />
        <LiveSummary selectedLang={selectedLang} onTranslate={onTranslate} />
      </div>
    </section>
  );
}

export default AreaSummary;