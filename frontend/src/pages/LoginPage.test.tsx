import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import LoginPage from './LoginPage';
import { AuthProvider } from '../context/AuthContext';
import * as authApi from '../api/auth';

vi.mock('../api/api', () => ({
    default: { get: vi.fn(() => Promise.resolve({ data: {} })) },
}));
vi.mock('../api/auth', () => ({
    login: vi.fn(),
    resendVerification: vi.fn(),
}));

const renderPage = () => render(
    <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
            <AuthProvider>
                <LoginPage />
            </AuthProvider>
        </MemoryRouter>
    </QueryClientProvider>
);

describe('LoginPage', () => {
    beforeEach(() => {
        localStorage.clear();
        vi.clearAllMocks();
    });

    it('renders email and password inputs', () => {
        renderPage();
        expect(screen.getByPlaceholderText(/you@university.edu/i)).toBeInTheDocument();
        expect(screen.getByPlaceholderText('••••••••')).toBeInTheDocument();
    });

    it('shows validation errors when submitted empty', async () => {
        renderPage();
        fireEvent.click(screen.getByRole('button'));
        await waitFor(() => {
            expect(screen.getByText('Email is required')).toBeInTheDocument();
            expect(screen.getByText('Password is required')).toBeInTheDocument();
        });
    });

    it('calls loginApi on valid submit', async () => {
        (authApi.login as ReturnType<typeof vi.fn>).mockResolvedValue({
            id: 1, token: 'tkn', username: 'u', email: 'u@t.com', role: 'STUDENT',
        });
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText('••••••••'), { target: { value: 'pw' } });
        fireEvent.click(screen.getByRole('button'));

        await waitFor(() => {
            expect(authApi.login).toHaveBeenCalledWith({ email: 'u@t.com', password: 'pw' });
        });
    });

    it('shows error on failed login', async () => {
        (authApi.login as ReturnType<typeof vi.fn>).mockRejectedValue(new Error('bad creds'));
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText('••••••••'), { target: { value: 'wrong' } });
        fireEvent.click(screen.getByRole('button'));

        await waitFor(() => {
            expect(screen.getByText(/invalid email or password/i)).toBeInTheDocument();
        });
    });

    it('explains an unconfirmed email and offers a new link', async () => {
        (authApi.login as ReturnType<typeof vi.fn>).mockRejectedValue({
            isAxiosError: true,
            response: { status: 403, data: 'EMAIL_NOT_VERIFIED' },
        });
        (authApi.resendVerification as ReturnType<typeof vi.fn>).mockResolvedValue('ok');
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText('••••••••'), { target: { value: 'pw' } });
        fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));

        expect(await screen.findByText(/confirm your email address first/i)).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Resend confirmation email' }));
        await waitFor(() => expect(authApi.resendVerification).toHaveBeenCalledWith('u@t.com'));
    });

    it('keeps the generic message for wrong credentials', async () => {
        (authApi.login as ReturnType<typeof vi.fn>).mockRejectedValue({
            isAxiosError: true,
            response: { status: 400, data: 'Invalid credentials' },
        });
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText('••••••••'), { target: { value: 'pw' } });
        fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));

        expect(await screen.findByText('Invalid email or password.')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Resend confirmation email' })).toBeNull();
    });
});
