import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Routes, Route } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import ProtectedRoute from './ProtectedRoute';
import { AuthProvider } from '../context/AuthContext';

vi.mock('../api/api', () => ({
    default: { get: vi.fn(() => Promise.resolve({ data: {} })) },
}));

const wrap = (initial: string) => (
    <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter initialEntries={[initial]}>
            <AuthProvider>
                <Routes>
                    <Route path="/" element={<div>Home Page</div>} />
                    <Route path="/login" element={<div>Login Page</div>} />
                    <Route path="/secret" element={
                        <ProtectedRoute><div>Secret Content</div></ProtectedRoute>
                    } />
                    <Route path="/admin" element={
                        <ProtectedRoute roles={['ADMIN']}><div>Admin Content</div></ProtectedRoute>
                    } />
                </Routes>
            </AuthProvider>
        </MemoryRouter>
    </QueryClientProvider>
);

/** Stores a valid-looking JWT (header.payload.signature) with a future exp. */
function signIn(role: string) {
    const future = Math.floor(Date.now() / 1000) + 3600;
    const payload = btoa(JSON.stringify({ sub: 'u', exp: future })).replace(/=/g, '');
    const fakeToken = `eyJhbGciOiJIUzI1NiJ9.${payload}.sig`;
    localStorage.setItem('token', fakeToken);
    localStorage.setItem('user', JSON.stringify({ username: 'u', token: fakeToken, role }));
}

describe('ProtectedRoute', () => {
    beforeEach(() => localStorage.clear());

    it('redirects unauthenticated users to /login', () => {
        render(wrap('/secret'));
        expect(screen.getByText('Login Page')).toBeInTheDocument();
        expect(screen.queryByText('Secret Content')).not.toBeInTheDocument();
    });

    it('renders children when token present', () => {
        signIn('STUDENT');
        render(wrap('/secret'));
        expect(screen.getByText('Secret Content')).toBeInTheDocument();
    });

    it('redirects unauthenticated users to /login on a role-guarded route', () => {
        render(wrap('/admin'));
        expect(screen.getByText('Login Page')).toBeInTheDocument();
    });

    it('redirects users without the required role to /', () => {
        signIn('STUDENT');
        render(wrap('/admin'));
        expect(screen.getByText('Home Page')).toBeInTheDocument();
        expect(screen.queryByText('Admin Content')).not.toBeInTheDocument();
    });

    it('renders children for users with the required role', () => {
        signIn('ADMIN');
        render(wrap('/admin'));
        expect(screen.getByText('Admin Content')).toBeInTheDocument();
    });
});
