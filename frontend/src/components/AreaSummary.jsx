import { useState, useEffect } from 'react';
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
import { RADIUS_OPTIONS, getRadius, setRadius as saveRadius } from '../services/nearbyService';
import { buildSpec, defaultLevel, levelsFor } from '../services/placeSummary';
import SummaryCard, { useSummary } from './SummaryCard';
import ArrivalEmailToggle from './ArrivalEmailToggle';
import LocationPicker from './LocationPicker';

const pill = (active) =>
  `px-3 py-1 rounded-full text-xs font-semibold transition ${active ? 'bg-cyan-500 text-white' : 'bg-white/10 text-gray-300 hover:bg-white/20'}`;

// the levels of one place, as buttons: Nearby, Area, Locality, City, District, State
function LevelChips({ place, level, onLevel, radius, onRadius }) {
  const levels = levelsFor(place);
  return (
    <div className="mt-3">
      <div className="flex flex-wrap gap-2">
        {levels.map((l) => (
          <button key={l.key} onClick={() => onLevel(l.key)} className={pill(level === l.key)}>
            {l.key === 'near' ? `Within ${radius} km` : l.label}
          </button>
        ))}
      </div>
      {level === 'near' && (
        <div className="flex flex-wrap items-center gap-2 mt-2">
          <span className="text-gray-500 text-xs">Distance:</span>
          {RADIUS_OPTIONS.map((km) => (
            <button key={km} onClick={() => onRadius(km)} className={pill(radius === km)}>
              {km} km
            </button>
          ))}
        </div>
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
  const [level, setLevel] = useState(() => (getLiveLocation() ? defaultLevel(getLiveLocation(), true) : 'city'));
  const [radius, setRadius] = useState(getRadius());

  useEffect(() => {
    const update = () => {
      const next = getLiveLocation();
      setLive(next);
      setLevel(next ? defaultLevel(next, true) : 'city');
    };
    window.addEventListener(LOCATION_EVENT, update);
    return () => window.removeEventListener(LOCATION_EVENT, update);
  }, []);

  const valid = live && levelsFor(live).some((l) => l.key === level);
  const effective = valid ? level : live ? defaultLevel(live, true) : 'city';
  const state = useSummary(live ? buildSpec(live, effective, radius) : null);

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
      <LevelChips
        place={live}
        level={effective}
        onLevel={setLevel}
        radius={radius}
        onRadius={(km) => {
          setRadius(km);
          saveRadius(km);
        }}
      />
      {live.source === 'gps' && <ArrivalEmailToggle />}
    </div>
  ) : (
    <p className="text-gray-400 text-sm">&#128205; Not using a live location right now</p>
  );

  let notice = null;
  if (live && state.data && effective === 'near' && state.data.pendingLocation > 0) {
    notice = (
      <p className="text-gray-500 text-xs mt-2">
        {state.data.pendingLocation} report(s) in {live.city} are still being placed on the map, so they may not appear yet.
      </p>
    );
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

// C) ANY place you search for: Magdoom Nagar, Jagadgirigutta, Hyderabad, Tirupati...
const EXPLORE_KEY = 'locallens_explore_place';

function ExploreSummary({ selectedLang, onTranslate }) {
  const [place, setPlace] = useState(() => {
    try {
      return JSON.parse(sessionStorage.getItem(EXPLORE_KEY) || 'null');
    } catch (e) {
      return null;
    }
  });
  const [level, setLevel] = useState(() => (place ? defaultLevel(place, false) : ''));
  const [radius, setRadius] = useState(getRadius());

  const choose = (p) => {
    setPlace(p);
    setLevel(defaultLevel(p, false));
    sessionStorage.setItem(EXPLORE_KEY, JSON.stringify(p));
  };

  const clear = () => {
    setPlace(null);
    setLevel('');
    sessionStorage.removeItem(EXPLORE_KEY);
  };

  const state = useSummary(place ? buildSpec(place, level, radius) : null);

  const header = (
    <div>
      <p className="text-gray-400 text-sm mb-2">Search a locality, city or district anywhere in India. You get a summary for exactly that place.</p>
      <LocationPicker placeholder="Search, for example Magdoom Nagar or Tirupati" onSelect={choose} />
      {place && (
        <div className="mt-3">
          <div className="flex items-center justify-between gap-3">
            <p className="text-gray-300 text-sm">&#128205; {labelFor(place)}</p>
            <button onClick={clear} className="text-gray-500 hover:text-gray-300 text-xs">Clear</button>
          </div>
          <LevelChips
            place={place}
            level={level}
            onLevel={setLevel}
            radius={radius}
            onRadius={(km) => {
              setRadius(km);
              saveRadius(km);
            }}
          />
        </div>
      )}
    </div>
  );

  const empty = place ? null : (
    <p className="text-gray-500 text-sm">Pick a place above to see its summary. Nothing is shown until you choose one.</p>
  );

  return (
    <SummaryCard
      title="Summary for any place"
      tag="&#128270; EXPLORE"
      header={header}
      state={state}
      empty={empty}
      selectedLang={selectedLang}
      onTranslate={onTranslate}
    />
  );
}

// Home page section: three summaries that work independently
function AreaSummary({ selectedLang, onTranslate }) {
  return (
    <section id="ai-summary-section" className="w-full px-6 lg:px-16 pb-20">
      <div className="max-w-5xl mx-auto grid gap-6">
        <HomeSummary selectedLang={selectedLang} onTranslate={onTranslate} />
        <LiveSummary selectedLang={selectedLang} onTranslate={onTranslate} />
        <ExploreSummary selectedLang={selectedLang} onTranslate={onTranslate} />
      </div>
    </section>
  );
}

export default AreaSummary;