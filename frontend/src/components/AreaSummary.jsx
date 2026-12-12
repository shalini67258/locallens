import { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { SERVER_URL } from '../services/postService';
import { getLiveCity } from '../services/locationService';

const VERDICT_STYLE = {
  'Very Likely Happening': 'bg-green-500/20 text-green-400',
  'Likely Happening': 'bg-cyan-500/20 text-cyan-400',
  'Likely False': 'bg-red-500/20 text-red-400',
  'Unconfirmed': 'bg-yellow-500/20 text-yellow-400',
  'Awaiting Verification': 'bg-gray-500/20 text-gray-300',
};

const when = (d) =>
  d ? new Date(d).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '';

function Stat({ label, value, color }) {
  return (
    <div className="bg-black/20 rounded-2xl px-4 py-3 text-center min-w-[110px]">
      <p className={`text-2xl font-black ${color}`}>{value}</p>
      <p className="text-gray-400 text-xs mt-0.5">{label}</p>
    </div>
  );
}

function AreaSummary({ selectedLang, onTranslate }) {
  const navigate = useNavigate();

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [isSpeaking, setIsSpeaking] = useState(false);
  const [usingLive, setUsingLive] = useState(false);

  const requestRef = useRef(0);   // ignore answers from older requests

  // Live city (from your location) first; otherwise the city saved in your profile.
  const load = async () => {
    const id = ++requestRef.current;
    setLoading(true);
    setError('');

    const live = getLiveCity();
    setUsingLive(!!live);

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 40000);   // never "stuck" forever

    try {
      const token = localStorage.getItem('locallens_token');
      const url = live
        ? `${SERVER_URL}/api/summary?area=${encodeURIComponent(live)}`
        : `${SERVER_URL}/api/summary?mine=true`;

      const res = await fetch(url, {
        headers: token ? { Authorization: `Bearer ${token}` } : {},
        signal: controller.signal,
      });
      const json = await res.json();
      if (id !== requestRef.current) return;
      if (!res.ok) throw new Error(json.error || 'Could not load the summary');
      setData(json);
    } catch (e) {
      if (id !== requestRef.current) return;
      setError(
        e.name === 'AbortError'
          ? 'This is taking too long. Tap Refresh to try again.'
          : e.message || 'Could not load the summary. Is the backend running?'
      );
    } finally {
      clearTimeout(timer);
      if (id === requestRef.current) setLoading(false);
    }
  };

  useEffect(() => {
    load();
    return () => window.speechSynthesis && window.speechSynthesis.cancel();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // ---------- read aloud ----------
  const handleListen = async () => {
    if (!data || !data.summary) return;
    window.speechSynthesis.cancel();

    let text = data.summary;
    if (selectedLang && selectedLang.code !== 'en') {
      try {
        const res = await fetch(
          `https://api.mymemory.translated.net/get?q=${encodeURIComponent(text.slice(0, 450))}&langpair=en|${selectedLang.code}`
        );
        const json = await res.json();
        text = json.responseData.translatedText || text;
      } catch (e) {
        // speak English if translation fails
      }
    }

    const utterance = new SpeechSynthesisUtterance(text);
    const code = selectedLang ? selectedLang.code : 'en';
    const voice = window.speechSynthesis.getVoices().find((v) => v.lang.startsWith(code));
    if (voice) utterance.voice = voice;
    utterance.lang = code + '-IN';
    utterance.rate = 0.9;
    utterance.onend = () => setIsSpeaking(false);
    window.speechSynthesis.speak(utterance);
    setIsSpeaking(true);
  };

  const handleStop = () => {
    window.speechSynthesis.cancel();
    setIsSpeaking(false);
  };

  const hasReports = data && data.count > 0;

  return (
    <section id="ai-summary-section" className="w-full px-6 lg:px-16 pb-20">
      <div className="bg-gradient-to-br from-purple-500/10 to-cyan-500/10 border border-white/10 rounded-[40px] p-8 md:p-12 backdrop-blur-xl shadow-2xl max-w-5xl mx-auto">

        <div className="inline-flex items-center gap-2 bg-purple-500/20 px-4 py-2 rounded-full text-sm text-purple-300 mb-4">
          {hasReports && data.usedAi === false ? '📊 FACTS FROM REPORTS' : '🤖 AI GENERATED SUMMARY'}
        </div>

        <h2 className="text-3xl md:text-4xl font-black leading-tight mb-2">
          Area Summary
          <span className="bg-gradient-to-r from-cyan-400 to-purple-400 text-transparent bg-clip-text">
            {' '}· {data ? data.area : '...'}
          </span>
        </h2>

        {data && !loading && (
          <p className="text-gray-400 text-sm mb-4">
            {usingLive && <span className="text-cyan-300">📍 Based on your live location · </span>}
            {hasReports
              ? `${data.count} incident${data.count === 1 ? '' : 's'} from ${data.reports} report${data.reports === 1 ? '' : 's'} · ${data.window}`
              : data.window}
          </p>
        )}

        {/* only when there is neither live location nor a saved city */}
        {data && !loading && !usingLive && data.loggedIn === false && (
          <div className="bg-cyan-500/10 border border-cyan-500/20 rounded-2xl p-4 mb-5 flex items-center justify-between gap-3 flex-wrap">
            <p className="text-cyan-200 text-sm">
              Allow your location (bottom left), or login and set your city, to see your own area. This is All India for now.
            </p>
            <button
              onClick={() => navigate('/login')}
              className="bg-gradient-to-r from-cyan-500 to-blue-600 px-5 py-2 rounded-full text-sm font-bold hover:scale-105 transition"
            >
              🔐 Login
            </button>
          </div>
        )}
        {data && !loading && !usingLive && data.loggedIn === true && data.hasCity === false && (
          <div className="bg-yellow-500/10 border border-yellow-500/20 rounded-2xl p-4 mb-5 flex items-center justify-between gap-3 flex-wrap">
            <p className="text-yellow-200 text-sm">
              Allow your location (bottom left), or set your city in your profile. This is All India for now.
            </p>
            <button
              onClick={() => navigate('/profile')}
              className="bg-yellow-500/20 text-yellow-200 px-5 py-2 rounded-full text-sm font-bold hover:bg-yellow-500/30 transition"
            >
              📍 Set city
            </button>
          </div>
        )}

        {/* THE SUMMARY */}
        <div className="min-h-[72px]">
          {loading ? (
            <p className="text-gray-300 text-lg animate-pulse">🤖 Reading the latest reports for your area...</p>
          ) : error ? (
            <p className="text-red-300 text-lg">⚠️ {error}</p>
          ) : (
            data && <p className="text-gray-300 text-lg leading-relaxed">{data.summary}</p>
          )}
        </div>

        {/* NUMBERS, CATEGORIES, LOCALITIES, TOP INCIDENTS (all counted from real reports) */}
        {!loading && !error && hasReports && (
          <>
            <div className="flex flex-wrap gap-3 mt-6">
              <Stat label="Incidents" value={data.count} color="text-cyan-400" />
              <Stat label="Emergencies" value={data.emergencies} color="text-red-400" />
              <Stat label="High priority" value={data.highPriority} color="text-orange-400" />
              <Stat label="Community verified" value={data.verified} color="text-green-400" />
            </div>

            {data.categories?.length > 0 && (
              <div className="flex flex-wrap gap-2 mt-5">
                {data.categories.map((c) => (
                  <span key={c.category} className="bg-white/10 px-3 py-1 rounded-full text-xs font-semibold text-gray-200">
                    {c.emoji} {c.category} · {c.count}
                  </span>
                ))}
              </div>
            )}

            {data.localities?.length > 0 && (
              <div className="mt-6">
                <p className="text-sm font-bold mb-2">📍 Area by area</p>
                <div className="grid md:grid-cols-2 gap-3">
                  {data.localities.map((l) => (
                    <div key={l.name} className="bg-black/20 rounded-2xl p-3">
                      <p className="text-white text-sm font-semibold">
                        {l.name}
                        <span className="text-gray-400 font-normal"> · {l.count} incident{l.count === 1 ? '' : 's'}</span>
                        {l.high > 0 && <span className="text-red-400 text-xs font-semibold"> · {l.high} high priority</span>}
                      </p>
                      <p className="text-gray-400 text-xs mt-1">{l.categories.join(', ')}</p>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {data.highlights?.length > 0 && (
              <div className="mt-6">
                <p className="text-sm font-bold mb-2">🔎 Most important incidents</p>
                <div className="space-y-2">
                  {data.highlights.map((h, i) => (
                    <div key={i} className="bg-black/20 rounded-2xl p-3">
                      <div className="flex items-center justify-between gap-3 flex-wrap">
                        <p className="text-white text-sm font-semibold">
                          {h.emoji} {h.category} · {h.locality}
                        </p>
                        <span className={`px-2 py-0.5 rounded-full text-[11px] font-semibold ${VERDICT_STYLE[h.verdict] || VERDICT_STYLE['Awaiting Verification']}`}>
                          {h.verdict} · {h.trustScore}%
                        </span>
                      </div>
                      <p className="text-gray-300 text-sm mt-1">{h.content}</p>
                      <p className="text-gray-500 text-xs mt-1">
                        {h.reportCount} report{h.reportCount === 1 ? '' : 's'} · {when(h.createdAt)}
                        {h.severity === 'High' && <span className="text-red-400"> · High priority</span>}
                      </p>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <p className="text-gray-500 text-xs mt-4">
              Community reports, not official confirmations. In an emergency, call 112.
            </p>
          </>
        )}

        {/* ACTIONS */}
        <div className="flex flex-wrap gap-3 pt-4 mt-4 border-t border-white/10">
          {!isSpeaking ? (
            <button
              onClick={handleListen}
              disabled={loading || !data}
              className="flex items-center gap-2 bg-gradient-to-r from-cyan-500 to-blue-600 px-5 py-2.5 rounded-full font-semibold text-sm hover:scale-105 transition disabled:opacity-40"
            >
              🔊 Listen to this summary
            </button>
          ) : (
            <button
              onClick={handleStop}
              className="flex items-center gap-2 bg-gradient-to-r from-red-500 to-red-600 px-5 py-2.5 rounded-full font-semibold text-sm hover:scale-105 transition animate-pulse"
            >
              ⏹️ Stop speaking
            </button>
          )}
          <button
            onClick={load}
            className="flex items-center gap-2 bg-white/10 border border-white/10 px-5 py-2.5 rounded-full font-semibold text-sm hover:bg-white/20 transition"
          >
            🔄 Refresh
          </button>
          <button
            onClick={onTranslate}
            className="flex items-center gap-2 bg-white/10 border border-white/10 px-5 py-2.5 rounded-full font-semibold text-sm hover:bg-white/20 transition"
          >
            🌐 Read in another language
          </button>
        </div>
      </div>
    </section>
  );
}

export default AreaSummary;