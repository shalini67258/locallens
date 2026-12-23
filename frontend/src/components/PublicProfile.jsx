import { useState } from 'react';
import { pictureSrc } from '../services/profileService';

const TONES = {
  grey: { text: 'text-gray-300', bar: 'bg-gray-500', box: 'bg-gray-500/10 border-gray-500/30' },
  green: { text: 'text-green-400', bar: 'bg-green-500', box: 'bg-green-500/10 border-green-500/30' },
  cyan: { text: 'text-cyan-400', bar: 'bg-cyan-500', box: 'bg-cyan-500/10 border-cyan-500/30' },
  yellow: { text: 'text-yellow-300', bar: 'bg-yellow-500', box: 'bg-yellow-500/10 border-yellow-500/30' },
  orange: { text: 'text-orange-400', bar: 'bg-orange-500', box: 'bg-orange-500/10 border-orange-500/30' },
};

const formatDate = (d) =>
  d ? new Date(d).toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' }) : 'Not recorded';

function Box({ label, value, hint }) {
  return (
    <div className="bg-black/30 rounded-2xl px-3 py-4 text-center">
      <p className="text-2xl font-black text-cyan-400">{value}</p>
      <p className="text-gray-300 text-xs mt-0.5">{label}</p>
      {hint && <p className="text-gray-500 text-[11px] mt-1">{hint}</p>}
    </div>
  );
}

// A member's PUBLIC profile. It never shows an email, a city or any private detail.
function PublicProfile({ profile }) {
  const [showParts, setShowParts] = useState(false);
  const [showRules, setShowRules] = useState(false);

  const c = profile.credibility;
  const tone = TONES[c.tone] || TONES.grey;
  const rated = c.score !== null && c.score !== undefined;
  const s = profile.stats;
  const progress = Math.min(100, Math.round((c.evidenceUnits / c.neededUnits) * 100));

  return (
    <div className="text-white">
      {/* HEADER */}
      <div className="flex items-center gap-4">
        {profile.hasPicture ? (
          <img
            src={pictureSrc(profile.pictureUrl)}
            alt={profile.name}
            className="w-20 h-20 rounded-full object-cover border-2 border-cyan-400/60"
          />
        ) : (
          <div className="w-20 h-20 rounded-full bg-gradient-to-r from-cyan-500 to-blue-600 flex items-center justify-center text-3xl font-black">
            {(profile.name || '?').charAt(0).toUpperCase()}
          </div>
        )}
        <div className="min-w-0">
          <h2 className="text-2xl font-black truncate">{profile.name}</h2>
          <div className="flex flex-wrap items-center gap-2 mt-1">
            {profile.batch && (
              <span className="bg-purple-500/20 text-purple-300 px-2 py-0.5 rounded-full text-xs font-semibold">
                &#127891; {profile.batch}
              </span>
            )}
            {profile.level && (
              <span className="bg-cyan-500/20 text-cyan-300 px-2 py-0.5 rounded-full text-xs font-semibold">{profile.level}</span>
            )}
            <span
              title={profile.verification}
              className="bg-green-500/20 text-green-400 px-2 py-0.5 rounded-full text-xs font-semibold"
            >
              &#10003; Email verified
            </span>
          </div>
          <p className="text-gray-400 text-xs mt-1">Member since {formatDate(profile.memberSince)}</p>
        </div>
      </div>

      {/* CREDIBILITY */}
      <div className={`mt-5 rounded-3xl border p-5 ${tone.box}`}>
        <div className="flex items-center justify-between gap-3">
          <div>
            <p className="text-gray-400 text-xs uppercase tracking-wide">Community credibility</p>
            <p className={`text-2xl font-black ${tone.text}`}>{c.label}</p>
          </div>
          <div className="text-right">
            {rated ? (
              <p className={`text-4xl font-black ${tone.text}`}>
                {c.score}
                <span className="text-base text-gray-400">/100</span>
              </p>
            ) : (
              <p className="text-gray-400 text-sm">
                {c.evidenceUnits} of {c.neededUnits}
                <br />
                needed
              </p>
            )}
          </div>
        </div>

        <div className="w-full bg-white/10 rounded-full h-3 mt-3">
          <div className={`${tone.bar} h-3 rounded-full transition-all`} style={{ width: `${rated ? c.score : progress}%` }}></div>
        </div>
        <p className="text-gray-300 text-sm mt-3">{c.summary}</p>
        <p className="text-gray-500 text-[11px] mt-2">
          This shows how neighbours responded to the member's reports. It is not a judgement of the person.
        </p>

        <div className="flex flex-wrap gap-4 mt-3">
          <button onClick={() => setShowParts(!showParts)} className="text-cyan-400 text-xs font-semibold hover:text-cyan-300 transition">
            {showParts ? 'Hide' : 'Show'} why this score
          </button>
          <button onClick={() => setShowRules(!showRules)} className="text-cyan-400 text-xs font-semibold hover:text-cyan-300 transition">
            {showRules ? 'Hide' : 'Show'} how credibility works
          </button>
        </div>

        {showParts && (
          <div className="mt-3 bg-black/30 rounded-2xl p-3">
            <p className="flex justify-between text-xs text-gray-300 mb-2">
              <span>Starting point (everyone)</span>
              <span className="font-bold">{c.base}</span>
            </p>
            <ul className="space-y-2">
              {c.parts.map((p) => (
                <li key={p.label} className="text-xs">
                  <p className="flex justify-between gap-3 text-gray-200">
                    <span>{p.label}</span>
                    <span className={`font-bold ${p.points > 0 ? 'text-green-400' : p.points < 0 ? 'text-red-400' : 'text-gray-500'}`}>
                      {p.points > 0 ? '+' : ''}
                      {p.points}
                    </span>
                  </p>
                  <p className="text-gray-500 mt-0.5">{p.explanation}</p>
                </li>
              ))}
            </ul>
            {!rated && <p className="text-gray-500 text-[11px] mt-3">The total is shown only after {c.neededUnits} decided reports or votes.</p>}
          </div>
        )}

        {showRules && (
          <ul className="mt-3 bg-black/30 rounded-2xl p-3 space-y-2">
            {c.rules.map((r, i) => (
              <li key={i} className="text-gray-300 text-xs">
                &bull; {r}
              </li>
            ))}
          </ul>
        )}
      </div>

      {/* CONTRIBUTION */}
      <p className="text-sm font-bold mt-6 mb-2">Contribution</p>
      <div className="grid grid-cols-2 gap-2">
        <Box label="Posts" value={s.posts} hint={`${s.firstReports} first reports`} />
        <Box label="Comments" value={s.comments} />
        <Box
          label="Votes received"
          value={s.votesReceived.total}
          hint={`${s.votesReceived.confirmations} confirmations, ${s.votesReceived.upvotes} upvotes`}
        />
        <Box label="Confirmed reports" value={s.trustedReports} hint={`${s.waitingReports} waiting`} />
      </div>
      <p className="text-gray-500 text-[11px] mt-2">
        {s.votesReceived.denials} denial(s) received &middot; {s.mergedReports} later report(s) of the same incident merged &middot; {s.votesCast} vote(s) cast
      </p>

      {/* BADGES */}
      <p className="text-sm font-bold mt-6 mb-2">Badges ({(profile.badges || []).length})</p>
      {(profile.badges || []).length === 0 ? (
        <p className="text-gray-500 text-xs">No badges yet.</p>
      ) : (
        <div className="grid sm:grid-cols-2 gap-2">
          {profile.badges.map((b) => (
            <div key={b.name} className="flex items-start gap-3 bg-yellow-500/10 border border-yellow-500/20 rounded-2xl p-3">
              <span className="text-2xl">{b.emoji}</span>
              <div>
                <p className="text-sm font-bold">{b.name}</p>
                <p className="text-gray-400 text-xs">{b.description}</p>
              </div>
            </div>
          ))}
        </div>
      )}

      <p className="text-gray-500 text-[11px] mt-5">
        &#128274; Email, city and private activity are never shown on a public profile.
      </p>
    </div>
  );
}

export default PublicProfile;