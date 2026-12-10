import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { SERVER_URL } from '../services/postService';

function AlertSettings() {
  const navigate = useNavigate();

  const [prefs, setPrefs] = useState(null);
  const [history, setHistory] = useState([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const headers = () => ({
    'Content-Type': 'application/json',
    Authorization: `Bearer ${localStorage.getItem('locallens_token')}`,
  });

  useEffect(() => {
    const load = async () => {
      try {
        const p = await fetch(`${SERVER_URL}/api/alerts/preferences`, { headers: headers() });
        if (p.ok) setPrefs(await p.json());

        const h = await fetch(`${SERVER_URL}/api/alerts/history`, { headers: headers() });
        if (h.ok) setHistory(await h.json());
      } catch (e) {
        setError('Could not load alert settings');
      }
    };
    load();
  }, []);

  const toggle = async () => {
    setSaving(true);
    setError('');
    try {
      const res = await fetch(`${SERVER_URL}/api/alerts/preferences`, {
        method: 'PUT',
        headers: headers(),
        body: JSON.stringify({ enabled: !prefs.enabled }),
      });
      const json = await res.json();
      if (!res.ok) throw new Error(json.error || 'Could not save');
      setPrefs({ ...prefs, enabled: json.enabled });
    } catch (e) {
      setError(e.message);
    } finally {
      setSaving(false);
    }
  };

  if (!prefs) return null;

  return (
    <div className="bg-white/5 border border-white/10 rounded-[35px] p-6 mb-8 backdrop-blur-xl">
      <div className="flex items-center justify-between gap-4 flex-wrap">
        <div className="flex-1 min-w-[240px]">
          <h3 className="text-xl font-black">📧 Emergency email alerts</h3>
          {prefs.city ? (
            <p className="text-gray-400 text-sm mt-1">
              High-priority reports in <span className="text-cyan-300 font-semibold">{prefs.city}</span> that
              the AI finds genuine are emailed to <span className="text-gray-200">{prefs.email}</span>.
            </p>
          ) : (
            <p className="text-yellow-300 text-sm mt-1">
              Set your city above to receive alerts for your area.
            </p>
          )}
        </div>

        <button
          onClick={toggle}
          disabled={saving}
          className={`px-5 py-2 rounded-full text-sm font-bold transition disabled:opacity-50 ${
            prefs.enabled
              ? 'bg-green-500/20 text-green-400 border border-green-500/30 hover:bg-green-500/30'
              : 'bg-white/10 text-gray-300 border border-white/10 hover:bg-white/20'
          }`}
        >
          {prefs.enabled ? '✅ Alerts ON' : '🔕 Alerts OFF'}
        </button>
      </div>

      <ul className="text-gray-400 text-xs mt-3 space-y-1">
        <li>• Only high-priority reports that the AI finds genuine, from registered members.</li>
        <li>• At most {prefs.maxPerDay} alerts a day, and no repeat for the same kind of incident in the same place within 6 hours.</li>
        <li>• Community reports, not official confirmations. In danger, call 112.</li>
      </ul>

      {error && <p className="text-red-400 text-xs mt-2">{error}</p>}

      <div className="mt-4">
        <p className="text-sm font-semibold mb-2">Recent alerts sent to you</p>
        {history.length === 0 ? (
          <p className="text-gray-500 text-xs">None yet.</p>
        ) : (
          <ul className="space-y-1">
            {history.map((h) => (
              <li key={h.id} className="text-xs text-gray-300 flex justify-between gap-3">
                <span>🚨 {h.category} · {h.area}</span>
                <span className="text-gray-500">
                  {new Date(h.sentAt).toLocaleString('en-IN', {
                    day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit',
                  })}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>

      {!prefs.city && (
        <button onClick={() => navigate('/profile')} className="hidden"></button>
      )}
    </div>
  );
}

export default AlertSettings;