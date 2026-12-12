import { getLiveCity } from './locationService';

export const SERVER_URL = 'http://localhost:8080';
const BASE_URL = `${SERVER_URL}/api`;

const authHeader = () => {
  const token = localStorage.getItem('locallens_token');
  return token ? { Authorization: `Bearer ${token}` } : {};
};

const jsonHeaders = () => ({ 'Content-Type': 'application/json', ...authHeader() });

// Turns backend {"error": "..."} responses into real Error messages
const handle = async (response, fallback) => {
  if (!response.ok) {
    let message = fallback;
    try {
      const err = await response.json();
      message = err.error || fallback;
    } catch (e) {}
    throw new Error(message);
  }
  return response.json();
};

// 1st, 2nd, 3rd, 4th ...
const ordinal = (n) => {
  const s = ['th', 'st', 'nd', 'rd'];
  const v = n % 100;
  return n + (s[(v - 20) % 10] || s[v] || s[0]);
};

export const getAllPosts = async () => {
  const response = await fetch(`${BASE_URL}/posts`, { headers: authHeader() });
  return response.json();
};

export const getMergedPosts = async () => {
  const response = await fetch(`${BASE_URL}/posts/merged`, { headers: authHeader() });
  return response.json();
};

export const createPost = async (post) => {
  const response = await fetch(`${BASE_URL}/posts`, {
    method: 'POST',
    headers: jsonHeaders(),
    body: JSON.stringify(post)
  });
  const saved = await handle(response, 'Could not create post');

  // tell the user where they stand, for example "you are the 3rd person to report this incident"
  const others = saved.similarCount || 0;
  const message = others > 0
    ? `You are the ${ordinal(others + 1)} person to report this incident. All ${others + 1} reports are merged into one card. Only the first reporter earns points: confirm other reports to earn yours.`
    : 'You are the first to report this. You earn points when 3 neighbours confirm it.';
  window.dispatchEvent(new CustomEvent('locallens-flash', { detail: message }));

  return saved;
};

export const upvotePost = async (id) => {
  const response = await fetch(`${BASE_URL}/posts/${id}/upvote`, {
    method: 'PUT',
    headers: authHeader()
  });
  return handle(response, 'Could not upvote');
};

export const confirmPost = async (id) => {
  const response = await fetch(`${BASE_URL}/posts/${id}/confirm`, {
    method: 'PUT',
    headers: authHeader()
  });
  return handle(response, 'Could not confirm');
};

export const denyPost = async (id) => {
  const response = await fetch(`${BASE_URL}/posts/${id}/deny`, {
    method: 'PUT',
    headers: authHeader()
  });
  return handle(response, 'Could not deny');
};

export const deletePost = async (id) => {
  const response = await fetch(`${BASE_URL}/posts/${id}`, {
    method: 'DELETE',
    headers: authHeader()
  });
  return handle(response, 'Could not delete');
};

export const editPost = async (id, post) => {
  const response = await fetch(`${BASE_URL}/posts/${id}`, {
    method: 'PUT',
    headers: jsonHeaders(),
    body: JSON.stringify(post)
  });
  return handle(response, 'Could not edit post');
};

export const getComments = async (postId) => {
  const response = await fetch(`${BASE_URL}/comments/post/${postId}`, { headers: authHeader() });
  return response.json();
};

export const addComment = async (postId, text) => {
  const response = await fetch(`${BASE_URL}/comments/post/${postId}`, {
    method: 'POST',
    headers: jsonHeaders(),
    body: JSON.stringify({ text })
  });
  return handle(response, 'Could not add comment');
};

// source = 'camera' (captured live in the app) or 'gallery' (uploaded file)
export const uploadPostImage = async (postId, file, source) => {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('source', source);

  const response = await fetch(`${BASE_URL}/posts/${postId}/photo`, {
    method: 'POST',
    headers: authHeader(),
    body: formData
  });
  return handle(response, 'Image upload failed');
};

// Works for old posts ("/uploads/x.jpg") and new ones - always loads via the API
export const imageSrc = (url) => {
  if (!url) return '';
  if (url.startsWith('http')) return url;
  const fileName = url.split('/').pop();
  return `${BASE_URL}/posts/photo/${fileName}`;
};

// ---------- AREA FEATURES ----------

// New reports in the user's city since their last visit (since = serverTime we stored earlier)
export const getAreaAlerts = async (city, since) => {
  const params = new URLSearchParams({ city });
  if (since) params.append('since', since);
  const response = await fetch(`${BASE_URL}/posts/alerts?${params.toString()}`, {
    headers: authHeader()
  });
  return handle(response, 'Could not load alerts');
};

// The user's profile. While live location is on, "city" is the city you are in RIGHT NOW,
// and "savedCity" is the city saved in your profile. The feed and the home page use "city".
// This never logs you out: if it fails, the pages simply carry on without it.
export const fetchMyProfile = async () => {
  const response = await fetch(`${BASE_URL}/user/me`, { headers: authHeader() });
  const me = await handle(response, 'Could not load profile');

  const live = getLiveCity();
  return live ? { ...me, savedCity: me.city, city: live, usingLiveLocation: true } : me;
};

// Save the city permanently in the database
export const saveMyCity = async (city) => {
  const response = await fetch(`${BASE_URL}/user/city`, {
    method: 'PUT',
    headers: jsonHeaders(),
    body: JSON.stringify({ city })
  });
  return handle(response, 'Could not save city');
};

// ---------- BEFORE POSTING ----------

// Does a report of this incident already exist? (so people confirm it instead of posting it again)
export const findSimilarReports = async (area, category, content) => {
  const params = new URLSearchParams({ area, category, content });
  const response = await fetch(`${BASE_URL}/posts/similar?${params.toString()}`, {
    headers: authHeader()
  });
  return handle(response, 'Could not check for similar reports');
};