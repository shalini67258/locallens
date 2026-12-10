import { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { createPost, uploadPostImage, confirmPost, findSimilarReports } from '../services/postService';
import { isLoggedIn } from '../services/authService';

function PostCreate() {
  const navigate = useNavigate();

  const [voiceLang, setVoiceLang] = useState('en-IN');
  const [isListening, setIsListening] = useState(false);
  const [translating, setTranslating] = useState(false);

  // Photo evidence
  const [selectedImage, setSelectedImage] = useState(null);
  const [imagePreview, setImagePreview] = useState(null);
  const [imageSource, setImageSource] = useState(null); // 'camera' | 'gallery'
  const [showCamera, setShowCamera] = useState(false);
  const [cameraError, setCameraError] = useState('');
  const videoRef = useRef(null);
  const streamRef = useRef(null);

  const now = new Date();
  const timePosted = now.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' });
  const datePosted = now.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });

  const [area, setArea] = useState('');
  const [content, setContent] = useState('');
  const [category, setCategory] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [locationSearch, setLocationSearch] = useState('');
  const [locationSuggestions, setLocationSuggestions] = useState([]);
  const [loadingLocations, setLoadingLocations] = useState(false);

  // "this was already reported" check
  const [similar, setSimilar] = useState([]);
  const [dismissedIds, setDismissedIds] = useState([]);
  const [confirmedId, setConfirmedId] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [similarError, setSimilarError] = useState('');

  // Attach the camera stream to the <video> once the camera window is on screen
  useEffect(() => {
    if (showCamera && videoRef.current && streamRef.current) {
      videoRef.current.srcObject = streamRef.current;
      videoRef.current.play().catch(() => {});
    }
  }, [showCamera]);

  // Release the camera if the user leaves the page
  useEffect(() => {
    return () => {
      if (streamRef.current) streamRef.current.getTracks().forEach(t => t.stop());
    };
  }, []);

  // While you type: does a report of this incident already exist?
  useEffect(() => {
    setSimilarError('');
    if (!area || !category || content.trim().length < 15) {
      setSimilar([]);
      return undefined;
    }
    const timer = setTimeout(async () => {
      try {
        const data = await findSimilarReports(area, category, content.trim());
        setSimilar(data.matches || []);
      } catch (e) {
        setSimilar([]);
      }
    }, 700);
    return () => clearTimeout(timer);
  }, [area, category, content]);

  const visibleSimilar = similar.filter((m) => !dismissedIds.includes(m.id));

  const handleConfirmExisting = async (match) => {
    if (!isLoggedIn()) {
      navigate('/login');
      return;
    }
    setConfirming(true);
    setSimilarError('');
    try {
      await confirmPost(match.id);
      setConfirmedId(match.id);
      setTimeout(() => navigate('/feed'), 2200);
    } catch (e) {
      setSimilarError(e.message);
    } finally {
      setConfirming(false);
    }
  };

  const suggestions = {
    Emergency: [
      'Major power cut in this area, no electricity since morning!',
      'Road accident near main junction, traffic blocked!',
      'Building fire reported, residents please evacuate!',
      'Gas leak smell detected near colony gate!',
      'Medical emergency, ambulance needed urgently!',
      'Building collapse reported, please avoid the area!',
    ],
    Traffic: [
      'Heavy traffic jam near metro station, avoid if possible!',
      'Road under repair, use alternate route!',
      'Signal not working at main crossing!',
      'Waterlogging on main road causing traffic slowdown!',
      'VIP movement causing traffic diversion!',
      'Vehicle breakdown blocking one lane!',
    ],
    Water: [
      'No water supply since morning, please arrange!',
      'Water supply will be disrupted tomorrow 6AM to 12PM!',
      'Dirty water coming from taps, please check!',
      'Water leakage on main road, wastage happening!',
      'Water tanker not arrived as scheduled!',
      'Low water pressure since 2 days!',
    ],
    Event: [
      'Free health checkup camp tomorrow at community hall!',
      'Local food festival this weekend, everyone welcome!',
      'Cricket tournament starting Sunday at ground!',
      'Cultural program tonight at colony park!',
      'Blood donation camp organized this Saturday!',
      'Diwali mela starting next week at main ground!',
    ],
    'Power Cut': [
      'Power cut from 10AM to 2PM today for maintenance!',
      'Unexpected power cut since 3 hours, no update from TSSPDCL!',
      'Frequent power cuts happening past 3 days!',
      'Transformer issue causing power fluctuation!',
      'Scheduled power shutdown tomorrow for line work!',
      'Voltage fluctuation damaging appliances!',
    ],
    'Road Issue': [
      'Big pothole on main road, vehicles getting damaged!',
      'Road digging started, no diversion provided!',
      'Street lights not working since 1 week!',
      'Footpath blocked by construction material!',
      'Road completely waterlogged after rain!',
      'Speed breaker missing warning sign, accident risk!',
    ],
    Flood: [
      'Heavy waterlogging in colony after rain!',
      'Drain overflowing onto road, dangerous for vehicles!',
      'Underground drainage blocked, water entering homes!',
      'Low lying area flooded, residents need help!',
      'River water level rising, nearby homes at risk!',
      'Stormwater drain collapsed, road caved in!',
    ],
    Theft: [
      'Chain snatching reported near this area, stay alert!',
      'House break-in attempt last night, be cautious!',
      'Vehicle theft reported in this locality!',
      'Suspicious individuals loitering near homes!',
    ],
    Health: [
      'Dengue cases rising, please clear stagnant water!',
      'Mosquito fogging needed urgently in this area!',
      'Stray dog bite incidents increasing!',
      'Garbage causing health hazard, needs collection!',
    ],
    General: [
      'Stray dogs causing trouble near park, please take action!',
      'Garbage not collected since 3 days, smell unbearable!',
      'Street vendor blocking footpath near school!',
      'Illegal parking causing issues near hospital!',
      'Noise pollution from construction at night!',
      'Public toilet needs urgent cleaning!',
    ],
  };

  // FREE OpenStreetMap search - real places anywhere in India
  const handleLocationSearch = async (value) => {
    setLocationSearch(value);
    setArea(value);
    if (value.length > 2) {
      setLoadingLocations(true);
      try {
        const res = await fetch(
          `https://nominatim.openstreetmap.org/search?q=${encodeURIComponent(value)}&countrycodes=in&format=json&limit=6&addressdetails=1`
        );
        const data = await res.json();
        setLocationSuggestions(data);
      } catch {
        setLocationSuggestions([]);
      }
      setLoadingLocations(false);
    } else {
      setLocationSuggestions([]);
    }
  };

  // ---------------- PHOTO: LIVE CAMERA ----------------
  const openCamera = async () => {
    setCameraError('');
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      setCameraError('Camera is not supported in this browser.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' } },
        audio: false
      });
      streamRef.current = stream;
      setShowCamera(true);
    } catch (err) {
      setCameraError('Could not open the camera. Allow camera permission and try again.');
    }
  };

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach(t => t.stop());
      streamRef.current = null;
    }
    setShowCamera(false);
  };

  const capturePhoto = () => {
    const video = videoRef.current;
    if (!video || !video.videoWidth) return;

    const maxW = 1280;
    const scale = Math.min(1, maxW / video.videoWidth);
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(video.videoWidth * scale);
    canvas.height = Math.round(video.videoHeight * scale);
    canvas.getContext('2d').drawImage(video, 0, 0, canvas.width, canvas.height);

    canvas.toBlob((blob) => {
      if (!blob) return;
      const file = new File([blob], `capture_${Date.now()}.jpg`, { type: 'image/jpeg' });
      setSelectedImage(file);
      setImageSource('camera');
      setImagePreview(URL.createObjectURL(blob));
      stopCamera();
    }, 'image/jpeg', 0.85);
  };

  // ---------------- PHOTO: GALLERY (flagged as not live) ----------------
  const handleGallerySelect = (e) => {
    const file = e.target.files[0];
    if (!file) return;
    setSelectedImage(file);
    setImageSource('gallery');
    setImagePreview(URL.createObjectURL(file));
  };

  const removeImage = () => {
    if (imagePreview) URL.revokeObjectURL(imagePreview);
    setSelectedImage(null);
    setImagePreview(null);
    setImageSource(null);
  };

  // ---------------- VOICE ----------------
  const handleVoice = () => {
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;

    if (!SpeechRecognition) {
      alert('Voice not supported in this browser! Please use Google Chrome.');
      return;
    }

    if (isListening) {
      setIsListening(false);
      return;
    }

    navigator.mediaDevices?.getUserMedia({ audio: true })
      .then((stream) => {
        stream.getTracks().forEach(t => t.stop()); // permission granted, release the mic
        startRecognition(SpeechRecognition);
      })
      .catch(() => {
        alert('Microphone access denied! Click the 🔒 icon next to the URL bar and allow the microphone.');
      });
  };

  const startRecognition = (SpeechRecognition) => {
    const recognition = new SpeechRecognition();
    recognition.lang = voiceLang;
    recognition.continuous = false;
    recognition.interimResults = false;
    recognition.maxAlternatives = 1;

    recognition.onstart = () => setIsListening(true);

    recognition.onresult = async (event) => {
      const spokenText = event.results[0][0].transcript;
      setIsListening(false);

      const langCode = voiceLang.split('-')[0];
      if (langCode !== 'en') {
        setTranslating(true);
        try {
          const res = await fetch(
            `https://api.mymemory.translated.net/get?q=${encodeURIComponent(spokenText)}&langpair=${langCode}|en`
          );
          const data = await res.json();
          setContent(data.responseData.translatedText);
        } catch {
          setContent(spokenText);
        } finally {
          setTranslating(false);
        }
      } else {
        setContent(spokenText);
      }
    };

    recognition.onerror = (e) => {
      setIsListening(false);
      if (e.error === 'no-speech') alert('No speech detected. Speak clearly right after clicking the mic!');
      else if (e.error === 'audio-capture') alert('No microphone found on this device!');
      else if (e.error === 'not-allowed') alert('Microphone permission blocked. Allow it in your browser address bar and try again.');
      else if (e.error === 'network') alert('Network error. Voice recognition needs internet.');
      else alert('Could not hear clearly! Please try again.');
    };

    recognition.onend = () => setIsListening(false);

    try {
      recognition.start();
    } catch (err) {
      setIsListening(false);
      alert('Voice recognition is already running. Wait a moment and try again.');
    }
  };

  // ---------------- SUBMIT ----------------
  const handleSubmit = async () => {
    if (submitting) return;   // ignore a second click while the first is being sent

    if (!area || !category || !content) {
      alert('Please fill area, category and content!');
      return;
    }

    setSubmitting(true);
    try {
      const newPost = await createPost({ area, category, content });

      if (selectedImage && newPost.id) {
        try {
          await uploadPostImage(newPost.id, selectedImage, imageSource || 'gallery');
        } catch (imgErr) {
          alert('Your update was posted, but the photo failed to upload: ' + imgErr.message);
        }
      }

      setSubmitted(true);
      setTimeout(() => navigate('/feed'), 2500);
    } catch (error) {
      setSubmitting(false);   // allow another try after an error
      alert('Could not post: ' + error.message + '\n(Make sure the backend is running on port 8080)');
    }
  };

  if (confirmedId) {
    return (
      <div className="min-h-screen bg-[#030712] text-white flex items-center justify-center px-6">
        <div className="text-center">
          <div className="text-8xl mb-6">🤝</div>
          <h2 className="text-3xl font-black mb-3">Thanks for confirming!</h2>
          <p className="text-gray-400 text-lg">You earn points if the community agrees with you.</p>
          <p className="text-gray-500 text-sm mt-2">Taking you to the feed...</p>
        </div>
      </div>
    );
  }

  if (submitted) {
    return (
      <div className="min-h-screen bg-[#030712] text-white flex items-center justify-center px-6">
        <div className="text-center">
          <div className="text-8xl mb-6">✅</div>
          <h2 className="text-4xl font-black mb-4">Update Posted!</h2>
          <p className="text-gray-300 text-lg">You earn points when 3 neighbours confirm it.</p>
          <p className="text-gray-500 text-sm mt-2">Posted at {timePosted}. Taking you to the feed...</p>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen w-full bg-[#030712] text-white">

      <div className="fixed top-[-120px] left-[-120px] w-[400px] h-[400px] bg-cyan-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>
      <div className="fixed bottom-[-120px] right-[-120px] w-[400px] h-[400px] bg-purple-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>

      {/* LIVE CAMERA WINDOW */}
      {showCamera && (
        <div className="fixed inset-0 z-[100] bg-black/90 flex flex-col items-center justify-center p-4">
          <video
            ref={videoRef}
            autoPlay
            playsInline
            muted
            className="w-full max-w-xl rounded-2xl border border-white/10"
          />
          <div className="flex gap-3 mt-4">
            <button
              onClick={capturePhoto}
              className="bg-gradient-to-r from-cyan-500 to-blue-600 px-6 py-3 rounded-full font-bold hover:scale-105 transition"
            >
              📸 Capture
            </button>
            <button
              onClick={stopCamera}
              className="bg-white/10 px-6 py-3 rounded-full font-semibold hover:bg-white/20 transition"
            >
              Cancel
            </button>
          </div>
          <p className="text-gray-400 text-xs mt-3 text-center max-w-sm">
            Point the camera at the problem. Photos taken here are marked as live-captured.
          </p>
        </div>
      )}

      {/* NAVBAR */}
      <nav className="sticky top-0 z-50 backdrop-blur-2xl bg-black/30 border-b border-white/10">
        <div className="w-full px-6 lg:px-16 py-4 flex justify-between items-center">
          <button onClick={() => navigate('/')} className="text-cyan-400 hover:text-cyan-300 font-bold transition">
            ← Back
          </button>
          <h1 className="text-xl font-black bg-gradient-to-r from-cyan-400 to-blue-500 text-transparent bg-clip-text">
            📝 Post an Update
          </h1>
          <div className="text-right">
            <p className="text-cyan-400 text-sm font-bold">{timePosted}</p>
            <p className="text-gray-500 text-xs">{datePosted}</p>
          </div>
        </div>
      </nav>

      <div className="w-full px-6 lg:px-16 py-10 max-w-3xl mx-auto">

        <div className="text-center mb-8">
          <h2 className="text-3xl font-black mb-2">Share What's Happening 🌍</h2>
          <p className="text-gray-400">Help your neighbours stay informed, in real time</p>
        </div>

        {/* STEP 1 - AREA */}
        <div className="mb-6">
          <div className="flex items-center gap-2 mb-3">
            <span className="w-7 h-7 rounded-full bg-cyan-500/20 text-cyan-400 flex items-center justify-center text-sm font-bold">1</span>
            <label className="text-sm text-gray-300 font-semibold">Where is this happening?</label>
          </div>
          <div className="relative">
            <input
              type="text"
              value={locationSearch}
              onChange={(e) => handleLocationSearch(e.target.value)}
              placeholder="Type your area — e.g. Jagathgirigutta, Hyderabad, Telangana"
              className="w-full bg-white/5 border border-white/10 rounded-2xl px-5 py-4 text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400 transition"
            />
            {loadingLocations && (
              <div className="absolute right-4 top-4 text-cyan-400 text-sm animate-pulse">Searching...</div>
            )}
            {locationSuggestions.length > 0 && (
              <div className="absolute z-50 w-full mt-2 bg-[#0f172a] border border-white/10 rounded-2xl overflow-hidden shadow-2xl max-h-64 overflow-y-auto">
                {locationSuggestions.map((place, index) => (
                  <button
                    key={index}
                    onClick={() => {
                      setArea(place.display_name);
                      setLocationSearch(place.display_name);
                      setLocationSuggestions([]);
                    }}
                    className="w-full text-left px-4 py-3 text-gray-300 hover:bg-white/10 transition border-b border-white/5 last:border-0"
                  >
                    <p className="text-white text-sm font-semibold">📍 {place.display_name.split(',')[0]}</p>
                    <p className="text-gray-500 text-xs mt-1">{place.display_name.split(',').slice(1, 4).join(',')}</p>
                  </button>
                ))}
              </div>
            )}
          </div>
          {area && !locationSuggestions.length && (
            <p className="text-cyan-400 text-xs mt-2">✅ {area}</p>
          )}
        </div>

        {/* STEP 2 - CATEGORY */}
        <div className="mb-6">
          <div className="flex items-center gap-2 mb-3">
            <span className="w-7 h-7 rounded-full bg-cyan-500/20 text-cyan-400 flex items-center justify-center text-sm font-bold">2</span>
            <label className="text-sm text-gray-300 font-semibold">What kind of update is it?</label>
          </div>
          <div className="flex flex-wrap gap-2">
            {[
              { label: '🚨 Emergency', value: 'Emergency' },
              { label: '🚧 Traffic', value: 'Traffic' },
              { label: '💧 Water', value: 'Water' },
              { label: '🎉 Event', value: 'Event' },
              { label: '⚡ Power Cut', value: 'Power Cut' },
              { label: '🏗️ Road Issue', value: 'Road Issue' },
              { label: '🌊 Flood', value: 'Flood' },
              { label: '🚔 Theft', value: 'Theft' },
              { label: '🏥 Health', value: 'Health' },
              { label: 'ℹ️ General', value: 'General' },
            ].map((cat) => (
              <button
                key={cat.value}
                onClick={() => { setCategory(cat.value); setContent(''); setDismissedIds([]); }}
                className={`px-4 py-2 rounded-full text-sm font-semibold transition
                  ${category === cat.value
                    ? 'bg-gradient-to-r from-cyan-500 to-blue-600 text-white shadow-lg'
                    : 'bg-white/5 border border-white/10 text-gray-300 hover:bg-white/10'
                  }`}
              >
                {cat.label}
              </button>
            ))}
          </div>
        </div>

        {/* SUGGESTIONS */}
        {category && (
          <div className="mb-6 bg-cyan-500/5 border border-cyan-500/10 rounded-2xl p-4">
            <p className="text-cyan-400 text-xs font-semibold mb-3">⚡ Quick suggestions — tap to use</p>
            <div className="flex flex-wrap gap-2">
              {suggestions[category].map((suggestion, index) => (
                <button
                  key={index}
                  onClick={() => setContent(suggestion)}
                  className={`text-left px-3 py-2 rounded-xl text-xs transition max-w-xs
                    ${content === suggestion
                      ? 'bg-cyan-500/30 border border-cyan-400/50 text-white'
                      : 'bg-white/5 border border-white/10 text-gray-300 hover:bg-white/10'
                    }`}
                >
                  {suggestion}
                </button>
              ))}
            </div>
          </div>
        )}

        {/* STEP 3 - CONTENT */}
        <div className="mb-6">
          <div className="flex items-center gap-2 mb-3">
            <span className="w-7 h-7 rounded-full bg-cyan-500/20 text-cyan-400 flex items-center justify-center text-sm font-bold">3</span>
            <label className="text-sm text-gray-300 font-semibold">Describe it (or just speak)</label>
          </div>

          <textarea
            value={content}
            onChange={(e) => setContent(e.target.value)}
            placeholder="Type here, pick a suggestion above, or tap the mic below to speak..."
            className="w-full bg-white/5 border border-white/10 rounded-2xl px-5 py-4 text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400 transition h-28 resize-none"
            maxLength={300}
          />
          <p className="text-gray-500 text-xs mt-1 text-right">{content.length}/300</p>

          {translating && (
            <p className="text-cyan-400 text-xs mt-1 animate-pulse">🌐 Translating your voice to English...</p>
          )}
          {isListening && (
            <p className="text-red-400 text-xs mt-1 animate-pulse">🔴 Listening... speak now!</p>
          )}

          {/* VOICE + PHOTO ROW */}
          <div className="flex flex-wrap items-center gap-3 mt-3">
            <button
              onClick={handleVoice}
              className={`flex items-center gap-2 px-4 py-2.5 rounded-full text-sm font-semibold transition ${
                isListening
                  ? 'bg-red-500 animate-pulse text-white'
                  : 'bg-cyan-500/20 text-cyan-400 hover:bg-cyan-500/30 border border-cyan-500/30'
              }`}
            >
              {isListening ? '⏹️ Stop' : '🎙️ Speak update'}
            </button>

            <select
              value={voiceLang}
              onChange={(e) => setVoiceLang(e.target.value)}
              className="bg-white/5 border border-white/10 rounded-full px-4 py-2.5 text-gray-300 text-sm focus:outline-none cursor-pointer"
            >
              <option className="bg-[#0f172a]" value="en-IN">🇮🇳 English</option>
              <option className="bg-[#0f172a]" value="te-IN">తెలుగు Telugu</option>
              <option className="bg-[#0f172a]" value="hi-IN">हिंदी Hindi</option>
              <option className="bg-[#0f172a]" value="ta-IN">தமிழ் Tamil</option>
              <option className="bg-[#0f172a]" value="kn-IN">ಕನ್ನಡ Kannada</option>
              <option className="bg-[#0f172a]" value="ml-IN">മലയാളം Malayalam</option>
              <option className="bg-[#0f172a]" value="mr-IN">मराठी Marathi</option>
              <option className="bg-[#0f172a]" value="bn-IN">বাংলা Bengali</option>
              <option className="bg-[#0f172a]" value="gu-IN">ગુજરાતી Gujarati</option>
              <option className="bg-[#0f172a]" value="pa-IN">ਪੰਜਾਬੀ Punjabi</option>
            </select>

            <button
              onClick={openCamera}
              className="flex items-center gap-2 px-4 py-2.5 rounded-full text-sm font-semibold bg-green-500/10 border border-green-500/30 text-green-400 hover:bg-green-500/20 transition"
            >
              📸 Take photo
            </button>

            <label className="flex items-center gap-2 px-4 py-2.5 rounded-full text-sm cursor-pointer bg-white/5 border border-white/10 text-gray-400 hover:bg-white/10 transition">
              🖼️ Upload
              <input type="file" accept="image/*" onChange={handleGallerySelect} className="hidden" />
            </label>
          </div>

          {cameraError && <p className="text-red-400 text-xs mt-2">{cameraError}</p>}

          {imagePreview && (
            <div className="mt-3 flex items-start gap-3">
              <img
                src={imagePreview}
                alt="Preview"
                className="w-28 h-20 object-cover rounded-xl border border-white/10"
              />
              <div className="flex-1">
                {imageSource === 'camera' ? (
                  <p className="text-green-400 text-xs">✅ Live camera capture — will be checked for clarity</p>
                ) : (
                  <p className="text-yellow-400 text-xs">
                    ⚠️ Uploaded from files — will be marked "not captured live". Use 📸 Take photo for a verified image.
                  </p>
                )}
                <button onClick={removeImage} className="text-gray-400 text-xs mt-1 hover:text-white">
                  ✕ Remove photo
                </button>
              </div>
            </div>
          )}
        </div>

        {/* ALREADY REPORTED? confirm it instead of posting it again */}
        {visibleSimilar.length > 0 && (
          <div className="mb-6 bg-yellow-500/10 border border-yellow-500/30 rounded-2xl p-4">
            <p className="text-yellow-300 font-bold text-sm">👀 A report like this already exists</p>
            <p className="text-gray-300 text-xs mt-1 mb-3">
              If it is the same thing, confirm it instead of posting it again. More confirmations make it more trusted for everyone,
              and you earn points if the community agrees with you. Only the first report of an incident earns points.
            </p>

            {visibleSimilar.map((m) => (
              <div key={m.id} className="bg-black/30 rounded-xl p-3 mb-2">
                <p className="text-white text-sm font-semibold">{m.emoji} {m.content}</p>
                <p className="text-gray-400 text-xs mt-1">
                  {m.verdict} · {m.trustScore}% · {m.reportCount} report{m.reportCount > 1 ? 's' : ''} · ✅ {m.confirmedCount || 0} confirmed · ❌ {m.deniedCount || 0} denied
                </p>

                {m.mine ? (
                  <p className="text-orange-300 text-xs mt-2">
                    You already reported this one. Ask your neighbours to confirm it, instead of posting it again.
                  </p>
                ) : (
                  <button
                    onClick={() => handleConfirmExisting(m)}
                    disabled={confirming}
                    className="mt-2 bg-green-500/20 text-green-300 border border-green-500/30 px-4 py-2 rounded-full text-xs font-bold hover:bg-green-500/30 transition disabled:opacity-50"
                  >
                    {confirming ? 'Confirming...' : '✅ I see this too: confirm it'}
                  </button>
                )}
              </div>
            ))}

            {similarError && <p className="text-red-400 text-xs mt-1">{similarError}</p>}

            <button
              onClick={() => setDismissedIds([...dismissedIds, ...visibleSimilar.map((m) => m.id)])}
              className="text-gray-400 text-xs mt-2 hover:text-white transition"
            >
              No, this is a different incident
            </button>
            <p className="text-gray-500 text-[11px] mt-1">
              If you post anyway, it joins that report and earns no reward.
            </p>
          </div>
        )}

        <p className="text-gray-500 text-xs mb-2 text-center">
          🕐 Posted automatically at {timePosted} on {datePosted}
        </p>
        <p className="text-gray-400 text-xs mb-6 text-center">
          🏅 You earn points when 3 neighbours confirm your report. Posting alone earns nothing.
        </p>

        <button
          onClick={handleSubmit}
          disabled={submitting}
          className="w-full bg-gradient-to-r from-cyan-500 to-blue-600 py-4 rounded-2xl font-black text-lg shadow-2xl shadow-cyan-500/30 hover:scale-105 transition disabled:opacity-50 disabled:hover:scale-100"
        >
          {submitting ? 'Posting...' : '🚀 Post Update'}
        </button>

        <button
          onClick={() => navigate('/')}
          className="w-full mt-3 py-3 rounded-2xl font-semibold text-gray-400 hover:text-white transition"
        >
          Cancel
        </button>

      </div>
    </div>
  );
}

export default PostCreate;