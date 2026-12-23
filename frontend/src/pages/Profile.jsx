import { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { getUser, isLoggedIn, logout } from '../services/authService';
import { getAllPosts, deletePost, saveMyCity } from '../services/postService';
import {
  getMyProfile,
  saveMyProfileSettings,
  uploadMyPicture,
  removeMyPicture,
  pictureSrc,
} from '../services/profileService';
import AchievementsPanel from '../components/AchievementsPanel';
import AlertSettings from '../components/AlertSettings';
import ModerationPanel from '../components/ModerationPanel';
import EvaluationPanel from '../components/EvaluationPanel';

const TONE_TEXT = {
  grey: 'text-gray-300',
  green: 'text-green-400',
  cyan: 'text-cyan-400',
  yellow: 'text-yellow-300',
  orange: 'text-orange-400',
};

const shortDate = (d) =>
  d ? new Date(d).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '';

function Profile() {
  const navigate = useNavigate();
  const fileRef = useRef(null);
  const [user, setUser] = useState(getUser());

  const [me, setMe] = useState(null);            // my public profile + settings from the server
  const [batch, setBatch] = useState('');
  const [showBatch, setShowBatch] = useState(true);
  const [showFullName, setShowFullName] = useState(false);
  const [savingProfile, setSavingProfile] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [notice, setNotice] = useState('');
  const [problem, setProblem] = useState('');

  const [editingCity, setEditingCity] = useState(false);
  const [cityInput, setCityInput] = useState((getUser()?.city || '').trim());
  const [cityMessage, setCityMessage] = useState('');

  const [myPosts, setMyPosts] = useState([]);
  const [loadingPosts, setLoadingPosts] = useState(true);

  useEffect(() => {
    if (!isLoggedIn()) {
      navigate('/login', { replace: true });
      return;
    }
    loadProfile();
    loadPosts();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const applyProfile = (p) => {
    setMe(p);
    setBatch(p.settings?.batchYear ? String(p.settings.batchYear) : '');
    setShowBatch(p.settings ? p.settings.showBatch : true);
    setShowFullName(p.settings ? p.settings.showFullName : false);
  };

  const loadProfile = async () => {
    try {
      applyProfile(await getMyProfile());
    } catch (e) {
      setProblem(e.message);
    }
  };

  const loadPosts = async () => {
    try {
      const all = await getAllPosts();
      const email = (getUser()?.email || '').toLowerCase();
      setMyPosts(all.filter((p) => (p.postedBy || '').toLowerCase() === email));
    } catch (e) {
      setMyPosts([]);
    } finally {
      setLoadingPosts(false);
    }
  };

  const flash = (text) => {
    setNotice(text);
    setProblem('');
    setTimeout(() => setNotice(''), 4000);
  };

  const saveProfile = async () => {
    setSavingProfile(true);
    setProblem('');
    try {
      applyProfile(await saveMyProfileSettings({ batchYear: batch.trim(), showBatch, showFullName }));
      flash('Your public profile was saved.');
    } catch (e) {
      setProblem(e.message);
    } finally {
      setSavingProfile(false);
    }
  };

  const onPickPicture = async (e) => {
    const file = e.target.files && e.target.files[0];
    e.target.value = '';
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      setProblem('The picture is too large (maximum 5 MB).');
      return;
    }
    setUploading(true);
    setProblem('');
    try {
      applyProfile(await uploadMyPicture(file));
      flash('Your profile picture was updated.');
    } catch (err) {
      setProblem(err.message);
    } finally {
      setUploading(false);
    }
  };

  const removePicture = async () => {
    setUploading(true);
    try {
      applyProfile(await removeMyPicture());
      flash('Your profile picture was removed.');
    } catch (err) {
      setProblem(err.message);
    } finally {
      setUploading(false);
    }
  };

  const saveCity = async () => {
    const city = cityInput.trim();
    if (!city) return;
    try {
      await saveMyCity(city);
      const updated = { ...getUser(), city };
      localStorage.setItem('locallens_user', JSON.stringify(updated));
      setUser(updated);
      setEditingCity(false);
      setCityMessage('City saved.');
      setTimeout(() => setCityMessage(''), 3000);
    } catch (e) {
      setCityMessage(e.message);
    }
  };

  const removePost = async (id) => {
    if (!window.confirm('Delete this report?')) return;
    try {
      await deletePost(id);
      await loadPosts();
      await loadProfile();
    } catch (e) {
      setProblem(e.message);
    }
  };

  const handleLogout = () => {
    logout();
    navigate('/');
  };

  const cred = me?.credibility;

  return (
    <div className="min-h-screen bg-[#030712] text-white">
      <div className="fixed top-[-120px] left-[-120px] w-[400px] h-[400px] bg-cyan-500/20 blur-[120px] rounded-full pointer-events-none"></div>
      <div className="fixed bottom-[-120px] right-[-120px] w-[400px] h-[400px] bg-purple-500/20 blur-[120px] rounded-full pointer-events-none"></div>

      <nav className="sticky top-0 z-50 backdrop-blur-2xl bg-black/30 border-b border-white/10">
        <div className="w-full px-6 lg:px-16 py-4 flex justify-between items-center">
          <button onClick={() => navigate('/')} className="text-cyan-400 hover:text-cyan-300 font-bold transition">
            &larr; Back
          </button>
          <h1 className="text-2xl font-black bg-gradient-to-r from-cyan-400 to-blue-500 text-transparent bg-clip-text">My Profile</h1>
          <button
            onClick={handleLogout}
            className="bg-red-500/20 text-red-400 px-4 py-2 rounded-full text-sm font-bold hover:bg-red-500/30 transition"
          >
            Logout
          </button>
        </div>
      </nav>

      <div className="relative max-w-4xl mx-auto px-6 py-8">

        {notice && <p className="bg-green-500/10 border border-green-500/30 text-green-300 text-sm rounded-2xl px-4 py-3 mb-4">{notice}</p>}
        {problem && <p className="bg-red-500/10 border border-red-500/30 text-red-300 text-sm rounded-2xl px-4 py-3 mb-4">{problem}</p>}

        {/* IDENTITY CARD */}
        <div className="bg-white/5 border border-white/10 rounded-[35px] p-6 mb-8 backdrop-blur-xl">
          <div className="flex flex-wrap items-center gap-5">
            <div className="relative">
              {me?.hasPicture ? (
                <img src={pictureSrc(me.pictureUrl)} alt="You" className="w-24 h-24 rounded-full object-cover border-2 border-cyan-400/60" />
              ) : (
                <div className="w-24 h-24 rounded-full bg-gradient-to-r from-cyan-500 to-blue-600 flex items-center justify-center text-4xl font-black">
                  {(user?.name || '?').charAt(0).toUpperCase()}
                </div>
              )}
            </div>

            <div className="flex-1 min-w-[220px]">
              <h2 className="text-2xl font-black">{user?.name}</h2>
              <p className="text-gray-400 text-sm">{user?.email}</p>
              <p className="text-gray-500 text-xs mt-0.5">Only you can see your email. Others see your public profile.</p>

              <div className="flex flex-wrap gap-2 mt-3">
                <input ref={fileRef} type="file" accept="image/png,image/jpeg,image/gif" onChange={onPickPicture} className="hidden" />
                <button
                  onClick={() => fileRef.current && fileRef.current.click()}
                  disabled={uploading}
                  className="bg-white/10 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-white/20 transition disabled:opacity-50"
                >
                  {uploading ? 'Please wait...' : me?.hasPicture ? 'Change picture' : 'Add a picture'}
                </button>
                {me?.hasPicture && (
                  <button onClick={removePicture} disabled={uploading} className="bg-red-500/10 text-red-300 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-red-500/20 transition disabled:opacity-50">
                    Remove picture
                  </button>
                )}
                {me && (
                  <button onClick={() => navigate(`/member/${me.memberId}`)} className="bg-cyan-500/20 text-cyan-300 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-cyan-500/30 transition">
                    View my public profile
                  </button>
                )}
              </div>
            </div>
          </div>

          {/* city */}
          <div className="mt-5 pt-4 border-t border-white/10">
            {editingCity ? (
              <div className="flex gap-2 flex-wrap">
                <input
                  type="text"
                  value={cityInput}
                  onChange={(e) => setCityInput(e.target.value)}
                  placeholder="Your city"
                  className="bg-white/5 border border-white/10 rounded-xl px-3 py-2 text-sm text-white focus:outline-none focus:border-cyan-400"
                />
                <button onClick={saveCity} className="text-cyan-400 text-sm font-bold">Save</button>
                <button onClick={() => setEditingCity(false)} className="text-gray-400 text-sm">Cancel</button>
              </div>
            ) : (
              <p className="text-sm text-gray-300">
                &#128205; Home city: <span className="text-white font-semibold">{user?.city || 'not set'}</span>{' '}
                <button onClick={() => setEditingCity(true)} className="text-cyan-400 text-xs font-semibold ml-1">edit</button>
                <span className="text-gray-500 text-xs"> (private: never shown on your public profile)</span>
              </p>
            )}
            {cityMessage && <p className="text-xs text-cyan-300 mt-1">{cityMessage}</p>}
          </div>
        </div>

        {/* CREDIBILITY AT A GLANCE */}
        {cred && (
          <div className="bg-white/5 border border-white/10 rounded-[35px] p-6 mb-8 backdrop-blur-xl">
            <div className="flex items-center justify-between gap-3 flex-wrap">
              <div>
                <p className="text-gray-400 text-xs uppercase tracking-wide">Your community credibility</p>
                <p className={`text-2xl font-black ${TONE_TEXT[cred.tone] || 'text-gray-300'}`}>
                  {cred.label}
                  {cred.score !== null && cred.score !== undefined && <span className="text-base text-gray-400"> &middot; {cred.score}/100</span>}
                </p>
              </div>
              <button onClick={() => navigate(`/member/${me.memberId}`)} className="text-cyan-400 text-sm font-semibold hover:text-cyan-300 transition">
                See how it is calculated &rarr;
              </button>
            </div>
            <p className="text-gray-400 text-sm mt-2">{cred.summary}</p>
          </div>
        )}

        {/* PUBLIC PROFILE SETTINGS */}
        <div className="bg-white/5 border border-white/10 rounded-[35px] p-6 mb-8 backdrop-blur-xl">
          <h3 className="text-xl font-black">Public profile settings</h3>
          <p className="text-gray-400 text-sm mt-1 mb-4">Choose what other members can see.</p>

          <label className="text-sm text-gray-300">Batch or graduation year (optional)</label>
          <input
            type="number"
            value={batch}
            onChange={(e) => setBatch(e.target.value)}
            placeholder="For example 2027"
            className="w-full mt-1 mb-3 bg-white/5 border border-white/10 rounded-xl px-3 py-2 text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400"
          />
          <label className="flex items-center gap-2 text-sm text-gray-300 mb-2">
            <input type="checkbox" checked={showBatch} onChange={() => setShowBatch(!showBatch)} /> Show my batch on my public profile
          </label>
          <label className="flex items-center gap-2 text-sm text-gray-300 mb-4">
            <input type="checkbox" checked={showFullName} onChange={() => setShowFullName(!showFullName)} /> Show my full name (otherwise only "First L.")
          </label>
          <button onClick={saveProfile} disabled={savingProfile} className="bg-gradient-to-r from-cyan-500 to-blue-600 px-6 py-2 rounded-xl text-sm font-bold hover:scale-105 transition disabled:opacity-50">
            {savingProfile ? 'Saving...' : 'Save'}
          </button>
        </div>

        <AchievementsPanel />
        <AlertSettings />
        <ModerationPanel />
        <EvaluationPanel />

        {/* MY POSTS */}
        <div className="bg-white/5 border border-white/10 rounded-[35px] p-6 backdrop-blur-xl">
          <h3 className="text-xl font-black mb-4">My posts ({myPosts.length})</h3>
          {loadingPosts ? (
            <p className="text-gray-400 animate-pulse">Loading...</p>
          ) : myPosts.length === 0 ? (
            <p className="text-gray-500 text-sm">You have not posted anything yet.</p>
          ) : (
            <div className="space-y-3">
              {myPosts.map((p) => (
                <div key={p.id} className="bg-black/20 rounded-2xl p-4">
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex-1">
                      <p className="text-sm font-semibold">{p.emoji} {p.category}</p>
                      <p className="text-white mt-1">{p.content}</p>
                      <p className="text-cyan-300 text-xs mt-1">&#128205; {p.area}</p>
                      <p className="text-gray-500 text-xs mt-1">{shortDate(p.createdAt)}</p>
                    </div>
                    <div className="flex gap-2">
                      <button onClick={() => navigate(`/edit/${p.id}`)} className="bg-white/10 px-3 py-1.5 rounded-full text-xs hover:bg-white/20 transition">Edit</button>
                      <button onClick={() => removePost(p.id)} className="bg-red-500/20 text-red-400 px-3 py-1.5 rounded-full text-xs hover:bg-red-500/30 transition">Delete</button>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default Profile;