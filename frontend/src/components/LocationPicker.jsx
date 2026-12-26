import { useState, useEffect, useRef } from 'react';
import { searchPlaces } from '../services/locationService';

// Search a place by name and pick it. Used for the live view (when GPS is blocked) and for your home city.
function LocationPicker({ onSelect, placeholder = 'Search a city or area', initialText = '', autoFocus = false }) {
  const [text, setText] = useState(initialText);
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [open, setOpen] = useState(false);
  const justPicked = useRef(false);

  useEffect(() => {
    const q = text.trim();
    if (justPicked.current) {
      justPicked.current = false;
      return undefined;
    }
    if (q.length < 3) {
      setResults([]);
      setError('');
      return undefined;
    }

    const controller = new AbortController();
    const timer = setTimeout(async () => {
      setLoading(true);
      setError('');
      try {
        const found = await searchPlaces(q, controller.signal);
        setResults(found);
        setOpen(true);
        if (found.length === 0) setError('No place found. Try another spelling.');
      } catch (e) {
        if (e.name !== 'AbortError') setError('Could not search right now. Please try again.');
      } finally {
        setLoading(false);
      }
    }, 500);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [text]);

  const choose = (place) => {
    justPicked.current = true;
    setText(place.city || place.label);
    setResults([]);
    setOpen(false);
    setError('');
    onSelect(place);
  };

  return (
    <div className="relative">
      <input
        type="text"
        value={text}
        autoFocus={autoFocus}
        onChange={(e) => {
          setText(e.target.value);
          setOpen(true);
        }}
        placeholder={placeholder}
        className="w-full bg-white/5 border border-white/10 rounded-xl px-3 py-2 text-sm text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400"
      />
      {loading && <p className="text-gray-400 text-xs mt-1">Searching...</p>}
      {error && <p className="text-yellow-300 text-xs mt-1">{error}</p>}

      {open && results.length > 0 && (
        <ul className="absolute z-30 mt-1 w-full bg-[#0f172a] border border-white/10 rounded-xl overflow-hidden shadow-2xl">
          {results.map((p) => (
            <li key={p.label}>
              <button
                type="button"
                onClick={() => choose(p)}
                className="w-full text-left px-3 py-2 text-sm text-gray-200 hover:bg-white/10 transition"
              >
                {p.label}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export default LocationPicker;