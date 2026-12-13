import { useState, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { SERVER_URL } from '../services/postService';

function Stat({ label, value }) {
  return (
    <div className="bg-black/30 rounded-2xl px-3 py-3 text-center">
      <p className="text-xl font-black text-cyan-400">{value}</p>
      <p className="text-gray-400 text-[11px] mt-0.5">{label}</p>
    </div>
  );
}

// A member's PUBLIC profile. It never shows their email, their city or any private detail.
function MemberProfileModal({ memberId, onClose }) {
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    const load = async () => {
      try {
        const res = await fetch(`${SERVER_URL}/api/rewards/member/${memberId}`);
        const json = await res.json();
        if (!res.ok) throw new Error(json.error || 'Could not load this profile');
        setProfile(json);
      } catch (e) {
        setError(e.message);
      }
    };
    load();
  }, [memberId]);

  return createPortal(
    <div
      className="fixed inset-0 z-[400] bg-black/80 flex items-center justify-center p-4"
      onClick={onClose}
    >
      <div
        className="bg-[#0f172a] border border-white/10 rounded-3xl p-6 w-full max-w-md text-white max-h-[90vh] overflow-y-auto"
        onClick={(e) => e.stopPropagation()}
      >
        {error ? (
          <div className="text-center">
            <div className="text-4xl mb-2">👤</div>
            <p className="text-gray-300 text-sm">{error}</p>
            <p className="text-gray-500 text-xs mt-1">The account may have been removed.</p>
          </div>
        ) : !profile ? (
          <p className="text-gray-400 animate-pulse">Loading profile...</p>
        ) : (
          <>
            <div className="flex items-center gap-4">
              <div className="w-16 h-16 rounded-full bg-gradient-to-r from-cyan-500 to-blue-600 flex items-center justify-center text-2xl font-black">
                {(profile.name || '?').charAt(0).toUpperCase()}
              </div>
              <div>
                <h3 className="text-xl font-black">{profile.name}</h3>
                <p className="text-cyan-300 text-sm font-semibold">{profile.level}</p>
                <p className="text-gray-500 text-xs">Rank #{profile.rank} of {profile.totalMembers} members</p>
              </div>
            </div>

            <div className="grid grid-cols-3 gap-2 mt-5">
              <Stat label="Reports" value={profile.reports} />
              <Stat label="Trusted" value={profile.trustedReports} />
              <Stat label="Accuracy" value={profile.accuracy == null ? '–' : `${profile.accuracy}%`} />
              <Stat label="Correct votes" value={profile.correctVotes} />
              <Stat label="Comments" value={profile.comments} />
              <Stat label="Waiting" value={profile.waitingReports} />
            </div>
            <p className="text-gray-500 text-[11px] mt-2">
              Accuracy = trusted reports out of reports the community has decided on.
            </p>

            <p className="text-sm font-bold mt-5 mb-2">
              Badges ({(profile.achievements || []).length} of {profile.totalAchievements})
            </p>
            {(profile.achievements || []).length === 0 ? (
              <p className="text-gray-500 text-xs">No badges yet.</p>
            ) : (
              <div className="space-y-2">
                {profile.achievements.map((a) => (
                  <div key={a.name} className="flex items-start gap-3 bg-yellow-500/10 border border-yellow-500/20 rounded-2xl p-3">
                    <span className="text-2xl">{a.emoji}</span>
                    <div>
                      <p className="text-sm font-bold">{a.name}</p>
                      <p className="text-gray-400 text-xs">{a.description}</p>
                    </div>
                  </div>
                ))}
              </div>
            )}

            <p className="text-gray-500 text-[11px] mt-4">
              🔒 Email, city and private activity are never shown.
            </p>
          </>
        )}

        <button
          onClick={onClose}
          className="w-full mt-5 py-2 rounded-xl bg-white/10 text-sm hover:bg-white/20 transition"
        >
          Close
        </button>
      </div>
    </div>,
    document.body
  );
}

export default MemberProfileModal;