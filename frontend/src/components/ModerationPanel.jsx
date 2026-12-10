import { useState, useEffect } from 'react';
import { SERVER_URL } from '../services/postService';

function ModerationPanel() {
  const [allowed, setAllowed] = useState(null);   // null = still checking
  const [tab, setTab] = useState('flagged');      // flagged | anonymous | audit
  const [items, setItems] = useState([]);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');

  const headers = () => ({
    'Content-Type': 'application/json',
    Authorization: `Bearer ${localStorage.getItem('locallens_token')}`,
  });

  const load = async (which) => {
    setError('');
    try {
      const url = which === 'audit'
        ? `${SERVER_URL}/api/moderation/audit`
        : `${SERVER_URL}/api/moderation/queue?type=${which}`;
      const res = await fetch(url, { headers: headers() });
      if (res.status === 401 || res.status === 403) {
        setAllowed(false);
        return;
      }
      if (!res.ok) throw new Error('Could not load the moderation queue');
      setAllowed(true);
      setItems(await res.json());
    } catch (e) {
      setError(e.message);
    }
  };

  useEffect(() => {
    load(tab);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab]);

  const act = async (postId, action) => {
    const question = action === 'remove'
      ? 'Remove this report permanently? Its comments, votes and flags are deleted too.'
      : 'Dismiss all flags on this report?';
    if (!window.confirm(question)) return;

    setBusyId(postId);
    setError('');
    try {
      const res = await fetch(`${SERVER_URL}/api/moderation/posts/${postId}/${action}`, {
        method: 'POST',
        headers: headers(),
        body: JSON.stringify({}),
      });
      const json = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(json.error || 'The action failed');
      await load(tab);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusyId(null);
    }
  };

  if (allowed !== true) return null;

  const tabs = [
    { key: 'flagged', label: '🚩 Flagged' },
    { key: 'anonymous', label: '👤 Anonymous' },
    { key: 'audit', label: '📜 Audit log' },
  ];

  return (
    <div className="bg-white/5 border border-purple-500/20 rounded-[35px] p-6 mb-8 backdrop-blur-xl">
      <h3 className="text-xl font-black">🛡️ Moderator tools</h3>
      <p className="text-gray-400 text-sm mt-1 mb-4">
        Only administrators can see this. Every action is recorded in the audit log.
      </p>

      <div className="flex gap-2 mb-4 flex-wrap">
        {tabs.map((t) => (
          <button
            key={t.key}
            onClick={() => setTab(t.key)}
            className={`px-4 py-2 rounded-full text-sm font-semibold transition ${
              tab === t.key ? 'bg-purple-500 text-white' : 'bg-white/10 text-gray-300 hover:bg-white/20'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <p className="text-red-400 text-xs mb-3">{error}</p>}

      {items.length === 0 && (
        <p className="text-gray-500 text-sm">
          {tab === 'flagged' ? 'No flagged reports waiting for review.'
            : tab === 'anonymous' ? 'No anonymous reports.'
            : 'No moderation actions yet.'}
        </p>
      )}

      {/* AUDIT LOG */}
      {tab === 'audit' && items.map((l) => (
        <div key={l.id} className="bg-black/20 rounded-2xl p-3 mb-2 text-xs">
          <p className="text-gray-300">
            <span className={l.action === 'REMOVED' ? 'text-red-400 font-bold' : 'text-green-400 font-bold'}>
              {l.action}
            </span>{' '}
            report #{l.postId} by {l.admin}
            <span className="text-gray-500">
              {' '}· {l.createdAt ? new Date(l.createdAt).toLocaleString('en-IN') : ''}
            </span>
          </p>
          <p className="text-gray-500 mt-1">"{l.snapshot}" (reported by {l.reportedBy || 'unknown'})</p>
          {l.note && <p className="text-gray-500">Note: {l.note}</p>}
        </div>
      ))}

      {/* FLAGGED + ANONYMOUS QUEUES */}
      {tab !== 'audit' && items.map((it) => (
        <div key={it.postId} className="bg-black/20 rounded-2xl p-4 mb-3">
          <div className="flex items-start justify-between gap-3 flex-wrap">
            <div className="flex-1 min-w-[220px]">
              <p className="text-sm font-semibold">{it.emoji} {it.category} · #{it.postId}</p>
              <p className="text-white mt-1">{it.content}</p>
              <p className="text-cyan-300 text-xs mt-1">📍 {it.area}</p>
              <p className="text-gray-500 text-xs mt-1">
                Reported by {it.reportedBy || 'unknown'} · AI: {it.credibility}, {it.severity}
              </p>

              {tab === 'flagged' && (
                <div className="mt-2">
                  <p className="text-red-300 text-xs font-semibold">
                    🚩 {it.flagCount} flag{it.flagCount === 1 ? '' : 's'}{it.underReview ? ' · under review' : ''}
                  </p>
                  <div className="flex flex-wrap gap-1 mt-1">
                    {Object.entries(it.reasons || {}).map(([reason, count]) => (
                      <span key={reason} className="bg-red-500/10 text-red-300 px-2 py-0.5 rounded-full text-[11px]">
                        {reason} × {count}
                      </span>
                    ))}
                  </div>
                  {(it.notes || []).map((n, i) => (
                    <p key={i} className="text-gray-400 text-xs mt-1">Note: "{n}"</p>
                  ))}
                </div>
              )}
            </div>

            <div className="flex gap-2">
              {tab === 'flagged' && (
                <button
                  onClick={() => act(it.postId, 'dismiss')}
                  disabled={busyId === it.postId}
                  className="bg-green-500/20 text-green-400 px-3 py-2 rounded-full text-xs font-semibold hover:bg-green-500/30 transition disabled:opacity-50"
                >
                  ✅ Dismiss
                </button>
              )}
              <button
                onClick={() => act(it.postId, 'remove')}
                disabled={busyId === it.postId}
                className="bg-red-500/20 text-red-400 px-3 py-2 rounded-full text-xs font-semibold hover:bg-red-500/30 transition disabled:opacity-50"
              >
                🗑️ Remove
              </button>
            </div>
          </div>
        </div>
      ))}
    </div>
  );
}

export default ModerationPanel;