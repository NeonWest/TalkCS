import { renderHook, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from './AuthContext';
import { useAuth } from './useAuth';
import { describe, it, expect, beforeEach, vi } from 'vitest';

// Mock api
vi.mock('../api/api', () => ({
  default: {
    get: vi.fn(() => Promise.resolve({ data: {} })),
  },
}));

let queryClient: QueryClient;

const wrapper = ({ children }: { children: React.ReactNode }) => (
  <QueryClientProvider client={queryClient}>
    <AuthProvider>{children}</AuthProvider>
  </QueryClientProvider>
);

describe('useAuth', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
    queryClient = new QueryClient();
  });

  it('should provide default auth state', () => {
    const { result } = renderHook(() => useAuth(), { wrapper });

    expect(result.current.isAuthenticated).toBe(false);
    expect(result.current.user).toBe(null);
  });

  it('should login and store token', () => {
    const { result } = renderHook(() => useAuth(), { wrapper });

    const userData = { id: 1, username: 'testuser', email: 'test@test.com', token: 'token123', role: 'STUDENT' };

    act(() => {
      result.current.login(userData);
    });

    expect(result.current.isAuthenticated).toBe(true);
    expect(result.current.user).toEqual(userData);
    expect(localStorage.getItem('token')).toBe('token123');
  });

  it('should logout and clear storage', () => {
    // Pre-fill localStorage
    localStorage.setItem('token', 'token123');
    localStorage.setItem('user', JSON.stringify({ username: 'test' }));

    const { result } = renderHook(() => useAuth(), { wrapper });

    act(() => {
      result.current.logout();
    });

    expect(result.current.isAuthenticated).toBe(false);
    expect(localStorage.getItem('token')).toBe(null);
  });

  it('clears the query cache on logout', () => {
    localStorage.setItem('token', 'token123');
    localStorage.setItem('user', JSON.stringify({ username: 'test' }));
    queryClient.setQueryData(['notifications'], [{ id: 1 }]);

    const { result } = renderHook(() => useAuth(), { wrapper });
    act(() => {
      result.current.logout();
    });

    expect(queryClient.getQueryData(['notifications'])).toBeUndefined();
  });

  it('clears the query cache on login', () => {
    queryClient.setQueryData(['notifications'], [{ id: 1 }]);

    const { result } = renderHook(() => useAuth(), { wrapper });
    act(() => {
      result.current.login({ id: 2, username: 'other', email: 'o@t.com', token: 't2', role: 'STUDENT' });
    });

    expect(queryClient.getQueryData(['notifications'])).toBeUndefined();
  });
});
