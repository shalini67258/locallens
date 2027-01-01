import { useState, useEffect, useRef, useCallback } from 'react';
import SummaryView, { Narrative } from './SummaryView';

// loads one summary; each card has its own copy, so one failing never affects another.
// spec = null, or { url } for a normal request, or { url, body } for a POST (used for positions).
export function useSummary(spec) {
  const [state, setState] = useState({ data: null, loading: !!spec, error: '' });
  const requestId = useRef(0);
  const specRef = useRef(spec);
  specRef.current = spec;
  const key = spec ? spec.url + '|' + (spec.body ? JSON.stringify(spec.body) : '') : '';

  const load = useCallback(async () => {
    const current = specRef.current;
    if (!current) {
      setState({ data: null, loading: false, error: '' });
      return;
    }
    const id = ++requestId.current;
    setState((s) => ({ ...s, loading: true, error: '' }));

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 40000);
    try {
      const token = localStorage.getItem('locallens_token');
      const options = { headers: token ? { Authorization: `Bearer ${token}` } : {}, signal: controller.signal };
      if (current.body) {
        options.method = 'POST';
        options.headers = { ...options.headers, 'Content-Type': 'application/json' };
        options.body = JSON.stringify(current.body);
      }
      const res = await fetch(current.url, options);
      const json = await res.json();
      if (id !== requestId.current) return;
      if (!res.ok) throw new Error(json.error || 'Could not load the summary');
      setState({ data: json, loading: false, error: '' });
    } catch (e) {
      if (id !== requestId.current) return;
      setState({
        data: null,
        loading: false,
        error:
          e.name === 'AbortError'
            ? 'This is taking too long. Tap Refresh to try again.'
            : e.message || 'Could not load the summary. Is the backend running?',
      });
    } finally {
      clearTimeout(timer);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  useEffect(() => {
    load();
  }, [load]);

  return { ...state, reload: load };
}

// one summary card: title, header, the sentence (with clickable [1] [2]), details, and its own Listen / Refresh / Translate
function SummaryCard({ title, tag, header, state, empty, selectedLang, onTranslate, notice }) {
  const [speaking, setSpeaking] = useState(false);

  useEffect(() => () => window.speechSynthesis && window.speechSynthesis.cancel(), []);

  const listen = async () => {
    if (!state.data || !state.data.summary) return;
    window.speechSynthesis.cancel();

    let text = state.data.summary.replace(/\s*\[\d{1,2}\]/g, '');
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

    const u = new SpeechSynthesisUtterance(text);
    const code = selectedLang ? selectedLang.code : 'en';
    const voice = window.speechSynthesis.getVoices().find((v) => v.lang.startsWith(code));
    if (voice) u.voice = voice;
    u.lang = code + '-IN';
    u.rate = 0.9;
    u.onend = () => setSpeaking(false);
    u.onerror = () => setSpeaking(false);
    window.speechSynthesis.speak(u);
    setSpeaking(true);
  };

  const stop = () => {
    window.speechSynthesis.cancel();
    setSpeaking(false);
  };

  return (
    <div className="bg-gradient-to-br from-purple-500/10 to-cyan-500/10 border border-white/10 rounded-[40px] p-6 md:p-8 backdrop-blur-xl shadow-2xl">
      <div className="inline-flex items-center gap-2 bg-purple-500/20 px-3 py-1.5 rounded-full text-xs text-purple-300 mb-3">{tag}</div>
      <h2 className="text-2xl md:text-3xl font-black leading-tight">{title}</h2>
      <div className="mt-1 mb-4">{header}</div>

      {empty ? (
        empty
      ) : (
        <>
          <div className="min-h-[56px]">
            {state.loading ? (
              <p className="text-gray-300 animate-pulse">Reading the latest reports...</p>
            ) : state.error ? (
              <p className="text-red-300">{state.error}</p>
            ) : (
              state.data && (
                <p className="text-gray-300 text-lg leading-relaxed">
                  <Narrative text={state.data.summary} sources={state.data.sources} />
                </p>
              )
            )}
          </div>

          {notice}

          {!state.loading && !state.error && <SummaryView data={state.data} />}

          <div className="flex flex-wrap gap-2 pt-4 mt-4 border-t border-white/10">
            {!speaking ? (
              <button onClick={listen} disabled={state.loading || !state.data} className="bg-gradient-to-r from-cyan-500 to-blue-600 px-4 py-2 rounded-full font-semibold text-xs hover:scale-105 transition disabled:opacity-40">
                &#128266; Listen
              </button>
            ) : (
              <button onClick={stop} className="bg-gradient-to-r from-red-500 to-red-600 px-4 py-2 rounded-full font-semibold text-xs animate-pulse">
                &#9209; Stop
              </button>
            )}
            <button onClick={state.reload} className="bg-white/10 border border-white/10 px-4 py-2 rounded-full font-semibold text-xs hover:bg-white/20 transition">
              &#128260; Refresh
            </button>
            <button onClick={onTranslate} className="bg-white/10 border border-white/10 px-4 py-2 rounded-full font-semibold text-xs hover:bg-white/20 transition">
              &#127760; Read in another language
            </button>
          </div>
        </>
      )}
    </div>
  );
}

export default SummaryCard;