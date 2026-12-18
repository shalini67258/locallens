const BASE = 'http://localhost:8080/api/auth';

const post = async (path, body) => {
  const res = await fetch(`${BASE}${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  let data = {};
  try {
    data = await res.json();
  } catch (e) {}
  if (!res.ok) throw new Error(data.error || 'Something went wrong. Please try again.');
  return data;
};

export const saveSession = (data) => {
  localStorage.setItem('locallens_token', data.token);
  localStorage.setItem(
    'locallens_user',
    JSON.stringify({ name: data.name, email: data.email, city: data.city || '' })
  );
};

// sign up: step 1 (email a code), step 2 (check the code), resend
export const startRegister = (name, email, password, city) =>
  post('/register/start', { name, email, password, city });

export const verifyRegister = async (email, code) => {
  const data = await post('/register/verify', { email, code });
  saveSession(data);
  return data;
};

export const resendRegisterCode = (email) => post('/register/resend', { email });

export const login = async (email, password) => {
  const data = await post('/login', { email, password });
  saveSession(data);
  return data;
};

// forgot password
export const startForgot = (email) => post('/forgot/start', { email });
export const resetPassword = (email, code, newPassword) =>
  post('/forgot/reset', { email, code, newPassword });

export const getToken = () => localStorage.getItem('locallens_token');

export const getUser = () => {
  try {
    return JSON.parse(localStorage.getItem('locallens_user') || 'null');
  } catch (e) {
    return null;
  }
};

export const isLoggedIn = () => !!localStorage.getItem('locallens_token');

export const logout = () => {
  localStorage.removeItem('locallens_token');
  localStorage.removeItem('locallens_user');
};