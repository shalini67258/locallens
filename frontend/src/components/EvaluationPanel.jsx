import { useState, useEffect, useRef } from 'react';
import { SERVER_URL } from '../services/postService';

const pct = (v) => `${Math.round((v || 0) * 1000) / 10}%`;

function Metric({ label, value }) {
  return (
    <div className="bg-black/20 rounded-2xl p-3 text-center">
      <p className="text-2xl font-black text-cyan-400">{value}</p>
      <p className="text-gray-400 text-xs mt-1">{label}</p>
    </div>
  );
}

function Matrix({ title, matrix }) {
  if (!matrix) return null;
  const cols = Object.keys(matrix);
  return (
    <div className="mt-3">
      <p className="text-xs font-semibold mb-1">{title} (rows = your label, columns = the AI)</p>
      <table className="text-xs text-gray-300 border border-white/10">
        <thead>
          <tr>
            <th className="px-3 py-1"></th>
            {cols.map((c) => <th key={c} className="px-3 py-1">{c}</th>)}
          </tr>
        </thead>
        <tbody>
          {cols.map((row) => (
            <tr key={row}>
              <td className="px-3 py-1 font-semibold">{row}</td>
              {cols.map((c) => <td key={c} className="px-3 py-1 text-center">{matrix[row][c]}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function EvaluationPanel() {
  const [allowed, setAllowed] = useState(null);   // null = still checking
  const [merge, setMerge] = useState(null);
  const [ai, setAi] = useState(null);
  const [limit, setLimit] = useState(20);
  const [error, setError] = useState('');
  const [showPairs, setShowPairs] = useState(false);
  const timer = useRef(null);

  const headers = () => ({
    'Content-Type': 'application/json',
    Authorization: `Bearer ${localStorage.getItem('locallens_token')}`,
  });

  const loadMerging = async () => {
    try {
      const res = await fetch(`${SERVER_URL}/api/evaluation/merging`, { headers: headers() });
      if (res.status === 401 || res.status === 403) {
        setAllowed(false);
        return;
      }
      if (!res.ok) throw new Error('Could not run the merging evaluation');
      setAllowed(true);
      setMerge(await res.json());
    } catch (e) {
      setError(e.message);
    }
  };

  const loadAiStatus = async () => {
    try {
      const res = await fetch(`${SERVER_URL}/api/evaluation/ai/status`, { headers: headers() });
      if (!res.ok) return null;
      const json = await res.json();
      setAi(json);
      return json;
    } catch (e) {
      return null;
    }
  };

  const poll = () => {
    clearInterval(timer.current);
    timer.current = setInterval(async () => {
      const s = await loadAiStatus();
      if (!s || s.status !== 'running') clearInterval(timer.current);
    }, 3000);
  };

  useEffect(() => {
    loadMerging();
    loadAiStatus().then((s) => {
      if (s && s.status === 'running') poll();
    });
    return () => clearInterval(timer.current);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const startAi = async () => {
    setError('');
    try {
      const res = await fetch(`${SERVER_URL}/api/evaluation/ai/start?limit=${limit}`, {
        method: 'POST',
        headers: headers(),
      });
      const json = await res.json();
      if (!res.ok) throw new Error(json.error || 'Could not start the AI evaluation');
      setAi(json);
      poll();
    } catch (e) {
      setError(e.message);
    }
  };

  if (allowed !== true) return null;

  const result = ai && ai.status === 'done' ? ai.result : null;

  return (
    <div className="bg-white/5 border border-cyan-500/20 rounded-[35px] p-6 mb-8 backdrop-blur-xl">
      <h3 className="text-xl font-black">📊 Evaluation</h3>
      <p className="text-gray-400 text-sm mt-1 mb-4">
        Measures the merging and the AI against labels written by a person. Admins only.
      </p>

      {error && <p className="text-red-400 text-xs mb-3">{error}</p>}

      {/* ---------------- MERGING ---------------- */}
      {merge && (
        <div className="mb-8">
          <p className="font-bold text-sm mb-2">
            Merging: {merge.reports} reports, {merge.pairs} pairs, threshold {merge.threshold}
          </p>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
            <Metric label="Precision" value={pct(merge.precision)} />
            <Metric label="Recall" value={pct(merge.recall)} />
            <Metric label="F1 score" value={pct(merge.f1)} />
            <Metric label="Accuracy" value={pct(merge.accuracy)} />
          </div>
          <p className="text-gray-400 text-xs mt-2">
            Correct merges {merge.truePositives} · wrong merges {merge.falsePositives} · missed merges {merge.falseNegatives} · correctly kept apart {merge.trueNegatives}
          </p>

          <p className="text-sm font-semibold mt-4 mb-1">What each threshold would give</p>
          <table className="text-xs text-gray-300 border border-white/10">
            <thead>
              <tr>
                <th className="px-3 py-1">Threshold</th>
                <th className="px-3 py-1">Precision</th>
                <th className="px-3 py-1">Recall</th>
                <th className="px-3 py-1">F1</th>
                <th className="px-3 py-1">Wrong merges</th>
                <th className="px-3 py-1">Missed</th>
              </tr>
            </thead>
            <tbody>
              {(merge.sweep || []).map((row) => (
                <tr key={row.threshold} className={row.threshold === merge.productionThreshold ? 'bg-cyan-500/10 font-bold' : ''}>
                  <td className="px-3 py-1 text-center">{row.threshold}{row.threshold === merge.productionThreshold ? ' (in use)' : ''}</td>
                  <td className="px-3 py-1 text-center">{pct(row.precision)}</td>
                  <td className="px-3 py-1 text-center">{pct(row.recall)}</td>
                  <td className="px-3 py-1 text-center">{pct(row.f1)}</td>
                  <td className="px-3 py-1 text-center">{row.falsePositives}</td>
                  <td className="px-3 py-1 text-center">{row.falseNegatives}</td>
                </tr>
              ))}
            </tbody>
          </table>

          <button
            onClick={() => setShowPairs(!showPairs)}
            className="mt-3 text-cyan-400 text-xs font-semibold hover:text-cyan-300 transition"
          >
            {showPairs ? 'Hide' : 'Show'} the pairs it got wrong
          </button>
          {showPairs && (
            <div className="mt-2 grid md:grid-cols-2 gap-4">
              <div>
                <p className="text-red-300 text-xs font-semibold mb-1">Wrongly merged ({merge.falsePositives})</p>
                {(merge.falseMerges || []).map((p, i) => <p key={i} className="text-gray-400 text-[11px] mb-1">{p}</p>)}
              </div>
              <div>
                <p className="text-yellow-300 text-xs font-semibold mb-1">Missed ({merge.falseNegatives})</p>
                {(merge.missedMerges || []).map((p, i) => <p key={i} className="text-gray-400 text-[11px] mb-1">{p}</p>)}
              </div>
            </div>
          )}
        </div>
      )}

      {/* ---------------- AI LABELS ---------------- */}
      <p className="font-bold text-sm mb-2">AI labels (credibility, severity, how long it lasts)</p>
      <p className="text-gray-400 text-xs mb-3">
        This makes real AI calls and takes a few minutes (about 5 seconds for each report). Keep this page open.
      </p>

      <div className="flex flex-wrap items-center gap-3 mb-3">
        <select
          value={limit}
          onChange={(e) => setLimit(Number(e.target.value))}
          disabled={ai && ai.status === 'running'}
          className="bg-white/5 border border-white/10 rounded-xl px-3 py-2 text-sm text-gray-200"
        >
          <option className="bg-[#0f172a]" value={10}>10 reports (about 1 minute)</option>
          <option className="bg-[#0f172a]" value={20}>20 reports (about 2 minutes)</option>
          <option className="bg-[#0f172a]" value={0}>All reports (about 5 minutes)</option>
        </select>
        <button
          onClick={startAi}
          disabled={ai && ai.status === 'running'}
          className="bg-cyan-500 hover:bg-cyan-600 px-5 py-2 rounded-xl text-sm font-bold transition disabled:opacity-40"
        >
          ▶ Run AI evaluation
        </button>
      </div>

      {ai && ai.status === 'running' && (
        <div className="mb-3">
          <div className="w-full bg-white/10 rounded-full h-2">
            <div
              className="bg-cyan-500 h-2 rounded-full transition-all"
              style={{ width: `${ai.total ? Math.round((ai.done / ai.total) * 100) : 0}%` }}
            ></div>
          </div>
          <p className="text-gray-400 text-xs mt-1">{ai.done} of {ai.total} reports checked...</p>
        </div>
      )}

      {ai && ai.status === 'error' && <p className="text-red-400 text-xs">The evaluation failed: {ai.error}</p>}

      {result && (
        <div>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
            <Metric label="Credibility accuracy" value={pct(result.credibility.accuracy)} />
            <Metric label="Fakes caught" value={pct(result.credibility.fakeRecall)} />
            <Metric label="Severity exact" value={pct(result.severity.exactAccuracy)} />
            <Metric label="Duration exact" value={pct(result.persistence.exactAccuracy)} />
          </div>

          <p className="text-gray-400 text-xs mt-2">
            Credibility: {result.credibility.fakeCaught} fakes caught, {result.credibility.fakeMissed} fakes missed,
            {' '}{result.credibility.falseAlarms} genuine reports wrongly doubted, {result.credibility.genuineKept} genuine reports kept.
            {' '}Fake-report precision {pct(result.credibility.fakePrecision)}.
            {result.credibility.unanswered > 0 ? ` The AI gave no answer for ${result.credibility.unanswered} reports (is the AI key working?).` : ''}
          </p>
          <p className="text-gray-400 text-xs mt-1">
            Within one level: severity {pct(result.severity.withinOneLevel)}, duration {pct(result.persistence.withinOneLevel)}.
          </p>

          <Matrix title="Severity" matrix={result.severity.matrix} />
          <Matrix title="Duration" matrix={result.persistence.matrix} />

          <p className="text-sm font-semibold mt-4 mb-1">Where the AI disagreed with your labels</p>
          {(result.disagreements || []).length === 0 && <p className="text-gray-500 text-xs">No disagreements.</p>}
          {(result.disagreements || []).map((d, i) => (
            <p key={i} className="text-gray-400 text-[11px] mb-1">
              "{d.text}": {d.field}, you said <span className="text-gray-200">{d.expected}</span>, the AI said <span className="text-gray-200">{d.ai}</span>
            </p>
          ))}
        </div>
      )}
    </div>
  );
}

export default EvaluationPanel;