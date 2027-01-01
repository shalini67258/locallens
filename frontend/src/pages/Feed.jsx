import { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  getMergedPosts,
  getAreaAlerts,
  fetchMyProfile,
  upvotePost,
  confirmPost,
  denyPost,
  deletePost,
  getComments,
  addComment
} from '../services/postService';
import { getUser, isLoggedIn } from '../services/authService';
import { getLiveCity } from '../services/locationService';
import EvidenceImage from '../components/EvidenceImage';
import ShareButton from '../components/ShareButton';
import FlagButton from '../components/FlagButton';
import MemberProfileModal from '../components/MemberProfileModal';
import jsPDF from 'jspdf';

const when = (d) =>
  new Date(d).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });

function Feed() {
  const navigate = useNavigate();

  const currentUserEmail = getUser()?.email;

  // is this card one of MY reports? (the server keeps only my own email in the list)
  const isMine = (post) =>
    isLoggedIn() &&
    !!currentUserEmail &&
    Array.isArray(post.reportedBy) &&
    post.reportedBy.some((e) => typeof e === 'string' && e.toLowerCase() === currentUserEmail.toLowerCase());

  // "last visit" is remembered per user (or per browser for guests). useRef keeps the value fixed for this whole visit.
  const lastSeenKey = `locallens_last_seen_${currentUserEmail || 'guest'}`;
  const lastSeenRef = useRef(localStorage.getItem(lastSeenKey));
  const firstVisit = !lastSeenRef.current;

  const [posts, setPosts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [selectedArea, setSelectedArea] = useState("All");
  const [search, setSearch] = useState("");
  const [showLanguages, setShowLanguages] = useState(false);
  const [selectedLang, setSelectedLang] = useState({ code: 'en', name: 'English', native: 'English' });
  const [langSearch, setLangSearch] = useState('');
  const [emergencyMode, setEmergencyMode] = useState(false);
  const [selectedCategory, setSelectedCategory] = useState('All');
  const [openComments, setOpenComments] = useState(null);
  const [commentsData, setCommentsData] = useState({});
  const [newComment, setNewComment] = useState('');
  const [myPostsOnly, setMyPostsOnly] = useState(false);
  const [visibleCount, setVisibleCount] = useState(10);
  const [profileId, setProfileId] = useState(null);   // which member's profile is open
  // /feed?post=123 opens ONE report (used by the links in the summaries)
  const [focusId, setFocusId] = useState(() => new URLSearchParams(window.location.search).get('post') || '');

  // TWO separate places: your HOME city (saved in your profile) and your LIVE city (this device, right now).
  // The scope switch chooses what the feed shows: 'home', 'live' or 'all'.
  const liveCity = getLiveCity();
  const [homeCity, setHomeCity] = useState(() => (isLoggedIn() ? (getUser()?.city || '').trim() : ''));
  const [scope, setScope] = useState(() =>
    liveCity ? 'live' : (isLoggedIn() && (getUser()?.city || '').trim() ? 'home' : 'all')
  );
  const userCity = scope === 'live' ? liveCity : scope === 'home' ? homeCity : '';
  const myCityOnly = scope !== 'all';
  const [alerts, setAlerts] = useState(null);
  const [alertsDismissed, setAlertsDismissed] = useState(false);

  const languages = [
    { code: 'en', name: 'English', native: 'English' },
    { code: 'hi', name: 'Hindi', native: 'हिंदी' },
    { code: 'te', name: 'Telugu', native: 'తెలుగు' },
    { code: 'ta', name: 'Tamil', native: 'தமிழ்' },
    { code: 'kn', name: 'Kannada', native: 'ಕನ್ನಡ' },
    { code: 'ml', name: 'Malayalam', native: 'മലയാളം' },
    { code: 'mr', name: 'Marathi', native: 'मराठी' },
    { code: 'gu', name: 'Gujarati', native: 'ગુજરાતી' },
    { code: 'pa', name: 'Punjabi', native: 'ਪੰਜਾਬੀ' },
    { code: 'bn', name: 'Bengali', native: 'বাংলা' },
    { code: 'or', name: 'Odia', native: 'ଓଡ଼ିଆ' },
    { code: 'as', name: 'Assamese', native: 'অসমীয়া' },
    { code: 'ur', name: 'Urdu', native: 'اردو' },
    { code: 'sa', name: 'Sanskrit', native: 'संस्कृतम्' },
    { code: 'ne', name: 'Nepali', native: 'नेपाली' },
    { code: 'sd', name: 'Sindhi', native: 'سنڌي' },
    { code: 'kok', name: 'Konkani', native: 'कोंकणी' },
    { code: 'mai', name: 'Maithili', native: 'मैथिली' },
    { code: 'mni', name: 'Manipuri', native: 'মৈতৈলোন্' },
    { code: 'sat', name: 'Santali', native: 'ᱥᱟᱱᱛᱟᱲᱤ' },
    { code: 'ks', name: 'Kashmiri', native: 'कॉशुर' },
    { code: 'doi', name: 'Dogri', native: 'डोगरी' },
  ];

  useEffect(() => {
    fetchPosts();
    initArea();
    const urlParams = new URLSearchParams(window.location.search);
    if (urlParams.get('emergency') === 'true') {
      setEmergencyMode(true);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // First load - shows the spinner
  const fetchPosts = async () => {
    try {
      setLoading(true);
      const data = await getMergedPosts();
      setPosts(data);
    } catch (error) {
      console.error('Error fetching posts:', error);
    } finally {
      setLoading(false);
    }
  };

  // Silent refresh - used after votes/comments so the trust % recalculates
  const refreshPosts = async () => {
    try {
      const data = await getMergedPosts();
      setPosts(data);
    } catch (error) {
      console.error('Error refreshing posts:', error);
    }
  };

  // Your HOME city comes from the database. Your live city is never copied into your profile.
  const initArea = async () => {
    let home = isLoggedIn() ? (getUser()?.city || '').trim() : '';

    if (isLoggedIn()) {
      try {
        const me = await fetchMyProfile();
        if (me && me.city && me.city.trim()) {
          home = me.city.trim();
          localStorage.setItem('locallens_user', JSON.stringify({ ...getUser(), city: home }));
        }
      } catch (error) {
        console.error('Could not sync city:', error);
      }
    }
    setHomeCity(home);
    if (!getLiveCity() && home) setScope('home');

    // "new reports since your last visit" for the place you are looking at first
    const city = getLiveCity() || home;
    if (!city) return;
    try {
      const data = await getAreaAlerts(city, lastSeenRef.current);
      setAlerts(data);
      if (data.serverTime) localStorage.setItem(lastSeenKey, data.serverTime);
    } catch (error) {
      console.error('Could not load alerts:', error);
    }
  };

  const pickScope = (next) => {
    setScope(next);
    setSelectedArea('All');
  };

  const handleConfirm = async (id) => {
    try {
      await confirmPost(id);
      await refreshPosts();
    } catch (error) {
      alert(error.message);
    }
  };

  const handleDeny = async (id) => {
    try {
      await denyPost(id);
      await refreshPosts();
    } catch (error) {
      alert(error.message);
    }
  };

  const handleUpvote = async (id) => {
    try {
      await upvotePost(id);
      await refreshPosts();
    } catch (error) {
      alert(error.message);
    }
  };

  // removes only YOUR report(s) in this card; the card stays if others reported the same incident
  const handleDelete = async (id) => {
    if (!window.confirm('Delete your report?')) return;
    try {
      await deletePost(id);
      await refreshPosts();
    } catch (error) {
      alert(error.message);
    }
  };

  const filteredLanguages = languages.filter(lang =>
    lang.name.toLowerCase().includes(langSearch.toLowerCase()) ||
    lang.native.includes(langSearch)
  );

  const handleLanguageSelect = (lang) => {
    setSelectedLang(lang);
    setShowLanguages(false);
    setLangSearch('');
    const select = document.querySelector('.goog-te-combo');
    if (select) {
      select.value = lang.code;
      select.dispatchEvent(new Event('change'));
    }
  };

  const toggleComments = async (postId) => {
    if (openComments === postId) {
      setOpenComments(null);
      return;
    }
    setOpenComments(postId);
    const data = await getComments(postId);
    setCommentsData(prev => ({ ...prev, [postId]: data }));
  };

  const handleAddComment = async (postId) => {
    if (!newComment.trim()) return;
    try {
      await addComment(postId, newComment.trim());
      setNewComment('');
      const data = await getComments(postId);
      setCommentsData(prev => ({ ...prev, [postId]: data }));
      await refreshPosts(); // comment sentiment changes the trust score
    } catch (error) {
      alert(error.message);
    }
  };

  // ---------- verdict style ----------
  const getVerdictStyle = (post) => {
    switch (post.verdict) {
      case 'Very Likely Happening': return { text: 'text-green-400', bar: 'bg-green-500', icon: '🟢' };
      case 'Likely Happening': return { text: 'text-cyan-400', bar: 'bg-cyan-500', icon: '🔵' };
      case 'Likely False': return { text: 'text-red-400', bar: 'bg-red-500', icon: '🔴' };
      case 'Unconfirmed': return { text: 'text-yellow-400', bar: 'bg-yellow-500', icon: '🟡' };
      default: return { text: 'text-gray-400', bar: 'bg-gray-500', icon: '⚪' };
    }
  };

  const colorMap = {
    red: "from-red-500/10 to-red-500/5 border-red-500/20",
    yellow: "from-yellow-500/10 to-yellow-500/5 border-yellow-500/20",
    green: "from-green-500/10 to-green-500/5 border-green-500/20",
    blue: "from-blue-500/10 to-blue-500/5 border-blue-500/20"
  };

  const badgeColorMap = {
    red: "bg-red-500/20 text-red-400",
    yellow: "bg-yellow-500/20 text-yellow-300",
    green: "bg-green-500/20 text-green-400",
    blue: "bg-blue-500/20 text-blue-400"
  };

  // ---------- area filtering ----------
  // "Hyderabad" matches "Jagathgiri Gutta, ..., Hyderabad, ..., Telangana, 500055, India"
  const cityKey = userCity.toLowerCase();
  const inUserCity = (post) => cityKey !== '' && post.area.toLowerCase().includes(cityKey);
  const cityFilterActive = myCityOnly && cityKey !== '';

  const matchedPosts = posts.filter(post => {
    const cityMatch = focusId ? true : (!cityFilterActive || inUserCity(post));
    const areaMatch = selectedArea === "All" || post.area === selectedArea;
    const searchMatch = search === "" ||
      post.area.toLowerCase().includes(search.toLowerCase()) ||
      post.content.toLowerCase().includes(search.toLowerCase()) ||
      post.category.toLowerCase().includes(search.toLowerCase());
    const categoryMatch = selectedCategory === "All" ||
      post.category === selectedCategory.replace(/[^a-zA-Z\s]/g, '').trim();
    const emergencyMatch = !emergencyMode || post.category === "Emergency";
    const myPostsMatch = !myPostsOnly || isMine(post);
    const focusMatch = !focusId || String(post.id) === focusId || (post.allIds || []).map(String).includes(focusId);
    return focusMatch && cityMatch && areaMatch && searchMatch && categoryMatch && emergencyMatch && myPostsMatch;
  });

  // reports from the chosen place come first (stable sort keeps newest-first inside each group)
  const filteredPosts = [...matchedPosts].sort(
    (a, b) => Number(inUserCity(b)) - Number(inUserCity(a))
  );

  const uniqueAreas = [
    "All",
    ...new Set(
      posts
        .filter(post => !cityFilterActive || inUserCity(post))
        .map(post => post.area)
    )
  ];

  const exportPDF = () => {
    const doc = new jsPDF();
    doc.setFontSize(18);
    doc.text('LocalLens - Area Report', 14, 20);
    doc.setFontSize(10);
    doc.text(`Generated: ${new Date().toLocaleString('en-IN')}`, 14, 28);
    doc.text(`Total Updates: ${filteredPosts.length}`, 14, 34);

    let y = 45;
    filteredPosts.forEach((post, i) => {
      if (y > 270) { doc.addPage(); y = 20; }
      doc.setFontSize(11);
      doc.text(`${i + 1}. [${post.category}] ${post.area}`, 14, y);
      y += 6;
      doc.setFontSize(9);
      const lines = doc.splitTextToSize(post.content, 180);
      doc.text(lines, 14, y);
      y += lines.length * 5 + 4;
      const date = post.createdAt ? new Date(post.createdAt).toLocaleDateString('en-IN') : '-';
      doc.text(
        `Posted: ${date} | Verdict: ${post.verdict || 'N/A'} (${post.trustScore ?? '-'}%) | Reports: ${post.reportCount || 1}`,
        14, y
      );
      y += 10;
    });

    doc.save('locallens-area-report.pdf');
  };

  const scopeButton = (active) =>
    `px-3 py-1.5 rounded-full font-bold text-xs transition ${
      active ? 'bg-cyan-500 text-white' : 'text-gray-300 hover:bg-white/10'
    }`;

  return (
    <div className="min-h-screen bg-[#030712] text-white">

      <div className="fixed top-[-120px] left-[-120px] w-[400px] h-[400px] bg-cyan-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>
      <div className="fixed bottom-[-120px] right-[-120px] w-[400px] h-[400px] bg-purple-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>

      {/* A MEMBER'S PUBLIC PROFILE */}
      {profileId && <MemberProfileModal memberId={profileId} onClose={() => setProfileId(null)} />}

      {/* LANGUAGE POPUP */}
      {showLanguages && (
        <div className="fixed inset-0 z-[100] flex items-center justify-center">
          <div
            className="absolute inset-0 bg-black/70 backdrop-blur-sm"
            onClick={() => setShowLanguages(false)}
          ></div>
          <div className="relative bg-[#0f172a] border border-white/10 rounded-[30px] p-6 w-full max-w-md mx-4 z-10 shadow-2xl">
            <h3 className="text-xl font-black mb-1">🇮🇳 Select Language</h3>
            <p className="text-gray-400 text-sm mb-4">All 22 official Indian languages</p>
            <input
              type="text"
              value={langSearch}
              onChange={(e) => setLangSearch(e.target.value)}
              placeholder="Search language..."
              autoFocus
              className="w-full bg-white/5 border border-white/10 rounded-2xl px-4 py-3 text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400 transition mb-4"
            />
            <div className="max-h-72 overflow-y-auto space-y-2 pr-1">
              {filteredLanguages.map(lang => (
                <button
                  key={lang.code}
                  onClick={() => handleLanguageSelect(lang)}
                  className={`w-full text-left px-4 py-3 rounded-2xl transition flex justify-between items-center
                    ${selectedLang.code === lang.code
                      ? 'bg-cyan-500/20 border border-cyan-400/50 text-white'
                      : 'bg-white/5 border border-white/5 text-gray-300 hover:bg-white/10'
                    }`}
                >
                  <span className="font-semibold">{lang.name}</span>
                  <span className="text-gray-400 text-sm">{lang.native}</span>
                </button>
              ))}
            </div>
            <button
              onClick={() => setShowLanguages(false)}
              className="w-full mt-4 py-3 rounded-2xl bg-white/5 text-gray-400 hover:bg-white/10 transition"
            >
              Close
            </button>
          </div>
        </div>
      )}

      {/* NAVBAR */}
      <nav className="sticky top-0 z-50 backdrop-blur-2xl bg-black/30 border-b border-white/10">
        <div className="w-full px-6 lg:px-16 py-4 flex justify-between items-center flex-wrap gap-2">
          <button
            onClick={() => navigate('/')}
            className="text-cyan-400 hover:text-cyan-300 font-bold transition"
          >
            ← Back
          </button>
          <h1 className="text-2xl font-black bg-gradient-to-r from-cyan-400 to-blue-500 text-transparent bg-clip-text">
            🌍 Live Feed
          </h1>
          <div className="flex items-center gap-2 flex-wrap">
            <button
              onClick={() => setShowLanguages(true)}
              className="bg-white/10 border border-white/10 px-3 py-2 rounded-full text-sm hover:bg-white/20 transition"
            >
              🌐 {selectedLang.native}
            </button>

            {/* which place? your saved HOME city, your LIVE city, or everywhere */}
            <div className="flex items-center rounded-full bg-white/10 p-1">
              {homeCity && (
                <button onClick={() => pickScope('home')} className={scopeButton(scope === 'home')} title="Your saved home city">
                  🏠 {homeCity}
                </button>
              )}
              {liveCity && (
                <button onClick={() => pickScope('live')} className={scopeButton(scope === 'live')} title="Where you are right now">
                  📍 {liveCity} · live
                </button>
              )}
              <button onClick={() => pickScope('all')} className={scopeButton(scope === 'all')} title="Every area">
                🌍 All
              </button>
            </div>

            <button
              onClick={() => setEmergencyMode(!emergencyMode)}
              className={`px-4 py-2 rounded-full font-bold text-sm transition ${
                emergencyMode
                  ? 'bg-red-500 text-white animate-pulse'
                  : 'bg-red-500/20 text-red-400 border border-red-500/30 hover:bg-red-500/30'
              }`}
            >
              🚨
            </button>
            {isLoggedIn() && (
              <button
                onClick={() => setMyPostsOnly(!myPostsOnly)}
                className={`px-4 py-2 rounded-full font-bold text-sm transition ${
                  myPostsOnly
                    ? 'bg-cyan-500 text-white'
                    : 'bg-white/10 text-gray-300 hover:bg-white/20'
                }`}
              >
                👤 Mine
              </button>
            )}
            <button
              onClick={() => navigate('/post')}
              className="bg-gradient-to-r from-cyan-500 to-blue-600 px-4 py-2 rounded-full font-bold text-sm hover:scale-105 transition"
            >
              + Post
            </button>
          </div>
        </div>
      </nav>

      <div className="w-full px-6 lg:px-16 py-6">

        {focusId && (
          <div className="rounded-2xl p-4 mb-4 border border-cyan-500/30 bg-cyan-500/10 flex items-center justify-between gap-3">
            <p className="text-cyan-200 text-sm">Showing the report you opened from a summary.</p>
            <button
              onClick={() => { setFocusId(''); navigate('/feed', { replace: true }); }}
              className="bg-cyan-500/20 text-cyan-200 px-4 py-2 rounded-full text-xs font-bold hover:bg-cyan-500/30 transition whitespace-nowrap"
            >
              Show all reports
            </button>
          </div>
        )}

        {/* NEW REPORTS (real count since your last visit) */}
        {alerts && !alertsDismissed && (
          <div className={`rounded-2xl p-4 mb-4 border ${
            alerts.newCount > 0 ? 'bg-cyan-500/10 border-cyan-500/30' : 'bg-white/5 border-white/10'
          }`}>
            <div className="flex items-start justify-between gap-3">
              <div className="flex-1">
                <h3 className="font-bold text-sm">
                  {alerts.newCount > 0
                    ? `🔔 ${alerts.newCount} new report${alerts.newCount > 1 ? 's' : ''} in ${alerts.city} ${firstVisit ? 'in the last 24 hours' : 'since your last visit'}`
                    : `✅ No new reports in ${alerts.city} ${firstVisit ? 'in the last 24 hours' : 'since your last visit'}`}
                </h3>

                {alerts.highCount > 0 && (
                  <p className="text-red-400 text-xs mt-1 font-semibold">
                    🔴 {alerts.highCount} high priority
                  </p>
                )}

                {alerts.latest?.length > 0 && (
                  <ul className="mt-2 space-y-1">
                    {alerts.latest.map(a => (
                      <li key={a.id} className="text-gray-300 text-xs">
                        {a.emoji} <span className="font-semibold">{a.category}</span> · {a.shortArea}
                        {a.severity === 'High' && <span className="text-red-400"> · High priority</span>}
                        <span className="text-gray-400"> — {a.content}</span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
              <button
                onClick={() => setAlertsDismissed(true)}
                className="text-gray-400 hover:text-white text-sm"
                title="Dismiss"
              >
                ✕
              </button>
            </div>
          </div>
        )}

        {/* no home city and no live location */}
        {isLoggedIn() && !homeCity && !liveCity && (
          <div className="rounded-2xl p-4 mb-4 border border-yellow-500/30 bg-yellow-500/10 flex items-center justify-between gap-3">
            <p className="text-yellow-300 text-sm">
              📍 Allow your location (bottom left) or choose a home city in your profile, to see your own area first.
            </p>
            <button
              onClick={() => navigate('/profile')}
              className="bg-yellow-500/20 text-yellow-300 px-4 py-2 rounded-full text-xs font-bold hover:bg-yellow-500/30 transition whitespace-nowrap"
            >
              Set city
            </button>
          </div>
        )}

        {/* SEARCH + EXPORT PDF */}
        <div className="flex gap-2 mb-4">
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="🔍 Search area, keyword or category..."
            className="flex-1 bg-white/5 border border-white/10 rounded-2xl px-5 py-3 text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400 transition"
          />
          <button
            onClick={exportPDF}
            className="bg-white/10 border border-white/10 px-4 py-3 rounded-2xl text-sm hover:bg-white/20 transition whitespace-nowrap"
          >
            📄 Export PDF
          </button>
        </div>

        {/* EMERGENCY MODE BANNER */}
        {emergencyMode && (
          <div className="bg-red-500/20 border border-red-500/40 rounded-2xl p-4 mb-4 animate-pulse">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-red-400 font-black text-lg">🚨 EMERGENCY MODE ACTIVE</h3>
                <p className="text-red-300 text-sm">Showing only emergency alerts!</p>
              </div>
              <button
                onClick={() => setEmergencyMode(false)}
                className="bg-red-500/30 text-red-300 px-4 py-2 rounded-full text-sm hover:bg-red-500/50 transition"
              >
                Exit ⬅️
              </button>
            </div>
          </div>
        )}

        {/* CATEGORY FILTER */}
        <div className="flex gap-2 overflow-x-auto pb-2 mb-4">
          {['All', '🚨 Emergency', '🚧 Traffic', '💧 Water', '🎉 Event', '⚡ Power Cut', '🏗️ Road Issue', '🌊 Flood'].map(cat => (
            <button
              key={cat}
              onClick={() => setSelectedCategory(cat)}
              className={`px-4 py-1 rounded-full text-sm whitespace-nowrap font-semibold transition
                ${selectedCategory === cat
                  ? cat === '🚨 Emergency'
                    ? 'bg-red-500 text-white'
                    : 'bg-gradient-to-r from-cyan-500 to-blue-600 text-white'
                  : 'bg-white/10 text-gray-300 hover:bg-white/20'
                }`}
            >
              {cat}
            </button>
          ))}
        </div>

        {/* AREA FILTERS */}
        <div className="flex gap-2 overflow-x-auto pb-2 mb-4">
          {uniqueAreas.map(area => (
            <button
              key={area}
              onClick={() => setSelectedArea(area)}
              className={`px-4 py-1 rounded-full text-sm whitespace-nowrap font-semibold transition
                ${selectedArea === area
                  ? 'bg-gradient-to-r from-cyan-500 to-blue-600 text-white'
                  : 'bg-white/10 text-gray-300 hover:bg-white/20'
                }`}
            >
              {area === "All" ? "🌍 All" : `📍 ${area}`}
            </button>
          ))}
        </div>

        <p className="text-gray-400 text-sm mb-6">
          {loading ? "Loading..." :
            filteredPosts.length === 0 ? "No updates found"
            : `Showing ${Math.min(visibleCount, filteredPosts.length)} of ${filteredPosts.length} update${filteredPosts.length > 1 ? 's' : ''}${cityFilterActive ? ` in ${userCity}` : ''}`
          }
        </p>

        {/* LOADING STATE */}
        {loading && (
          <div className="text-center py-20">
            <div className="text-6xl mb-4 animate-spin">⚡</div>
            <p className="text-gray-400">Loading updates...</p>
          </div>
        )}

        {/* EMPTY STATE */}
        {!loading && posts.length === 0 && (
          <div className="text-center py-32">
            <div className="text-7xl mb-6">📭</div>
            <h3 className="text-2xl font-black text-gray-300 mb-2">No updates yet!</h3>
            <p className="text-gray-500 mb-8">Be the first to post a local update!</p>
            <button
              onClick={() => navigate('/post')}
              className="bg-gradient-to-r from-cyan-500 to-blue-600 px-8 py-4 rounded-2xl font-bold hover:scale-105 transition"
            >
              + Post First Update
            </button>
          </div>
        )}

        {/* NO RESULTS */}
        {!loading && posts.length > 0 && filteredPosts.length === 0 && (
          <div className="text-center py-20">
            <div className="text-6xl mb-4">🔍</div>
            <h3 className="text-xl font-bold text-gray-400">
              {cityFilterActive ? `No updates in ${userCity} yet` : 'No updates found'}
            </h3>
            <div className="flex gap-3 justify-center flex-wrap mt-4">
              {cityFilterActive && (
                <button
                  onClick={() => pickScope('all')}
                  className="bg-cyan-500/20 text-cyan-300 px-6 py-2 rounded-full text-sm hover:bg-cyan-500/30 transition"
                >
                  🌍 Show all areas
                </button>
              )}
              <button
                onClick={() => { setSearch(""); setSelectedArea("All"); setSelectedCategory("All"); }}
                className="bg-white/10 px-6 py-2 rounded-full text-sm hover:bg-white/20 transition"
              >
                Clear Filters
              </button>
            </div>
          </div>
        )}

        {/* POST CARDS */}
        {!loading && filteredPosts.slice(0, visibleCount).map(post => {
          const isReporter = isMine(post);
          const verdictStyle = getVerdictStyle(post);
          const alreadyCommented = commentsData[post.id]?.comments?.some(c => c.mine);

          return (
            <div
              key={post.id}
              className={`bg-gradient-to-r ${colorMap[post.color] || colorMap.blue} border rounded-3xl p-5 mb-4 hover:scale-[1.01] transition`}
            >
              {/* BADGES ROW */}
              <div className="flex justify-between items-center gap-2">
                <div className="flex gap-2 flex-wrap">

                  <span className={`${badgeColorMap[post.color] || badgeColorMap.blue} px-3 py-1 rounded-full text-xs font-semibold`}>
                    {post.emoji} {post.category}
                  </span>

                  {post.credibility && (
                    <span className={`px-3 py-1 rounded-full text-xs font-semibold ${
                      post.credibility === 'Likely Real' ? 'bg-green-500/20 text-green-400'
                      : post.credibility === 'Less Likely' ? 'bg-yellow-500/20 text-yellow-400'
                      : post.credibility === 'Suspicious' ? 'bg-red-500/20 text-red-400'
                      : 'bg-gray-500/20 text-gray-400'
                    }`}>
                      {post.credibility === 'Likely Real' ? '✅ AI: Looks Genuine'
                       : post.credibility === 'Less Likely' ? '⚠️ AI: Less Likely'
                       : post.credibility === 'Suspicious' ? '🚩 AI: Suspicious'
                       : '❓ AI: Unverified'}
                    </span>
                  )}

                  {post.severity && post.severity !== 'Unrated' && (
                    <span className={`px-3 py-1 rounded-full text-xs font-semibold ${
                      post.severity === 'High' ? 'bg-red-500/20 text-red-400'
                      : post.severity === 'Low' ? 'bg-green-500/20 text-green-400'
                      : 'bg-yellow-500/20 text-yellow-400'
                    }`}>
                      {post.severity === 'High' ? '🔴 High Priority'
                       : post.severity === 'Low' ? '🟢 Low Priority'
                       : '🟡 Medium Priority'}
                    </span>
                  )}

                  {inUserCity(post) && (
                    <span className="px-3 py-1 rounded-full text-xs font-semibold bg-cyan-500/20 text-cyan-300">
                      {scope === 'live' ? '📍 Near you now' : '🏠 Your city'}
                    </span>
                  )}
                </div>

                {/* date AND time */}
                <span className="text-gray-400 text-xs text-right whitespace-nowrap">
                  {post.createdAt ? when(post.createdAt) : ''}
                </span>
              </div>

              <p className="text-white font-semibold text-lg mt-4">{post.content}</p>

              {/* PHOTO EVIDENCE + image check result */}
              <EvidenceImage post={post} />

              {/* flagged by several members */}
              {post.underReview && (
                <p className="mt-2 text-xs text-orange-300 bg-orange-500/10 border border-orange-500/20 rounded-xl px-3 py-2">
                  ⚠️ Several members flagged this report. It is under review, so treat it with caution.
                </p>
              )}

              {/* EVIDENCE PANEL: every number below is a real count */}
              {post.verdict && (
                <div className="mt-3 bg-black/20 rounded-2xl p-3">
                  <div className="flex items-center justify-between mb-1">
                    <span className={`text-sm font-bold ${verdictStyle.text}`}>
                      {verdictStyle.icon} {post.verdict}
                    </span>
                    <span className={`text-sm font-black ${verdictStyle.text}`}>{post.trustScore}%</span>
                  </div>
                  <div className="w-full bg-white/10 rounded-full h-2">
                    <div
                      className={`${verdictStyle.bar} h-2 rounded-full transition-all`}
                      style={{ width: `${post.trustScore}%` }}
                    ></div>
                  </div>
                  <p className="text-gray-300 text-xs mt-2">
                    👥 {post.reportCount} report{post.reportCount > 1 ? 's' : ''} · 👍 {post.confirmedCount || 0} confirmed · 👎 {post.deniedCount || 0} denied · 💬 {post.commentSupports || 0} support / {post.commentDisputes || 0} dispute
                  </p>
                  <p className="text-gray-500 text-xs mt-1">
                    Score = AI {post.trustBreakdown?.ai}/25 + Reporters {post.trustBreakdown?.reporters}/25 + Votes {post.trustBreakdown?.votes}/35 + Comments {post.trustBreakdown?.comments}/15
                  </p>
                </div>
              )}

              <div className="flex items-center mt-4">
                <div>
                  <span className="text-cyan-300 text-sm">📍 {post.area}</span>
                  {post.reportedBy && (
                    <div className="text-gray-500 text-xs mt-1">
                      <p>
                        👥 Reported by:{' '}
                        {(post.reporterInfo || []).map((r, i) => (
                          <span key={i}>
                            {i > 0 && ', '}
                            {r.memberId ? (
                              <button
                                onClick={() => setProfileId(r.memberId)}
                                title="See this member's profile"
                                className="text-cyan-300 hover:text-cyan-200 underline decoration-dotted"
                              >
                                {r.name}
                              </button>
                            ) : (
                              <span className="text-gray-300">{r.name}</span>
                            )}
                            {r.badge && <span title={r.badge}> {r.badge.split(' ')[0]}</span>}
                            {r.badges && r.badges.length > 0 && <span> {r.badges.join('')}</span>}
                          </span>
                        ))}
                      </p>

                      {post.persistence === 'Ongoing' && (
                        <p className="text-purple-300 font-semibold mt-1">
                          ⏳ Ongoing issue: this kind of problem usually lasts several days
                        </p>
                      )}

                      {post.reportCount > 1 && post.lastReportedAt && (
                        <p className="text-gray-400 mt-1">
                          🕒 First reported {when(post.createdAt)} · latest report {when(post.lastReportedAt)}
                        </p>
                      )}

                      {post.reportCount > 1 && (
                        <p className="text-orange-400 font-semibold mt-1">
                          🔁 {post.reportCount} members reported this incident. Their reports are merged into this one card, and only the first report earns rewards.
                        </p>
                      )}

                      {post.variants?.length > 0 && (
                        <ul className="text-gray-400 mt-1 space-y-0.5">
                          <li className="text-gray-500">Same incident, reported in different words:</li>
                          {post.variants.map((v, i) => (
                            <li key={i}>• "{v}"</li>
                          ))}
                        </ul>
                      )}
                    </div>
                  )}
                </div>

                <div className="ml-auto flex items-center gap-2 flex-wrap justify-end">
                  {isReporter && (
                    <button
                      onClick={() => handleDelete(post.id)}
                      className="bg-red-500/20 text-red-400 px-3 py-2 rounded-full hover:bg-red-500/30 transition text-xs"
                    >
                      🗑️ Delete
                    </button>
                  )}

                  <button
                    onClick={() => handleUpvote(post.id)}
                    disabled={isReporter}
                    title={isReporter ? 'You reported this - others verify it' : 'Upvote'}
                    className="bg-white/10 px-4 py-2 rounded-full hover:bg-white/20 transition text-sm disabled:opacity-40 disabled:cursor-not-allowed"
                  >
                    👍 {post.upvotes}
                  </button>

                  <ShareButton post={post} />
                  <FlagButton post={post} />
                </div>
              </div>

              {/* COMMUNITY VERIFICATION: one choice per user */}
              <div className="mt-3 flex flex-wrap items-center gap-3">
                <button
                  onClick={() => handleConfirm(post.id)}
                  disabled={isReporter}
                  title={isReporter ? 'You reported this - others verify it' : 'I can confirm this is happening'}
                  className="bg-green-500/20 text-green-400 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-green-500/30 transition disabled:opacity-40 disabled:cursor-not-allowed"
                >
                  ✅ Confirm ({post.confirmedCount || 0})
                </button>
                <button
                  onClick={() => handleDeny(post.id)}
                  disabled={isReporter}
                  title={isReporter ? 'You reported this - others verify it' : 'This is not happening'}
                  className="bg-red-500/20 text-red-400 px-3 py-1.5 rounded-full text-xs font-semibold hover:bg-red-500/30 transition disabled:opacity-40 disabled:cursor-not-allowed"
                >
                  ❌ Deny ({post.deniedCount || 0})
                </button>
                <span className="text-gray-500 text-xs">One vote per person</span>
              </div>

              {/* COMMENTS */}
              <button
                onClick={() => toggleComments(post.id)}
                className="mt-3 text-cyan-400 text-sm hover:text-cyan-300 transition"
              >
                💬 {openComments === post.id ? 'Hide Comments' : 'View Comments'}
              </button>

              {openComments === post.id && (
                <div className="mt-3 bg-black/20 rounded-2xl p-4">

                  {commentsData[post.id] && (
                    <div className="mb-3 text-sm">
                      <span className={`px-3 py-1 rounded-full font-semibold ${
                        commentsData[post.id].likelihood === 'More Likely Happened' ? 'bg-green-500/20 text-green-400'
                        : commentsData[post.id].likelihood === 'Less Likely Happened' ? 'bg-red-500/20 text-red-400'
                        : commentsData[post.id].likelihood === 'Unclear / Mixed Reports' ? 'bg-yellow-500/20 text-yellow-400'
                        : 'bg-gray-500/20 text-gray-400'
                      }`}>
                        {commentsData[post.id].likelihood}
                      </span>
                      <span className="text-gray-400 ml-2">
                        ({commentsData[post.id].supports} support, {commentsData[post.id].disputes} dispute)
                      </span>
                    </div>
                  )}

                  <div className="space-y-2 mb-3">
                    {commentsData[post.id]?.comments?.length === 0 && (
                      <p className="text-gray-500 text-sm">No comments yet.</p>
                    )}
                    {commentsData[post.id]?.comments?.map(c => (
                      <div key={c.id} className="bg-white/5 rounded-xl p-3">
                        <p className="text-white text-sm">{c.text}</p>
                        <div className="flex items-center gap-2 mt-1">
                          <span className="text-gray-500 text-xs">👤 {c.mine ? 'You' : 'Member'}</span>
                          <span className={`text-xs px-2 py-0.5 rounded-full ${
                            c.aiVerdict === 'Supports' ? 'bg-green-500/20 text-green-400'
                            : c.aiVerdict === 'Disputes' ? 'bg-red-500/20 text-red-400'
                            : 'bg-gray-500/20 text-gray-400'
                          }`}>
                            {c.aiVerdict === 'Supports' ? '✅ Supports' : c.aiVerdict === 'Disputes' ? '❌ Disputes' : '⚪ Neutral'}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>

                  {/* ONE comment per person */}
                  {!isLoggedIn() ? (
                    <button
                      onClick={() => navigate('/login')}
                      className="text-cyan-400 text-sm hover:text-cyan-300"
                    >
                      🔐 Login to comment
                    </button>
                  ) : isReporter ? (
                    <p className="text-gray-500 text-xs">You reported this — other people verify it.</p>
                  ) : alreadyCommented ? (
                    <p className="text-green-400 text-xs">✅ You've already commented on this report (one comment per person).</p>
                  ) : (
                    <div className="flex gap-2">
                      <input
                        type="text"
                        value={newComment}
                        onChange={(e) => setNewComment(e.target.value)}
                        maxLength={300}
                        placeholder="Add your one comment..."
                        className="flex-1 bg-white/5 border border-white/10 rounded-xl px-3 py-2 text-white text-sm placeholder-gray-500 focus:outline-none focus:border-cyan-400"
                      />
                      <button
                        onClick={() => handleAddComment(post.id)}
                        className="bg-cyan-500 px-4 py-2 rounded-xl text-sm font-bold hover:bg-cyan-600 transition"
                      >
                        Post
                      </button>
                    </div>
                  )}
                </div>
              )}
            </div>
          );
        })}

        {/* LOAD MORE */}
        {!loading && filteredPosts.length > visibleCount && (
          <button
            onClick={() => setVisibleCount(visibleCount + 10)}
            className="w-full bg-white/10 hover:bg-white/20 transition py-4 rounded-2xl font-bold mt-4"
          >
            Load More ({filteredPosts.length - visibleCount} remaining)
          </button>
        )}

      </div>
    </div>
  );
}

export default Feed;