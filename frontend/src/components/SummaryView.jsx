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
    <div className="bg-black/20 rounded-2xl px-4 py-3 text-center min-w-[100px]">
      <p className={`text-2xl font-black ${color}`}>{value}</p>
      <p className="text-gray-400 text-xs mt-0.5">{label}</p>
    </div>
  );
}

// Everything under the summary sentence: numbers, categories, area by area and the most important incidents.
// Every number is counted from real reports.
function SummaryView({ data }) {
  if (!data || data.count === 0) return null;

  return (
    <>
      <div className="flex flex-wrap gap-3 mt-5">
        <Stat label="Incidents" value={data.count} color="text-cyan-400" />
        <Stat label="Emergencies" value={data.emergencies} color="text-red-400" />
        <Stat label="High priority" value={data.highPriority} color="text-orange-400" />
        <Stat label="Community verified" value={data.verified} color="text-green-400" />
      </div>

      {data.categories?.length > 0 && (
        <div className="flex flex-wrap gap-2 mt-4">
          {data.categories.map((c) => (
            <span key={c.category} className="bg-white/10 px-3 py-1 rounded-full text-xs font-semibold text-gray-200">
              {c.emoji} {c.category} &middot; {c.count}
            </span>
          ))}
        </div>
      )}

      {data.localities?.length > 0 && (
        <div className="mt-5">
          <p className="text-sm font-bold mb-2">&#128205; Area by area</p>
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

      {data.highlights?.length > 0 && (
        <div className="mt-5">
          <p className="text-sm font-bold mb-2">&#128270; Most important incidents</p>
          <div className="space-y-2">
            {data.highlights.map((h, i) => (
              <div key={i} className="bg-black/20 rounded-2xl p-3">
                <div className="flex items-center justify-between gap-3 flex-wrap">
                  <p className="text-white text-sm font-semibold">
                    {h.emoji} {h.category} &middot; {h.locality}
                  </p>
                  <span className={`px-2 py-0.5 rounded-full text-[11px] font-semibold ${VERDICT_STYLE[h.verdict] || VERDICT_STYLE['Awaiting Verification']}`}>
                    {h.verdict} &middot; {h.trustScore}%
                  </span>
                </div>
                <p className="text-gray-300 text-sm mt-1">{h.content}</p>
                <p className="text-gray-500 text-xs mt-1">
                  {h.reportCount} report{h.reportCount === 1 ? '' : 's'} &middot; {when(h.createdAt)}
                  {h.severity === 'High' && <span className="text-red-400"> &middot; High priority</span>}
                </p>
              </div>
            ))}
          </div>
        </div>
      )}

      <p className="text-gray-500 text-xs mt-4">Community reports, not official confirmations. In an emergency, call 112.</p>
    </>
  );
}

export default SummaryView;