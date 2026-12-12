import { useState, useEffect } from 'react';

// a short message at the top of the screen, for example "You are the 3rd person to report this incident"
function FlashToast() {
  const [text, setText] = useState('');

  useEffect(() => {
    let timer;
    const onFlash = (e) => {
      setText(e.detail || '');
      clearTimeout(timer);
      timer = setTimeout(() => setText(''), 8000);
    };
    window.addEventListener('locallens-flash', onFlash);
    return () => {
      window.removeEventListener('locallens-flash', onFlash);
      clearTimeout(timer);
    };
  }, []);

  if (!text) return null;

  return (
    <div
      onClick={() => setText('')}
      className="fixed top-4 left-1/2 -translate-x-1/2 z-[300] w-[92%] max-w-md bg-[#0f172a] border border-cyan-500/40 text-white rounded-2xl px-4 py-3 shadow-2xl text-sm cursor-pointer"
    >
      🧾 {text}
    </div>
  );
}

export default FlashToast;