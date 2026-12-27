import { useState, useEffect } from 'react';
import { isLoggedIn } from '../services/authService';
import { getNearbyPrefs, saveNearbyPrefs } from '../services/nearbyService';

// "Email me a summary when I arrive in a new city" (logged-in members only)
function ArrivalEmailToggle() {
  const [on, setOn] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isLoggedIn()) return;
    getNearbyPrefs()
      .then((p) => setOn(p.arrivalEmails))
      .catch(() => setOn(null));
  }, []);

  if (!isLoggedIn() || on === null) return null;

  const toggle = async () => {
    setBusy(true);
    setError('');
    try {
      const p = await saveNearbyPrefs(!on);
      setOn(p.arrivalEmails);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="mt-3">
      <label className="flex items-center gap-2 text-xs text-gray-300">
        <input type="checkbox" checked={on} onChange={toggle} disabled={busy} />
        &#128231; Email me a summary when I arrive in a new city
      </label>
      {error && <p className="text-red-400 text-xs mt-1">{error}</p>}
    </div>
  );
}

export default ArrivalEmailToggle;