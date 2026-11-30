import { describe, it, expect, vi, beforeEach } from 'vitest';

const sockJsMock = vi.fn();
vi.mock('sockjs-client', () => ({ default: function SockJS(url: string) { sockJsMock(url); } }));

import api, { createSocket } from './api';

describe('shared API client', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        localStorage.clear();
    });

    it('uses relative URLs (no base URL), so requests go to the address of the page', () => {
        expect(api.defaults.baseURL).toBeUndefined();
    });

    it('attaches the stored token to every request', async () => {
        localStorage.setItem('token', 'abc');
        const handler = (api.interceptors.request as unknown as { handlers: { fulfilled: (c: unknown) => unknown }[] }).handlers[0];
        const config = (await handler.fulfilled({ headers: {} })) as { headers: Record<string, string> };
        expect(config.headers.Authorization).toBe('Bearer abc');
    });

    it('createSocket opens SockJS on the relative /ws endpoint', () => {
        createSocket();
        expect(sockJsMock).toHaveBeenCalledWith('/ws');
    });
});
