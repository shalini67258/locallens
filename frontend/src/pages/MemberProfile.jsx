import { useState, useEffect } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { getPublicProfile } from '../services/profileService';
import PublicProfile from '../components/PublicProfile';

function MemberProfile() {
  const { memberId } = useParams();
  const navigate = useNavigate();
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    setProfile(null);
    setError('');
    getPublicProfile(memberId).then(setProfile).catch((e) => setError(e.message));
  }, [memberId]);

  return (
    <div className="min-h-screen bg-[#030712] text-white">
      <div className="fixed top-[-120px] left-[-120px] w-[400px] h-[400px] bg-cyan-500/20 blur-[120px] rounded-full pointer-events-none"></div>
      <div className="fixed bottom-[-120px] right-[-120px] w-[400px] h-[400px] bg-purple-500/20 blur-[120px] rounded-full pointer-events-none"></div>

      <div className="relative max-w-2xl mx-auto px-6 py-8">
        <button onClick={() => navigate(-1)} className="text-cyan-400 hover:text-cyan-300 font-bold transition">
          &larr; Back
        </button>

        <div className="mt-5 bg-white/5 border border-white/10 rounded-[35px] p-6 backdrop-blur-xl">
          {error ? (
            <p className="text-gray-300 text-center py-10">{error}</p>
          ) : !profile ? (
            <p className="text-gray-400 animate-pulse text-center py-10">Loading profile...</p>
          ) : (
            <PublicProfile profile={profile} />
          )}
        </div>
      </div>
    </div>
  );
}

export default MemberProfile;