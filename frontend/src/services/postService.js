<<<<<<< HEAD

export const SERVER_URL = 'http://localhost:8080';
const BASE_URL = `${SERVER_URL}/api`;

const authHeader = () => {
  const token = localStorage.getItem('locallens_token');
  return token ? { Authorization: `Bearer ${token}` } : {};
};

const jsonHeaders = () => ({
  'Content-Type': 'application/json',
  ...authHeader()
});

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
=======
const BASE_URL = 'https://locallens-backend-6p3m.onrender.com/api';
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0

export const getAllPosts = async () => {
  const response = await fetch(`${BASE_URL}/posts`);
  return response.json();
};

<<<<<<< HEAD
export const getMergedPosts = async () => {
  const response = await fetch(`${BASE_URL}/posts/merged`);
  return response.json();
};

export const createPost = async (post) => {
  const response = await fetch(`${BASE_URL}/posts`, {
    method: 'POST',
    headers: jsonHeaders(),
    body: JSON.stringify(post)
  });

  return handle(response, 'Could not create post');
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

  if (!response.ok) {
    throw new Error('Could not delete');
  }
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
  const response = await fetch(`${BASE_URL}/comments/post/${postId}`);
=======
export const createPost = async (post) => {
  const token = localStorage.getItem('locallens_token');
  const response = await fetch(`${BASE_URL}/posts`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`
    },
    body: JSON.stringify(post)
  });
  return response.json();
};

export const upvotePost = async (id) => {
  const token = localStorage.getItem('locallens_token');
  const response = await fetch(`${BASE_URL}/posts/${id}/upvote`, {
    method: 'PUT',
    headers: { 'Authorization': `Bearer ${token}` }
  });
  if (!response.ok) {
    const err = await response.json();
    throw new Error(err.error || 'Failed to upvote');
  }
  return response.json();
};

export const deletePost = async (id) => {
  const token = localStorage.getItem('locallens_token');
  await fetch(`${BASE_URL}/posts/${id}`, {
    method: 'DELETE',
    headers: { 'Authorization': `Bearer ${token}` }
  });
};

export const editPost = async (id, post) => {
  const token = localStorage.getItem('locallens_token');
  const response = await fetch(`${BASE_URL}/posts/${id}`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`
    },
    body: JSON.stringify(post)
  });
  return response.json();
};

export const getComments = async (postId) => {
  const response = await fetch(`${BASE_URL.replace('/api', '')}/api/comments/post/${postId}`);
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
  return response.json();
};

export const addComment = async (postId, text) => {
<<<<<<< HEAD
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

// Works for old posts ("/uploads/x.jpg") and new ones.
// Loads relative image paths through the backend photo API.
export const imageSrc = (url) => {
  if (!url) return '';

  if (url.startsWith('http')) return url;

  const fileName = url.split('/').pop();

  return `${BASE_URL}/posts/photo/${fileName}`;
};
=======
  const token = localStorage.getItem('locallens_token');
  const response = await fetch(`${BASE_URL.replace('/api', '')}/api/comments/post/${postId}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`
    },
    body: JSON.stringify({ text })
  });
  return response.json();
};

export const confirmPost = async (id) => {
  const token = localStorage.getItem('locallens_token');
  const response = await fetch(`${BASE_URL}/posts/${id}/confirm`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`
    }
  });
  if (!response.ok) {
    const err = await response.json();
    throw new Error(err.error || 'Failed to confirm');
  }
  return response.json();
};

export const denyPost = async (id) => {
  const token = localStorage.getItem('locallens_token');
  const response = await fetch(`${BASE_URL}/posts/${id}/deny`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`
    }
  });
  if (!response.ok) {
    const err = await response.json();
    throw new Error(err.error || 'Failed to deny');
  }
  return response.json();
};
export const getMergedPosts = async () => {
  const response = await fetch(`${BASE_URL}/posts/merged`);
  return response.json();
};
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
