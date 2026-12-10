function ShareButton({ post }) {
  const share = () => {
    const place = (post.area || '').split(',')[0].trim();

    const lines = [
      `${post.emoji || '📍'} ${post.category} alert in ${place}`,
      `"${post.content}"`,
      post.verdict
        ? `Status: ${post.verdict} (${post.trustScore}%) · ${post.reportCount} report${post.reportCount > 1 ? 's' : ''} · ${post.confirmedCount || 0} confirmed`
        : '',
      'Community-reported on LocalLens, not an official confirmation.',
      `${window.location.origin}/feed`,
    ].filter(Boolean);

    window.open(
      `https://wa.me/?text=${encodeURIComponent(lines.join('\n'))}`,
      '_blank',
      'noopener,noreferrer'
    );
  };

  return (
    <button
      onClick={share}
      title="Share on WhatsApp"
      className="bg-green-500/15 text-green-400 px-3 py-2 rounded-full hover:bg-green-500/25 transition text-xs font-semibold"
    >
      📲 Share
    </button>
  );
}

export default ShareButton;