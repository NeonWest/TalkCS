import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import RegisterPage from './RegisterPage';
import { AuthProvider } from '../context/AuthContext';
import * as authApi from '../api/auth';

vi.mock('../api/api', () => ({
    default: { get: vi.fn(() => Promise.resolve({ data: {} })) },
}));
vi.mock('../api/auth', () => ({ register: vi.fn(), resendVerification: vi.fn() }));

const renderPage = () => render(
    <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
            <AuthProvider>
                <RegisterPage />
            </AuthProvider>
        </MemoryRouter>
    </QueryClientProvider>
);

describe('RegisterPage', () => {
    beforeEach(() => {
        localStorage.clear();
        vi.clearAllMocks();
    });

    it('renders username/email/password fields', () => {
        renderPage();
        expect(screen.getByPlaceholderText(/yourname/i)).toBeInTheDocument();
        expect(screen.getByPlaceholderText(/you@university.edu/i)).toBeInTheDocument();
        expect(screen.getByPlaceholderText(/min. 8 characters/i)).toBeInTheDocument();
    });

    it('shows minLength error when password too short', async () => {
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/yourname/i), { target: { value: 'user1' } });
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText(/min. 8 characters/i), { target: { value: 'short' } });
        fireEvent.click(screen.getByRole('button'));
        await waitFor(() => {
            expect(screen.getByText(/minimum 8 characters/i)).toBeInTheDocument();
        });
    });

    it('rejects a username with characters other than letters, digits and underscores', async () => {
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/yourname/i), { target: { value: 'a b' } });
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText(/min. 8 characters/i), { target: { value: 'Password1!' } });
        fireEvent.click(screen.getByRole('button'));
        await waitFor(() => {
            expect(screen.getByText(/3-30 letters, digits or underscores/i)).toBeInTheDocument();
        });
        expect(authApi.register).not.toHaveBeenCalled();
    });

    it('calls registerApi on valid submit', async () => {
        (authApi.register as ReturnType<typeof vi.fn>).mockResolvedValue({ email: 'u@t.com', message: 'Check your email' });
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/yourname/i), { target: { value: 'user1' } });
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText(/min. 8 characters/i), { target: { value: 'Password1!' } });
        fireEvent.click(screen.getByRole('button'));
        await waitFor(() => {
            expect(authApi.register).toHaveBeenCalledWith({ username: 'user1', email: 'u@t.com', password: 'Password1!' });
        });
    });

    it('asks to confirm the email instead of logging in, and can resend the link', async () => {
        (authApi.register as ReturnType<typeof vi.fn>).mockResolvedValue({ email: 'u@t.com', message: 'Check your email' });
        (authApi.resendVerification as ReturnType<typeof vi.fn>).mockResolvedValue('ok');
        renderPage();
        fireEvent.input(screen.getByPlaceholderText(/yourname/i), { target: { value: 'user1' } });
        fireEvent.input(screen.getByPlaceholderText(/you@university.edu/i), { target: { value: 'u@t.com' } });
        fireEvent.input(screen.getByPlaceholderText(/min. 8 characters/i), { target: { value: 'Password1!' } });
        fireEvent.click(screen.getByRole('button'));

        expect(await screen.findByText('Check your email')).toBeInTheDocument();
        expect(localStorage.getItem('token')).toBeNull();

        fireEvent.click(screen.getByRole('button', { name: 'Resend confirmation email' }));
        expect(await screen.findByText('A new confirmation link was sent.')).toBeInTheDocument();
        expect(authApi.resendVerification).toHaveBeenCalledWith('u@t.com');
    });
});
