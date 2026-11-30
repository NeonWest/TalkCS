import axios from 'axios';
import SockJS from 'sockjs-client';

// Requests use relative URLs, so they always go to the address the page was
// loaded from: the backend itself in production (it serves the frontend), and
// the Vite dev server during development, which forwards /api and /ws to it.
const api = axios.create({
    headers: {
        'Content-Type': 'application/json',
    },
});

// Automatically attach JWT token to every request
api.interceptors.request.use((config) => {
    const token = localStorage.getItem('token');
    if (token) {
        config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
});

// Automatically handle 401 Unauthorized errors
api.interceptors.response.use(
    (response) => response,
    (error) => {
        if (error.response && error.response.status === 401) {
            // Token is invalid or expired
            localStorage.removeItem('token');
            localStorage.removeItem('user');

            // Force reload to clear React state and redirect to login via ProtectedRoute
            if (!window.location.pathname.includes('/login')) {
                window.location.href = '/login';
            }
        }
        return Promise.reject(error);
    }
);

/** Opens the SockJS connection to the STOMP endpoint, on the same address as the page. */
export const createSocket = () => new SockJS('/ws');

export default api;
