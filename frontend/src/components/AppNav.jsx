import { useNavigate, useLocation } from 'react-router-dom';

const TABS = [
  { path: '/', label: 'Home', icon: '🏠' },
  { path: '/feed', label: 'Feed', icon: '🌍' },
  { path: '/post', label: 'Post', icon: '➕' },
  { path: '/profile', label: 'Me', icon: '🏅' },
];

function AppNav() {
  const navigate = useNavigate();
  const location = useLocation();

  // the login page has its own full-screen form
  if (location.pathname === '/login') return null;

  return (
    <>
      {/* empty space so the last lines of a page are not hidden behind the bar (phones only) */}
      <div className="h-16 md:hidden"></div>

      <nav className="fixed bottom-0 inset-x-0 z-[80] md:hidden bg-[#0b1220]/95 backdrop-blur border-t border-white/10">
        {/* pr-24 leaves room for the floating chat button on the right */}
        <div className="flex justify-around items-center h-16 pr-24 pl-2">
          {TABS.map((tab) => {
            const active =
              tab.path === '/' ? location.pathname === '/' : location.pathname.startsWith(tab.path);

            return (
              <button
                key={tab.path}
                onClick={() => navigate(tab.path)}
                className={`flex flex-col items-center justify-center gap-0.5 px-3 py-1 rounded-xl transition ${
                  active ? 'text-cyan-400' : 'text-gray-400 hover:text-white'
                }`}
              >
                <span className="text-xl leading-none">{tab.icon}</span>
                <span className="text-[11px] font-semibold">{tab.label}</span>
              </button>
            );
          })}
        </div>
      </nav>
    </>
  );
}

export default AppNav;