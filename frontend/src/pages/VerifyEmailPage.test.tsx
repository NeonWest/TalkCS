import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import VerifyEmailPage from './VerifyEmailPage';
import * as authApi from '../api/auth';

vi.mock('../api/auth', () => ({ verifyEmail: vi.fn() }));

const renderAt = (url: string) => render(
    <MemoryRouter initialEntries={[url]}>
        <VerifyEmailPage />
    </MemoryRouter>
);

const submit = (password: string) => {
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm email' }));
};

describe('VerifyEmailPage', () => {
    beforeEach(() => vi.clearAllMocks());

    it('does nothing until the password is entered', () => {
        renderAt('/verify-email?token=abc');
        expect(screen.getByRole('button', { name: 'Confirm email' })).toBeDisabled();
        expect(authApi.verifyEmail).not.toHaveBeenCalled();
    });

    it('confirms with the token and the password', async () => {
        (authApi.verifyEmail as ReturnType<typeof vi.fn>).mockResolvedValue('ok');
        renderAt('/verify-email?token=abc');
        submit('Password1!');

        expect(await screen.findByText('Your email is confirmed.')).toBeInTheDocument();
        expect(authApi.verifyEmail).toHaveBeenCalledWith('abc', 'Password1!');
    });

    it('keeps the form open after a wrong password', async () => {
        (authApi.verifyEmail as ReturnType<typeof vi.fn>).mockRejectedValue({
            isAxiosError: true, response: { status: 400, data: 'Incorrect password' },
        });
        renderAt('/verify-email?token=abc');
        submit('wrong');

        expect(await screen.findByText('Incorrect password.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Confirm email' })).toBeInTheDocument();
    });

    it('shows an error for an invalid or expired link', async () => {
        (authApi.verifyEmail as ReturnType<typeof vi.fn>).mockRejectedValue({
            isAxiosError: true, response: { status: 400, data: 'Invalid or expired verification link' },
        });
        renderAt('/verify-email?token=old');
        submit('Password1!');

        expect(await screen.findByText(/invalid or has expired/i)).toBeInTheDocument();
    });

    it('shows an error when the link has no token', () => {
        renderAt('/verify-email');
        expect(screen.getByText(/invalid or has expired/i)).toBeInTheDocument();
    });

    it('explains when the username was taken before confirming', async () => {
        (authApi.verifyEmail as ReturnType<typeof vi.fn>).mockRejectedValue({
            isAxiosError: true,
            response: { status: 400, data: 'Username already exists. Please register again with another username.' },
        });
        renderAt('/verify-email?token=abc');
        submit('Password1!');

        expect(await screen.findByText(/username already exists/i)).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'Register again' })).toBeInTheDocument();
    });
});
