import { SERVER_URL } from './postService';

const API = `${SERVER_URL}/api/profile`;

const authHeader = () => {
  const token = localStorage.getItem('locallens_token');
  return token ? { Authorization: `Bearer ${token}` } : {};
};

const handle = async (res, fallback) => {
  let data = {};
  try {
    data = await res.json();
  } catch (e) {}
  if (!res.ok) throw new Error(data.error || fallback);
  return data;
};

// anyone can open a public profile (login is optional)
export const getPublicProfile = async (memberId) =>
  handle(await fetch(`${API}/${memberId}`, { headers: authHeader() }), 'Could not load this profile');

export const getMyProfile = async () =>
  handle(await fetch(`${API}/me`, { headers: authHeader() }), 'Could not load your profile');

export const saveMyProfileSettings = async (settings) =>
  handle(
    await fetch(`${API}/me`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', ...authHeader() },
      body: JSON.stringify(settings),
    }),
    'Could not save your profile'
  );

export const uploadMyPicture = async (file) => {
  const form = new FormData();
  form.append('file', file);
  return handle(
    await fetch(`${API}/me/picture`, { method: 'POST', headers: authHeader(), body: form }),
    'Could not upload the picture'
  );
};

export const removeMyPicture = async () =>
  handle(await fetch(`${API}/me/picture`, { method: 'DELETE', headers: authHeader() }), 'Could not remove the picture');

export const pictureSrc = (pictureUrl) => (pictureUrl ? `${SERVER_URL}${pictureUrl}` : '');