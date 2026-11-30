import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { ThemeProvider } from './context/ThemeContext';
import { ThemedToaster } from './App';

vi.mock('sonner', () => ({
    Toaster: (props: { theme?: string }) => <div data-testid="toaster" data-theme={props.theme} />,
    toast: vi.fn(),
}));

describe('ThemedToaster', () => {
    beforeEach(() => localStorage.clear());

    it('uses the light theme when the user selected it', () => {
        localStorage.setItem('talkcs-ui-theme', 'light');
        render(<ThemeProvider defaultTheme="dark" storageKey="talkcs-ui-theme"><ThemedToaster /></ThemeProvider>);
        expect(screen.getByTestId('toaster')).toHaveAttribute('data-theme', 'light');
    });

    it('uses the default dark theme otherwise', () => {
        render(<ThemeProvider defaultTheme="dark" storageKey="talkcs-ui-theme"><ThemedToaster /></ThemeProvider>);
        expect(screen.getByTestId('toaster')).toHaveAttribute('data-theme', 'dark');
    });
});
