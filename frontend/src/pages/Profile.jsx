import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { getUser, isLoggedIn, logout } from '../services/authService';
import { getAllPosts, deletePost, saveMyCity } from '../services/postService';
import AchievementsPanel from '../components/AchievementsPanel';
import AlertSettings from '../components/AlertSettings';
import ModerationPanel from '../components/ModerationPanel';
import EvaluationPanel from '../components/EvaluationPanel';

function Profile() {
  const navigate = useNavigate();

  const [user, setUser] = useState(null);
  const [myPosts, setMyPosts] = useState([]);
  const [loading, setLoading] = useState(true);

  const [editingCity, setEditingCity] = useState(false);
  const [cityInput, setCityInput] = useState('');
  const [photoPreview, setPhotoPreview] = useState(localStorage.getItem('locallens_photo') || null);

  useEffect(() => {
    if (!isLoggedIn()) {
      navigate('/login');
      return;
    }
    setUser(getUser());
    fetchMyData();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const fetchMyData = async () => {
    try {
      const currentUser = getUser();
      const allPosts = await getAllPosts();
      setMyPosts(allPosts.filter(p => p.postedBy === currentUser.email));
    } catch (error) {
      console.error(error);
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async (id) => {
    if (!window.confirm('Delete this post?')) return;
    try {
      await deletePost(id);
      setMyPosts(myPosts.filter(p => p.id !== id));
    } catch (error) {
      alert(error.message);
    }
  };

  const saveCity = async () => {
    const city = cityInput.trim();
    if (!city) {
      alert('Please enter a city');
      return;
    }
    try {
      await saveMyCity(city); // saved in the database, so it survives logout/login
    } catch (error) {
      alert(error.message);
      return;
    }
    const updatedUser = { ...user, city };
    localStorage.setItem('locallens_user', JSON.stringify(updatedUser));
    setUser(updatedUser);
    setEditingCity(false);
  };

  const handlePhotoChange = (e) => {
    const file = e.target.files[0];
    if (!file) return;

    const reader = new FileReader();
    reader.onload = () => {
      setPhotoPreview(reader.result);
      try {
        localStorage.setItem('locallens_photo', reader.result);
      } catch (err) {
        alert('Photo is too large to save. Please choose a smaller image.');
      }
    };
    reader.readAsDataURL(file);
  };

  const colorMap = {
    red: "from-red-500/10 to-red-500/5 border-red-500/20",
    yellow: "from-yellow-500/10 to-yellow-500/5 border-yellow-500/20",
    green: "from-green-500/10 to-green-500/5 border-green-500/20",
    blue: "from-blue-500/10 to-blue-500/5 border-blue-500/20"
  };

  if (!user) return null;

  return (
    <div className="min-h-screen bg-[#030712] text-white">
      <div className="fixed top-[-120px] left-[-120px] w-[400px] h-[400px] bg-cyan-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>
      <div className="fixed bottom-[-120px] right-[-120px] w-[400px] h-[400px] bg-purple-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>

      {/* NAVBAR */}
      <nav className="sticky top-0 z-50 backdrop-blur-2xl bg-black/30 border-b border-white/10">
        <div className="w-full px-6 lg:px-16 py-4 flex justify-between items-center">
          <button
            onClick={() => navigate('/')}
            className="text-cyan-400 hover:text-cyan-300 font-bold transition"
          >
            ← Back
          </button>
          <h1 className="text-2xl font-black bg-gradient-to-r from-cyan-400 to-blue-500 text-transparent bg-clip-text">
            👤 My Profile
          </h1>
          <button
            onClick={() => { logout(); navigate('/'); }}
            className="bg-red-500/20 text-red-400 px-4 py-2 rounded-full text-sm hover:bg-red-500/30 transition"
          >
            Logout
          </button>
        </div>
      </nav>

      <div className="w-full px-6 lg:px-16 py-8">

        {/* PROFILE CARD */}
        <div className="bg-white/5 border border-white/10 rounded-[35px] p-8 mb-8 backdrop-blur-xl">
          <div className="flex flex-wrap items-center gap-6">

            {/* PROFILE PHOTO */}
            <div className="relative">
              <div className="w-20 h-20 rounded-full bg-gradient-to-r from-cyan-500 to-blue-600 flex items-center justify-center text-3xl font-black overflow-hidden">
                {photoPreview ? (
                  <img src={photoPreview} alt="Profile" className="w-full h-full object-cover" />
                ) : (
                  user.name?.charAt(0).toUpperCase()
                )}
              </div>
              <label className="absolute bottom-0 right-0 bg-cyan-500 rounded-full w-7 h-7 flex items-center justify-center text-xs cursor-pointer hover:bg-cyan-600 transition">
                📷
                <input type="file" accept="image/*" onChange={handlePhotoChange} className="hidden" />
              </label>
            </div>

            {/* NAME, EMAIL, CITY */}
            <div className="flex-1">
              <h2 className="text-2xl font-black">{user.name}</h2>
              <p className="text-gray-400">{user.email}</p>

              <div className="flex items-center gap-2 mt-1">
                {editingCity ? (
                  <>
                    <input
                      type="text"
                      value={cityInput}
                      onChange={(e) => setCityInput(e.target.value)}
                      placeholder="Enter your city"
                      className="bg-white/5 border border-white/10 rounded-xl px-3 py-1 text-sm text-white focus:outline-none focus:border-cyan-400"
                    />
                    <button onClick={saveCity} className="text-cyan-400 text-sm font-bold">Save</button>
                  </>
                ) : (
                  <>
                    <p className="text-cyan-400 text-sm">📍 {user.city || 'Location not set'}</p>
                    <button
                      onClick={() => { setEditingCity(true); setCityInput(user.city || ''); }}
                      className="text-gray-400 text-xs hover:text-white"
                    >
                      ✏️ edit
                    </button>
                  </>
                )}
              </div>
            </div>
          </div>
        </div>

        {/* MY REWARDS: points, my reports, ledger, perks, badges */}
        <AchievementsPanel />

        {/* EMAIL ALERTS */}
        <AlertSettings />

        {/* ADMINS ONLY (nothing is shown to other members) */}
        <ModerationPanel />
        <EvaluationPanel />

        {/* MY POSTS */}
        <h3 className="text-xl font-black mb-4">📝 My Posts ({myPosts.length})</h3>

        {loading && <p className="text-gray-400">Loading...</p>}

        {!loading && myPosts.length === 0 && (
          <div className="text-center py-20 text-gray-400">
            <p>You haven't posted anything yet!</p>
            <button
              onClick={() => navigate('/post')}
              className="mt-4 bg-gradient-to-r from-cyan-500 to-blue-600 px-6 py-3 rounded-2xl font-bold text-white"
            >
              + Post Update
            </button>
          </div>
        )}

        {myPosts.map(post => (
          <div
            key={post.id}
            className={`bg-gradient-to-r ${colorMap[post.color] || colorMap.blue} border rounded-3xl p-5 mb-4`}
          >
            <div className="flex justify-between items-center mb-3">
              <span className="text-sm font-semibold">{post.emoji} {post.category}</span>
              <span className="text-gray-400 text-xs">
                {post.createdAt ? new Date(post.createdAt).toLocaleString('en-IN') : ''}
              </span>
            </div>

            <p className="text-white mb-3">{post.content}</p>

            <div className="flex items-center justify-between flex-wrap gap-2">
              <span className="text-cyan-300 text-sm">📍 {post.area}</span>
              <div className="flex gap-2 items-center">
                <button
                  onClick={() => navigate(`/edit/${post.id}`)}
                  className="bg-white/10 px-3 py-2 rounded-full text-xs hover:bg-white/20 transition"
                >
                  ✏️ Edit
                </button>
                <button
                  onClick={() => handleDelete(post.id)}
                  className="bg-red-500/20 text-red-400 px-3 py-2 rounded-full text-xs hover:bg-red-500/30 transition"
                >
                  🗑️ Delete
                </button>
                <span className="bg-green-500/10 text-green-400 px-3 py-2 rounded-full text-xs">
                  ✅ {post.confirmedCount || 0}
                </span>
                <span className="bg-red-500/10 text-red-400 px-3 py-2 rounded-full text-xs">
                  ❌ {post.deniedCount || 0}
                </span>
                <span className="bg-white/10 px-3 py-2 rounded-full text-xs">
                  👍 {post.upvotes}
                </span>
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

export default Profile;