import { useState } from 'react';
import { createPortal } from 'react-dom';
import { useNavigate } from 'react-router-dom';
import { SERVER_URL } from '../services/postService';
import { getUser, isLoggedIn } from '../services/authService';

const REASONS = ['Spam', 'Fake or misleading', 'Offensive', 'Wrong location', 'Other'];

function FlagButton({ post }) {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);

  // reporters cannot flag their own report
  const me = getUser()?.email;
  if (isLoggedIn() && post.reportedBy?.includes(me)) return null;

  const start = () => {
    if (!isLoggedIn()) {
      navigate('/login');
      return;
    }
    setOpen(true);
  };

  const close = () => {
    setOpen(false);
    setDone(false);
    setError('');
    setReason('');
    setNote('');
  };

  const submit = async () => {
    if (!reason) {
      setError('Please choose a reason');
      return;
    }
    setSending(true);
    setError('');
    try {
      const res = await fetch(`${SERVER_URL}/api/moderation/flag`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${localStorage.getItem('locallens_token')}`,
        },
        body: JSON.stringify({ postId: post.id, reason, note }),
      });
      const json = await res.json();
      if (!res.ok) throw new Error(json.error || 'Could not flag this report');
      setDone(true);
    } catch (e) {
      setError(e.message);
    } finally {
      setSending(false);
    }
  };

  return (
    <>
      <button
        onClick={start}
        title="Report a problem with this post"
        className="bg-white/5 text-gray-400 px-3 py-2 rounded-full hover:bg-red-500/20 hover:text-red-300 transition text-xs font-semibold"
      >
        🚩 Flag
      </button>

      {open && createPortal(
        <div
          className="fixed inset-0 z-[200] bg-black/80 flex items-center justify-center p-4"
          onClick={close}
        >
          <div
            className="bg-[#0f172a] border border-white/10 rounded-3xl p-6 w-full max-w-md text-white"
            onClick={(e) => e.stopPropagation()}
          >
            {done ? (
              <div className="text-center">
                <div className="text-5xl mb-3">✅</div>
                <h3 className="text-lg font-black mb-1">Thank you</h3>
                <p className="text-gray-400 text-sm">
                  Your flag was recorded. When several members flag a report, it is marked as under review and a moderator checks it.
                </p>
                <button onClick={close} className="mt-4 bg-white/10 px-6 py-2 rounded-full text-sm hover:bg-white/20 transition">
                  Close
                </button>
              </div>
            ) : (
              <>
                <h3 className="text-lg font-black mb-1">🚩 Flag this report</h3>
                <p className="text-gray-400 text-xs mb-4">
                  Use this for spam, false or offensive posts. Please do not flag a report just because you disagree: use Deny for that.
                </p>

                <div className="space-y-2 mb-3">
                  {REASONS.map((r) => (
                    <button
                      key={r}
                      onClick={() => setReason(r)}
                      className={`w-full text-left px-4 py-2 rounded-xl text-sm transition ${
                        reason === r
                          ? 'bg-red-500/20 border border-red-400/50 text-white'
                          : 'bg-white/5 border border-white/10 text-gray-300 hover:bg-white/10'
                      }`}
                    >
                      {r}
                    </button>
                  ))}
                </div>

                <textarea
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  maxLength={200}
                  placeholder="Optional note (max 200 characters)"
                  className="w-full bg-white/5 border border-white/10 rounded-xl px-3 py-2 text-sm text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400 h-20 resize-none"
                />

                {error && <p className="text-red-400 text-xs mt-2">{error}</p>}

                <div className="flex gap-2 mt-4">
                  <button
                    onClick={submit}
                    disabled={sending}
                    className="flex-1 bg-red-500/80 hover:bg-red-500 py-2 rounded-xl text-sm font-bold transition disabled:opacity-50"
                  >
                    {sending ? 'Sending...' : 'Submit flag'}
                  </button>
                  <button onClick={close} className="px-5 bg-white/10 rounded-xl text-sm hover:bg-white/20 transition">
                    Cancel
                  </button>
                </div>
              </>
            )}
          </div>
        </div>,
        document.body
      )}
    </>
  );
}

export default FlagButton;