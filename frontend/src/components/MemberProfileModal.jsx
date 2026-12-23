import { useState, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { useNavigate } from 'react-router-dom';
import { getPublicProfile } from '../services/profileService';
import PublicProfile from './PublicProfile';

// opens when you click a reporter's name in the feed
function MemberProfileModal({ memberId, onClose }) {
  const navigate = useNavigate();
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    getPublicProfile(memberId).then(setProfile).catch((e) => setError(e.message));
  }, [memberId]);

  return createPortal(
    <div className="fixed inset-0 z-[400] bg-black/80 flex items-center justify-center p-4" onClick={onClose}>
      <div
        className="bg-[#0f172a] border border-white/10 rounded-3xl p-6 w-full max-w-lg text-white max-h-[90vh] overflow-y-auto"
        onClick={(e) => e.stopPropagation()}
      >
        {error ? (
          <div className="text-center">
            <p className="text-gray-300 text-sm">{error}</p>
            <p className="text-gray-500 text-xs mt-1">The account may have been removed.</p>
          </div>
        ) : !profile ? (
          <p className="text-gray-400 animate-pulse">Loading profile...</p>
        ) : (
          <PublicProfile profile={profile} />
        )}

        <div className="flex gap-2 mt-5">
          {profile && (
            <button
              onClick={() => navigate(`/member/${memberId}`)}
              className="flex-1 py-2 rounded-xl bg-cyan-500/20 text-cyan-300 text-sm font-semibold hover:bg-cyan-500/30 transition"
            >
              Open full page
            </button>
          )}
          <button onClick={onClose} className="flex-1 py-2 rounded-xl bg-white/10 text-sm hover:bg-white/20 transition">
            Close
          </button>
        </div>
      </div>
    </div>,
    document.body
  );
}

export default MemberProfileModal;