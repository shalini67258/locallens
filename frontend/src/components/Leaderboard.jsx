import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { SERVER_URL } from '../services/postService';
import { getUser, isLoggedIn } from '../services/authService';

const MEDALS = ['🥇', '🥈', '🥉'];

function Leaderboard() {
  const navigate = useNavigate();
  const city = isLoggedIn() ? (getUser()?.city || '').trim() : '';

  const [scope, setScope] = useState('all');   // 'all' | 'city'
  const [data, setData] = useState(null);
  const [me, setMe] = useState(null);
  const [loading, setLoading] = useState(true);
  const [showRules, setShowRules] = useState(false);

  const authHeaders = () => {
    const token = localStorage.getItem('locallens_token');
    return token ? { Authorization: `Bearer ${token}` } : {};
  };

  // the table
  useEffect(() => {
    const load = async () => {
      setLoading(true);
      try {
        const q = scope === 'city' && city ? `&city=${encodeURIComponent(city)}` : '';
        const res = await fetch(`${SERVER_URL}/api/rewards/leaderboard?limit=10${q}`, {
          headers: authHeaders(),
        });
        setData(await res.json());
      } catch (e) {
        setData(null);
      } finally {
        setLoading(false);
      }
    };
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scope]);

  // my own progress
  useEffect(() => {
    if (!isLoggedIn()) return;
    fetch(`${SERVER_URL}/api/rewards/me`, { headers: authHeaders() })
      .then((r) => (r.ok ? r.json() : null))
      .then(setMe)
      .catch(() => {});
  }, []);

  const entries = data?.entries || [];

  return (
    <section id="leaderboard" className="w-full px-6 lg:px-16 pb-20">
      <div className="max-w-5xl mx-auto">

        <div className="flex items-end justify-between flex-wrap gap-3 mb-4">
          <div>
            <h2 className="text-3xl font-black">🏆 Top Reporters</h2>
            <p className="text-gray-400 text-sm">
              Points go to reports that neighbours confirm, and to careful verifying. Repeating a report earns nothing.
            </p>
          </div>
          {city && (
            <div className="flex gap-2">
              <button
                onClick={() => setScope('all')}
                className={`px-4 py-2 rounded-full text-sm font-semibold transition ${
                  scope === 'all' ? 'bg-cyan-500 text-white' : 'bg-white/10 text-gray-300 hover:bg-white/20'
                }`}
              >
                🇮🇳 All India
              </button>
              <button
                onClick={() => setScope('city')}
                className={`px-4 py-2 rounded-full text-sm font-semibold transition ${
                  scope === 'city' ? 'bg-cyan-500 text-white' : 'bg-white/10 text-gray-300 hover:bg-white/20'
                }`}
              >
                📍 {city}
              </button>
            </div>
          )}
        </div>

        {/* MY PROGRESS */}
        {isLoggedIn() ? (
          me && !me.error && (
            <div className="bg-gradient-to-r from-cyan-500/10 to-purple-500/10 border border-cyan-500/20 rounded-3xl p-5 mb-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <p className="text-gray-400 text-xs">Your progress</p>
                  <p className="text-2xl font-black">
                    {me.points} points <span className="text-base font-semibold text-cyan-300">· {me.badge}</span>
                  </p>
                  <p className="text-gray-400 text-xs mt-1">
                    Rank #{me.rank} of {me.totalUsers} members · ✅ {me.summary?.trustedReports || 0} trusted reports · 🏅 {me.earnedCount}/{me.totalAchievements} badges
                  </p>
                </div>
                <div className="flex-1 min-w-[220px]">
                  <div className="w-full bg-white/10 rounded-full h-2">
                    <div
                      className="bg-gradient-to-r from-cyan-500 to-purple-500 h-2 rounded-full transition-all"
                      style={{ width: `${me.progressPercent}%` }}
                    ></div>
                  </div>
                  <p className="text-gray-300 text-xs mt-2">
                    {me.nextBadge
                      ? `${me.pointsToNext} more points to reach ${me.nextBadge}`
                      : 'You have reached the highest level!'}
                  </p>
                  <button
                    onClick={() => navigate('/profile')}
                    className="text-cyan-400 text-xs font-semibold mt-1 hover:text-cyan-300 transition"
                  >
                    See my reports and rewards →
                  </button>
                </div>
              </div>
            </div>
          )
        ) : (
          <div className="bg-white/5 border border-white/10 rounded-3xl p-4 mb-4 flex items-center justify-between gap-3 flex-wrap">
            <p className="text-gray-300 text-sm">Login to earn points, unlock badges and see your rank.</p>
            <button
              onClick={() => navigate('/login')}
              className="bg-gradient-to-r from-cyan-500 to-blue-600 px-5 py-2 rounded-full text-sm font-bold hover:scale-105 transition"
            >
              🔐 Login
            </button>
          </div>
        )}

        {/* THE TABLE */}
        <div className="bg-white/5 border border-white/10 rounded-3xl overflow-hidden">
          {loading ? (
            <p className="text-gray-400 p-6 animate-pulse">Loading the leaderboard...</p>
          ) : entries.length === 0 ? (
            <div className="p-6 text-center">
              <p className="text-gray-300">No ranked reporters yet.</p>
              <p className="text-gray-500 text-sm mt-1">Be the first: report something real, and get 3 neighbours to confirm it.</p>
            </div>
          ) : (
            entries.map((e) => (
              <div
                key={e.rank + e.name}
                className={`flex items-center gap-4 px-5 py-3 border-b border-white/5 last:border-0 ${
                  e.you ? 'bg-cyan-500/10' : ''
                }`}
              >
                <span className="w-8 text-center text-lg font-black">
                  {e.rank <= 3 ? MEDALS[e.rank - 1] : `#${e.rank}`}
                </span>
                <div className="flex-1 min-w-0">
                  <p className="font-semibold truncate">
                    {e.name} {e.you && <span className="text-cyan-400 text-xs">(you)</span>}
                    {e.badges && e.badges.length > 0 && <span className="ml-2">{e.badges.join('')}</span>}
                  </p>
                  <p className="text-gray-400 text-xs truncate">
                    {e.badge}{e.city ? ` · 📍 ${e.city}` : ''} · ✅ {e.trustedReports} trusted report{e.trustedReports === 1 ? '' : 's'}
                  </p>
                </div>
                <span className="text-cyan-400 font-black">{e.points} pts</span>
              </div>
            ))
          )}
        </div>

        {/* HOW POINTS WORK */}
        <button
          onClick={() => setShowRules(!showRules)}
          className="mt-3 text-cyan-400 text-sm font-semibold hover:text-cyan-300 transition"
        >
          {showRules ? 'Hide' : 'How do points, badges and levels work?'}
        </button>

        {showRules && data && (
          <div className="mt-3 grid md:grid-cols-2 gap-4">
            <div className="bg-white/5 border border-white/10 rounded-2xl p-4">
              <p className="font-bold text-sm mb-2">Earning points</p>
              <ul className="space-y-1">
                {(data.rules || []).map((r) => (
                  <li key={r.label} className="flex justify-between gap-3 text-xs text-gray-300">
                    <span>{r.label}</span>
                    <span className={r.points >= 0 ? 'text-green-400 font-bold' : 'text-red-400 font-bold'}>
                      {r.points > 0 ? '+' : ''}{r.points}
                    </span>
                  </li>
                ))}
              </ul>
              <ul className="mt-3 space-y-1">
                {(data.notes || []).map((n) => (
                  <li key={n} className="text-[11px] text-gray-400">• {n}</li>
                ))}
              </ul>
            </div>

            <div className="bg-white/5 border border-white/10 rounded-2xl p-4">
              <p className="font-bold text-sm mb-2">Levels</p>
              <ul className="space-y-1">
                {(data.badges || []).map((b) => (
                  <li key={b.name} className="flex justify-between gap-3 text-xs text-gray-300">
                    <span>{b.name}</span>
                    <span className="text-gray-400">{b.from}+ points</span>
                  </li>
                ))}
              </ul>

              <p className="font-bold text-sm mt-4 mb-2">What levels unlock</p>
              <ul className="space-y-1">
                {(data.perks || []).map((p) => (
                  <li key={p.level} className="text-xs text-gray-300">
                    <span className="font-semibold">{p.badge}:</span> {p.perk}
                  </li>
                ))}
              </ul>
            </div>

            <div className="bg-white/5 border border-white/10 rounded-2xl p-4 md:col-span-2">
              <p className="font-bold text-sm mb-2">Achievement badges ({(data.achievements || []).length})</p>
              <div className="grid md:grid-cols-2 gap-x-6 gap-y-1">
                {(data.achievements || []).map((a) => (
                  <p key={a.name} className="text-xs text-gray-300">
                    {a.emoji} <span className="font-semibold">{a.name}:</span> <span className="text-gray-400">{a.description}</span>
                  </p>
                ))}
              </div>
            </div>
          </div>
        )}
      </div>
    </section>
  );
}

export default Leaderboard;