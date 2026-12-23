import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  isLoggedIn,
  login,
  startRegister,
  verifyRegister,
  resendRegisterCode,
  startForgot,
  resetPassword,
} from '../services/authService';

const inputClass =
  'w-full bg-white/5 border border-white/10 rounded-2xl px-5 py-3 text-white placeholder-gray-500 focus:outline-none focus:border-cyan-400 transition';
const primaryClass =
  'w-full bg-gradient-to-r from-cyan-500 to-blue-600 py-3 rounded-2xl font-black shadow-lg hover:scale-[1.02] transition disabled:opacity-50 disabled:hover:scale-100';
const linkClass = 'text-cyan-400 hover:text-cyan-300 text-sm font-semibold transition';

const TITLES = {
  login: 'Welcome back',
  register: 'Create your account',
  verify: 'Check your email',
  forgot: 'Forgot your password?',
  reset: 'Set a new password',
};

function Login() {
  const navigate = useNavigate();

  const [mode, setMode] = useState('login'); // login | register | verify | forgot | reset
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [city, setCity] = useState('');
  const [code, setCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [show, setShow] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [info, setInfo] = useState('');
  const [cooldown, setCooldown] = useState(0);

  useEffect(() => {
    if (isLoggedIn()) navigate('/', { replace: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (cooldown <= 0) return undefined;
    const timer = setTimeout(() => setCooldown(cooldown - 1), 1000);
    return () => clearTimeout(timer);
  }, [cooldown]);

  const go = (next) => {
    setMode(next);
    setError('');
    setInfo('');
  };

  const run = async (action) => {
    setBusy(true);
    setError('');
    setInfo('');
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  const doLogin = (e) => {
    e.preventDefault();
    run(async () => {
      try {
        await login(email, password);
      } catch (err) {
        // the email was never verified: continue with the code instead of showing a dead end
        if (err.status === 403) {
          setCode('');
          setMode('verify');
          setInfo(err.message);
          return;
        }
        throw err;
      }
      navigate('/', { replace: true });
    });
  };

  const doRegister = (e) => {
    e.preventDefault();
    run(async () => {
      const r = await startRegister(name, email, password, city);
      setCode('');
      setCooldown(60);
      setMode('verify');
      setInfo(r.message + ' Check your inbox (and spam folder).');
    });
  };

  const doVerify = (e) => {
    e.preventDefault();
    run(async () => {
      await verifyRegister(email, code);
      navigate('/', { replace: true });
    });
  };

  const doResend = () =>
    run(async () => {
      const r = await resendRegisterCode(email);
      setCooldown(60);
      setInfo(r.message);
    });

  const doForgot = (e) => {
    e.preventDefault();
    run(async () => {
      const r = await startForgot(email);
      setCode('');
      setNewPassword('');
      setConfirm('');
      setCooldown(60);
      setMode('reset');
      setInfo(r.message);
    });
  };

  const doReset = (e) => {
    e.preventDefault();
    run(async () => {
      if (newPassword !== confirm) throw new Error('The two passwords do not match.');
      await resetPassword(email, code, newPassword);
      setPassword('');
      setMode('login');
      setInfo('Password changed. Please log in with your new password.');
    });
  };

  return (
    <div className="min-h-screen w-full bg-[#030712] text-white flex items-center justify-center px-6 py-10">
      <div className="fixed top-[-120px] left-[-120px] w-[400px] h-[400px] bg-cyan-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>
      <div className="fixed bottom-[-120px] right-[-120px] w-[400px] h-[400px] bg-purple-500/20 blur-[120px] rounded-full animate-pulse pointer-events-none"></div>

      <div className="relative w-full max-w-md bg-white/5 border border-white/10 rounded-[35px] p-8 backdrop-blur-xl shadow-2xl">
        <button onClick={() => navigate('/')} className={linkClass}>
          &larr; Back to home
        </button>

        <div className="text-center mt-4 mb-6">
          <h1 className="text-3xl font-black bg-gradient-to-r from-cyan-400 via-blue-500 to-purple-500 text-transparent bg-clip-text">
            &#127757; LocalLens
          </h1>
          <h2 className="text-xl font-bold mt-3">{TITLES[mode]}</h2>
        </div>

        {error && (
          <p className="bg-red-500/10 border border-red-500/30 text-red-300 text-sm rounded-2xl px-4 py-3 mb-4">
            {error}
          </p>
        )}
        {info && (
          <p className="bg-green-500/10 border border-green-500/30 text-green-300 text-sm rounded-2xl px-4 py-3 mb-4">
            {info}
          </p>
        )}

        {mode === 'login' && (
          <form onSubmit={doLogin} className="space-y-4">
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="Email" autoComplete="email" required className={inputClass} />
            <input type={show ? 'text' : 'password'} value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Password" autoComplete="current-password" required className={inputClass} />
            <div className="flex items-center justify-between">
              <label className="text-gray-400 text-xs flex items-center gap-2">
                <input type="checkbox" checked={show} onChange={() => setShow(!show)} /> Show password
              </label>
              <button type="button" onClick={() => go('forgot')} className={linkClass}>Forgot password?</button>
            </div>
            <button type="submit" disabled={busy} className={primaryClass}>{busy ? 'Please wait...' : 'Log in'}</button>
            <p className="text-center text-gray-400 text-sm">
              New here?{' '}
              <button type="button" onClick={() => go('register')} className={linkClass}>Create an account</button>
            </p>
          </form>
        )}

        {mode === 'register' && (
          <form onSubmit={doRegister} className="space-y-4">
            <input type="text" value={name} onChange={(e) => setName(e.target.value)} placeholder="Your name" autoComplete="name" required className={inputClass} />
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="Your real email (we send a code to it)" autoComplete="email" required className={inputClass} />
            <input type={show ? 'text' : 'password'} value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Password (8+ characters, letters and numbers)" autoComplete="new-password" required className={inputClass} />
            <input type="text" value={city} onChange={(e) => setCity(e.target.value)} placeholder="Your city, for example Hyderabad" required className={inputClass} />
            <label className="text-gray-400 text-xs flex items-center gap-2">
              <input type="checkbox" checked={show} onChange={() => setShow(!show)} /> Show password
            </label>
            <button type="submit" disabled={busy} className={primaryClass}>{busy ? 'Sending the code...' : 'Send me a code'}</button>
            <p className="text-center text-gray-400 text-sm">
              Already have an account?{' '}
              <button type="button" onClick={() => go('login')} className={linkClass}>Log in</button>
            </p>
          </form>
        )}

        {mode === 'verify' && (
          <form onSubmit={doVerify} className="space-y-4">
            <p className="text-gray-300 text-sm text-center">
              Enter the 6-digit code we sent to <span className="text-cyan-300">{email}</span>.
            </p>
            <input type="text" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} placeholder="123456" autoComplete="one-time-code" required className={inputClass + ' text-center text-2xl tracking-[0.5em]'} />
            <button type="submit" disabled={busy || code.length !== 6} className={primaryClass}>{busy ? 'Checking...' : 'Verify and create my account'}</button>
            <div className="flex items-center justify-between">
              <button type="button" onClick={doResend} disabled={busy || cooldown > 0} className={linkClass + ' disabled:opacity-40'}>
                {cooldown > 0 ? `Send again in ${cooldown}s` : 'Send the code again'}
              </button>
              <button type="button" onClick={() => go('register')} className={linkClass}>Change email</button>
            </div>
          </form>
        )}

        {mode === 'forgot' && (
          <form onSubmit={doForgot} className="space-y-4">
            <p className="text-gray-300 text-sm text-center">Enter your email and we will send you a 6-digit code.</p>
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="Email" autoComplete="email" required className={inputClass} />
            <button type="submit" disabled={busy} className={primaryClass}>{busy ? 'Sending...' : 'Send me a code'}</button>
            <p className="text-center">
              <button type="button" onClick={() => go('login')} className={linkClass}>Back to log in</button>
            </p>
          </form>
        )}

        {mode === 'reset' && (
          <form onSubmit={doReset} className="space-y-4">
            <input type="text" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} placeholder="6-digit code" autoComplete="one-time-code" required className={inputClass + ' text-center text-2xl tracking-[0.5em]'} />
            <input type={show ? 'text' : 'password'} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} placeholder="New password (8+ characters, letters and numbers)" autoComplete="new-password" required className={inputClass} />
            <input type={show ? 'text' : 'password'} value={confirm} onChange={(e) => setConfirm(e.target.value)} placeholder="Type the new password again" autoComplete="new-password" required className={inputClass} />
            <label className="text-gray-400 text-xs flex items-center gap-2">
              <input type="checkbox" checked={show} onChange={() => setShow(!show)} /> Show passwords
            </label>
            <button type="submit" disabled={busy || code.length !== 6} className={primaryClass}>{busy ? 'Saving...' : 'Change my password'}</button>
            <div className="flex items-center justify-between">
              <button
                type="button"
                disabled={busy || cooldown > 0}
                onClick={() => run(async () => { const r = await startForgot(email); setCooldown(60); setInfo(r.message); })}
                className={linkClass + ' disabled:opacity-40'}
              >
                {cooldown > 0 ? `Send again in ${cooldown}s` : 'Send the code again'}
              </button>
              <button type="button" onClick={() => go('login')} className={linkClass}>Back to log in</button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}

export default Login;