import { useState, useEffect } from 'react';
import { SERVER_URL } from '../services/postService';

const STATUS = {
  TRUSTED: { icon: '✅', label: 'Trusted', box: 'bg-green-500/10 border-green-500/30', text: 'text-green-400' },
  WAITING: { icon: '⏳', label: 'Waiting for confirmations', box: 'bg-yellow-500/10 border-yellow-500/30', text: 'text-yellow-300' },
  DUPLICATE: { icon: '🔁', label: 'Duplicate: no reward', box: 'bg-gray-500/10 border-gray-500/30', text: 'text-gray-300' },
  REJECTED: { icon: '❌', label: 'Denied by the community', box: 'bg-red-500/10 border-red-500/30', text: 'text-red-400' },
};

const shortDate = (d) =>
  d ? new Date(d).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' }) : '';

function AchievementsPanel() {
  const [me, setMe] = useState(null);
  const [toast, setToast] = useState('');

  useEffect(() => {
    const load = async () => {
      try {
        const res = await fetch(`${SERVER_URL}/api/rewards/me`, {
          headers: { Authorization: `Bearer ${localStorage.getItem('locallens_token')}` },
        });
        if (!res.ok) return;
        const data = await res.json();
        setMe(data);

        // celebrate badges that were unlocked since the last visit
        if (data.newlyEarned && data.newlyEarned.length > 0) {
          const names = data.achievements
            .filter((a) => data.newlyEarned.includes(a.id))
            .map((a) => `${a.emoji} ${a.name}`);
          setToast(`New badge${names.length > 1 ? 's' : ''} unlocked: ${names.join(', ')}`);
          setTimeout(() => setToast(''), 7000);
        }
      } catch (e) {
        // not logged in or backend offline: show nothing
      }
    };
    load();
  }, []);

  if (!me) return null;

  const isNew = (a) =>
    a.earned && a.earnedAt && Date.now() - new Date(a.earnedAt).getTime() < 48 * 60 * 60 * 1000;

  const s = me.summary || {};

  return (
    <div className="bg-white/5 border border-white/10 rounded-[35px] p-6 mb-8 backdrop-blur-xl">

      {toast && (
        <div className="mb-4 bg-gradient-to-r from-yellow-500/20 to-orange-500/20 border border-yellow-500/30 rounded-2xl px-4 py-3 text-sm font-semibold text-yellow-200">
          🎉 {toast}
        </div>
      )}

      <h3 className="text-xl font-black">🏅 My rewards</h3>
      <p className="text-gray-400 text-sm mt-1 mb-4">
        You earn points when the community trusts your reports and agrees with your votes.
      </p>

      {/* POINTS + LEVEL */}
      <div className="bg-black/20 rounded-2xl p-4 mb-5">
        <p className="text-3xl font-black">
          {me.points} <span className="text-base font-semibold text-cyan-300">points · {me.badge}</span>
        </p>
        <p className="text-gray-400 text-xs mt-1">Rank #{me.rank} of {me.totalUsers} members</p>
        <div className="w-full bg-white/10 rounded-full h-2 mt-3">
          <div
            className="bg-gradient-to-r from-cyan-500 to-purple-500 h-2 rounded-full transition-all"
            style={{ width: `${me.progressPercent}%` }}
          ></div>
        </div>
        <p className="text-gray-300 text-xs mt-2">
          {me.nextBadge ? `${me.pointsToNext} more points to reach ${me.nextBadge}` : 'You reached the highest level!'}
        </p>
        <p className="text-gray-400 text-xs mt-3">
          ✅ {s.trustedReports || 0} trusted · ⏳ {s.waitingReports || 0} waiting · 🔁 {s.duplicateReports || 0} duplicates
          · ✔️ {s.correctVotes || 0} correct votes · 🕐 {s.pendingVotes || 0} votes not decided yet
        </p>
      </div>

      {/* HOW YOU EARN */}
      <div className="bg-cyan-500/5 border border-cyan-500/10 rounded-2xl p-4 mb-5">
        <p className="text-sm font-semibold mb-2">How you earn</p>
        <ul className="space-y-1">
          {(me.rules || []).map((r) => (
            <li key={r.label} className="flex justify-between gap-3 text-xs text-gray-300">
              <span>{r.label}</span>
              <span className={r.points >= 0 ? 'text-green-400 font-bold' : 'text-red-400 font-bold'}>
                {r.points > 0 ? '+' : ''}{r.points}
              </span>
            </li>
          ))}
        </ul>
        <ul className="mt-3 space-y-1">
          {(me.notes || []).map((n) => (
            <li key={n} className="text-[11px] text-gray-400">• {n}</li>
          ))}
        </ul>
      </div>

      {/* MY REPORTS */}
      <p className="text-sm font-semibold mb-2">My reports</p>
      {(me.reports || []).length === 0 ? (
        <p className="text-gray-500 text-xs mb-5">
          You have not reported anything yet. Post what you see, and your neighbours can confirm it.
        </p>
      ) : (
        <div className="space-y-2 mb-5">
          {me.reports.map((r) => {
            const st = STATUS[r.status] || STATUS.WAITING;
            return (
              <div key={r.id} className={`rounded-2xl border p-3 ${st.box}`}>
                <div className="flex items-start justify-between gap-3">
                  <p className="text-sm text-white flex-1">{r.text}</p>
                  {r.status === 'TRUSTED' && <span className="text-green-400 font-black text-sm">+{r.points}</span>}
                  {r.status === 'REJECTED' && <span className="text-red-400 font-black text-sm">{r.points}</span>}
                </div>
                <p className={`text-xs mt-1 font-semibold ${st.text}`}>{st.icon} {st.label}</p>
                <p className="text-gray-400 text-[11px] mt-0.5">
                  📍 {r.area} · {shortDate(r.createdAt)} — {r.detail}
                </p>
                {r.status === 'WAITING' && (
                  <div className="w-full bg-white/10 rounded-full h-1.5 mt-2">
                    <div
                      className="bg-yellow-400 h-1.5 rounded-full"
                      style={{ width: `${Math.min(100, Math.round((r.confirmations / r.needed) * 100))}%` }}
                    ></div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* LEDGER */}
      <p className="text-sm font-semibold mb-2">Recent rewards</p>
      {(me.ledger || []).length === 0 ? (
        <p className="text-gray-500 text-xs mb-5">Nothing yet. Your first points arrive when a report of yours is confirmed.</p>
      ) : (
        <ul className="space-y-1 mb-5">
          {me.ledger.map((l, i) => (
            <li key={i} className="flex items-start justify-between gap-3 text-xs">
              <span className="text-gray-300">{l.text}</span>
              <span className={`font-bold whitespace-nowrap ${l.points >= 0 ? 'text-green-400' : 'text-red-400'}`}>
                {l.points > 0 ? '+' : ''}{l.points} {l.date ? `· ${shortDate(l.date)}` : ''}
              </span>
            </li>
          ))}
        </ul>
      )}

      {/* PERKS */}
      <p className="text-sm font-semibold mb-2">What your level unlocks</p>
      <ul className="space-y-1 mb-5">
        {me.perks.map((p) => (
          <li key={p.level} className={`text-xs flex gap-2 ${p.unlocked ? 'text-green-300' : 'text-gray-500'}`}>
            <span>{p.unlocked ? '🔓' : '🔒'}</span>
            <span>
              <span className="font-semibold">{p.badge} ({p.from}+ points):</span> {p.perk}
            </span>
          </li>
        ))}
      </ul>

      {/* BADGES */}
      <p className="text-sm font-semibold mb-2">
        Badges ({me.earnedCount} of {me.totalAchievements} unlocked)
      </p>
      <div className="grid grid-cols-2 md:grid-cols-3 gap-3">
        {me.achievements.map((a) => (
          <div
            key={a.id}
            className={`rounded-2xl p-3 border ${
              a.earned ? 'bg-yellow-500/10 border-yellow-500/30' : 'bg-black/20 border-white/5'
            }`}
          >
            <div className="flex items-center justify-between">
              <span className={`text-3xl ${a.earned ? '' : 'grayscale opacity-40'}`}>{a.emoji}</span>
              {isNew(a) && (
                <span className="bg-red-500 text-white text-[10px] font-bold px-2 py-0.5 rounded-full">NEW</span>
              )}
            </div>
            <p className={`text-sm font-bold mt-1 ${a.earned ? 'text-white' : 'text-gray-400'}`}>{a.name}</p>
            <p className="text-gray-500 text-[11px] mt-0.5">{a.description}</p>

            {a.earned ? (
              <p className="text-green-400 text-[11px] mt-2">
                ✅ Unlocked{a.earnedAt ? ` · ${shortDate(a.earnedAt)}` : ''}
              </p>
            ) : (
              <div className="mt-2">
                <div className="w-full bg-white/10 rounded-full h-1.5">
                  <div
                    className="bg-cyan-500 h-1.5 rounded-full"
                    style={{ width: `${Math.round((a.current / a.target) * 100)}%` }}
                  ></div>
                </div>
                <p className="text-gray-500 text-[11px] mt-1">{a.current} / {a.target}</p>
              </div>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}

export default AchievementsPanel;