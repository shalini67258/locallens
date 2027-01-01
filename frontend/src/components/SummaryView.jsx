import { Link } from 'react-router-dom';

const VERDICT_STYLE = {
  'Very Likely Happening': 'bg-green-500/20 text-green-400',
  'Likely Happening': 'bg-cyan-500/20 text-cyan-400',
  'Likely False': 'bg-red-500/20 text-red-400',
  'Unconfirmed': 'bg-yellow-500/20 text-yellow-400',
  'Awaiting Verification': 'bg-gray-500/20 text-gray-300',
};

const SECTION_ICON = { alerts: '\u{1F6A8}', traffic: '\u{1F6A7}', publicIssues: '\u{1F6E0}\u{FE0F}', events: '\u{1F389}' };

const when = (d) =>
  d ? new Date(d).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '';

function Stat({ label, value, color }) {
  return (
    <div className="bg-black/20 rounded-2xl px-4 py-3 text-center min-w-[100px]">
      <p className={`text-2xl font-black ${color}`}>{value}</p>
      <p className="text-gray-400 text-xs mt-0.5">{label}</p>
    </div>
  );
}

// the summary sentence, with [1] [2] turned into links to the original reports
export function Narrative({ text, sources }) {
  const parts = String(text || '').split(/(\[\d{1,2}\])/g);
  return (
    <>
      {parts.map((part, i) => {
        const m = /^\[(\d{1,2})\]$/.exec(part);
        const source = m && sources ? sources[parseInt(m[1], 10) - 1] : null;
        if (source) {
          return (
            <Link key={i} to={source.link} title={source.title} className="text-cyan-400 hover:text-cyan-300 font-semibold align-super text-xs mx-0.5">
              [{m[1]}]
            </Link>
          );
        }
        return <span key={i}>{part}</span>;
      })}
    </>
  );
}

// Everything under the summary sentence. Every number is counted from real reports, and every item links to its original.
function SummaryView({ data }) {
  if (!data) return null;

  return (
    <>
      {data.note && (
        <p className={`mt-3 text-xs rounded-xl px-3 py-2 border ${
          data.confidence === 'good' ? 'text-gray-300 bg-white/5 border-white/10' : 'text-yellow-200 bg-yellow-500/10 border-yellow-500/20'
        }`}>
          {data.note}
        </p>
      )}

      {data.matchedBy && (
        <p className="text-gray-500 text-xs mt-2">
          How these reports were chosen: {data.matchedBy}.
          {data.count > 0 && ` ${data.count} incident${data.count === 1 ? '' : 's'} from ${data.reports} report${data.reports === 1 ? '' : 's'}, ${data.window}.`}
          {data.count > 0 && (data.usedAi ? ' Worded by AI and checked against the reports.' : ' Built directly from the reports.')}
        </p>
      )}

      {data.count > 0 && (
        <>
          <div className="flex flex-wrap gap-3 mt-5">
            <Stat label="Incidents" value={data.count} color="text-cyan-400" />
            <Stat label="Emergencies" value={data.emergencies} color="text-red-400" />
            <Stat label="High priority" value={data.highPriority} color="text-orange-400" />
            <Stat label="Community verified" value={data.verified} color="text-green-400" />
          </div>

          {data.sections?.map((sec) => (
            <div key={sec.key} className="mt-5">
              <p className="text-sm font-bold mb-2">
                {SECTION_ICON[sec.key]} {sec.title} <span className="text-gray-500 font-normal">&middot; {sec.count}</span>
              </p>
              <div className="space-y-2">
                {sec.items.map((h) => (
                  <div key={h.id} className="bg-black/20 rounded-2xl p-3">
                    <div className="flex items-center justify-between gap-3 flex-wrap">
                      <p className="text-white text-sm font-semibold">
                        <span className="text-cyan-400">[{h.n}]</span> {h.emoji} {h.category} &middot; {h.locality}
                      </p>
                      <span className={`px-2 py-0.5 rounded-full text-[11px] font-semibold ${VERDICT_STYLE[h.verdict] || VERDICT_STYLE['Awaiting Verification']}`}>
                        {h.verdict} &middot; {h.trustScore}%
                      </span>
                    </div>
                    <p className="text-gray-300 text-sm mt-1">{h.content}</p>
                    <p className="text-gray-500 text-xs mt-1">
                      {h.reportCount} report{h.reportCount === 1 ? '' : 's'} &middot; {when(h.createdAt)}
                      {h.severity === 'High' && <span className="text-red-400"> &middot; High priority</span>}
                      {' \u00B7 '}
                      <Link to={h.link} className="text-cyan-400 hover:text-cyan-300 font-semibold">View original &rarr;</Link>
                    </p>
                  </div>
                ))}
                {sec.count > sec.items.length && (
                  <p className="text-gray-500 text-xs">and {sec.count - sec.items.length} more in the Feed</p>
                )}
              </div>
            </div>
          ))}

          {data.categories?.length > 0 && (
            <div className="flex flex-wrap gap-2 mt-5">
              {data.categories.map((c) => (
                <span key={c.category} className="bg-white/10 px-3 py-1 rounded-full text-xs font-semibold text-gray-200">
                  {c.emoji} {c.category} &middot; {c.count}
                </span>
              ))}
            </div>
          )}

          {data.localities?.length > 1 && (
            <div className="mt-5">
              <p className="text-sm font-bold mb-2">&#128205; Where</p>
              <div className="grid md:grid-cols-2 gap-3">
                {data.localities.map((l) => (
                  <div key={l.name} className="bg-black/20 rounded-2xl p-3">
                    <p className="text-white text-sm font-semibold">
                      {l.name}
                      <span className="text-gray-400 font-normal"> &middot; {l.count} incident{l.count === 1 ? '' : 's'}</span>
                      {l.high > 0 && <span className="text-red-400 text-xs font-semibold"> &middot; {l.high} high priority</span>}
                    </p>
                    <p className="text-gray-400 text-xs mt-1">{l.categories.join(', ')}</p>
                  </div>
                ))}
              </div>
            </div>
          )}

          {data.sources?.length > 0 && (
            <div className="mt-5">
              <p className="text-sm font-bold mb-2">References</p>
              <ol className="space-y-1">
                {data.sources.map((s) => (
                  <li key={s.id} className="text-xs text-gray-400">
                    <Link to={s.link} className="text-cyan-400 hover:text-cyan-300 font-semibold">[{s.n}]</Link>{' '}
                    {s.category} &middot; {s.locality}: {s.title}
                  </li>
                ))}
              </ol>
            </div>
          )}
        </>
      )}

      <p className="text-gray-500 text-xs mt-4">Community reports, not official confirmations. In an emergency, call 112.</p>
    </>
  );
}

export default SummaryView;