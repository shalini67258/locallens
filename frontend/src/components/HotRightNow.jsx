import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { SERVER_URL } from '../services/postService';
import { getUser, isLoggedIn } from '../services/authService';

const VERDICT_COLORS = {
  'Very Likely Happening': 'bg-green-500/20 text-green-400',
  'Likely Happening': 'bg-cyan-500/20 text-cyan-400',
  'Unconfirmed': 'bg-yellow-500/20 text-yellow-400',
  'Awaiting Verification': 'bg-gray-500/20 text-gray-300',
};

function HotRightNow() {
  const navigate = useNavigate();
  const city = isLoggedIn() ? (getUser()?.city || '').trim() : '';

  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const load = async () => {
      try {
        const res = await fetch(`${SERVER_URL}/api/rewards/hot?city=${encodeURIComponent(city)}`);
        setItems(await res.json());
      } catch (e) {
        setItems([]);
      } finally {
        setLoading(false);
      }
    };
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <section className="w-full px-6 lg:px-16 pb-16">
      <div className="max-w-5xl mx-auto">
        <div className="flex items-end justify-between flex-wrap gap-2 mb-4">
          <div>
            <h2 className="text-3xl font-black">🔥 Hot Right Now</h2>
            <p className="text-gray-400 text-sm">
              Reports people are responding to in the last 24 hours{city ? ` in ${city}` : ''}.
            </p>
          </div>
          <button
            onClick={() => navigate('/feed')}
            className="text-cyan-400 text-sm font-semibold hover:text-cyan-300 transition"
          >
            Open live feed →
          </button>
        </div>

        {loading ? (
          <p className="text-gray-400 animate-pulse">Checking what's trending...</p>
        ) : items.length === 0 ? (
          <div className="bg-white/5 border border-white/10 rounded-3xl p-6 text-center">
            <p className="text-gray-300">Nothing is trending right now.</p>
            <p className="text-gray-500 text-sm mt-1">
              A report gets hot when several people report or confirm it. Post what you see and ask your neighbours to confirm.
            </p>
          </div>
        ) : (
          <div className="grid md:grid-cols-3 gap-4">
            {items.map((h) => (
              <div key={h.id} className="bg-gradient-to-br from-orange-500/10 to-red-500/5 border border-orange-500/20 rounded-3xl p-5">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-bold">{h.emoji} {h.category}</span>
                  <span className="text-orange-400 text-xs font-bold">🔥 {h.heat}</span>
                </div>
                <p className="text-cyan-300 text-xs mt-1">📍 {h.area}</p>
                <p className="text-white font-semibold mt-3">{h.content}</p>
                <div className="flex flex-wrap items-center gap-2 mt-3">
                  <span className={`px-2 py-0.5 rounded-full text-[11px] font-semibold ${VERDICT_COLORS[h.verdict] || VERDICT_COLORS['Awaiting Verification']}`}>
                    {h.verdict} · {h.trustScore}%
                  </span>
                  {h.severity === 'High' && <span className="text-red-400 text-[11px] font-semibold">🔴 High priority</span>}
                </div>
                <p className="text-gray-400 text-xs mt-2">
                  👥 {h.reportCount} report{h.reportCount > 1 ? 's' : ''} · ✅ {h.confirmedCount || 0} confirmed
                </p>
              </div>
            ))}
          </div>
        )}
      </div>
    </section>
  );
}

export default HotRightNow;