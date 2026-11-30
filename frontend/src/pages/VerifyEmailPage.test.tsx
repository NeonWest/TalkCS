import { StrictMode } from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import VerifyEmailPage from './VerifyEmailPage';
import * as authApi from '../api/auth';

vi.mock('../api/auth', () => ({ verifyEmail: vi.fn() }));

const renderAt = (url: string) => render(
    <StrictMode>
        <MemoryRouter initialEntries={[url]}>
            <VerifyEmailPage />
        </MemoryRouter>
    </StrictMode>
);

describe('VerifyEmailPage', () => {
    beforeEach(() => vi.clearAllMocks());

    it('confirms the token once, even under StrictMode', async () => {
        (authApi.verifyEmail as ReturnType<typeof vi.fn>).mockResolvedValue('ok');
        renderAt('/verify-email?token=abc');

        expect(await screen.findByText('Your email is confirmed.')).toBeInTheDocument();
        expect(authApi.verifyEmail).toHaveBeenCalledTimes(1);
        expect(authApi.verifyEmail).toHaveBeenCalledWith('abc');
    });

    it('shows an error for an invalid or expired link', async () => {
        (authApi.verifyEmail as ReturnType<typeof vi.fn>).mockRejectedValue(new Error('400'));
        renderAt('/verify-email?token=old');

        expect(await screen.findByText(/invalid or has expired/i)).toBeInTheDocument();
    });

    it('shows an error without calling the API when the token is missing', () => {
        renderAt('/verify-email');

        expect(screen.getByText(/invalid or has expired/i)).toBeInTheDocument();
        expect(authApi.verifyEmail).not.toHaveBeenCalled();
    });
});
