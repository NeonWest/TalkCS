import { useState, useEffect, useCallback } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import type { AuthResponse } from '../api/auth';
import { AuthContext } from './AuthContextDefinition';
import api from '../api/api';
import { isTokenExpired } from '../lib/utils';

export function AuthProvider({ children }: { children: ReactNode }) {
    const [token, setToken] = useState<string | null>(() => {
        const storedToken = localStorage.getItem('token');
        if (storedToken && isTokenExpired(storedToken)) {
            localStorage.removeItem('token');
            localStorage.removeItem('user');
            return null;
        }
        return storedToken;
    });

    const [user, setUser] = useState<AuthResponse | null>(() => {
        const storedToken = localStorage.getItem('token');
        if (!storedToken) return null;
        const stored = localStorage.getItem('user');
        return stored ? JSON.parse(stored) : null;
    });

    const queryClient = useQueryClient();

    // Cached queries (notifications, votes, bookmarks...) belong to the previous
    // user, so drop them whenever the signed-in user changes.
    const logout = useCallback(() => {
        queryClient.clear();
        setUser(null);
        setToken(null);
        localStorage.removeItem('token');
        localStorage.removeItem('user');
    }, [queryClient]);

    const login = useCallback((data: AuthResponse) => {
        queryClient.clear();
        setUser(data);
        setToken(data.token);
        localStorage.setItem('token', data.token);
        localStorage.setItem('user', JSON.stringify(data));
    }, [queryClient]);

    // Verify token on mount to ensure session is still valid
    useEffect(() => {
        if (token) {
            api.get('/api/users/me')
                .catch((error) => {
                    if (error.response?.status === 401) {
                        logout();
                    }
                });
        }
    }, [token, logout]);

    return (
        <AuthContext.Provider value={{ user, token, login, logout, isAuthenticated: !!token }}>
            {children}
        </AuthContext.Provider>
    );
}
