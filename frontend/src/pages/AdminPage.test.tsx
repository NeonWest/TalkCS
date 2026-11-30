import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { AxiosError, AxiosHeaders } from 'axios';
import { toast } from 'sonner';
import AdminPage from './AdminPage';
import * as adminApi from '../api/admin';

vi.mock('../api/admin', () => ({
    getAdminStats: vi.fn(),
    getAdminUsers: vi.fn(),
    setUserRole: vi.fn(),
    deleteAdminUser: vi.fn(),
}));
vi.mock('../api/categories', () => ({
    getAllCategoriesAdmin: vi.fn(),
    updateCategory: vi.fn(),
    deleteCategory: vi.fn(),
    restoreCategory: vi.fn(),
}));
vi.mock('sonner', () => ({ toast: { error: vi.fn() } }));

const mocked = <T extends (...args: never[]) => unknown>(fn: T) => fn as unknown as ReturnType<typeof vi.fn>;

const serverError = (status: number, data: string) =>
    new AxiosError('Request failed', 'ERR_BAD_REQUEST', undefined, undefined, {
        status, statusText: '', data, headers: {}, config: { headers: new AxiosHeaders() },
    });

const stats: adminApi.AdminStats = {
    totalUsers: 3, totalPosts: 7, totalComments: 11, totalResources: 2,
    postsThisWeek: 1, newUsersThisWeek: 0, mostActiveCategories: [],
};

const admin: adminApi.UserAdmin = {
    id: 1, username: 'boss', email: 'boss@uni.edu', role: 'ADMIN',
    reputation: 0, createdAt: '2026-01-01T00:00:00', postCount: 0, commentCount: 0,
};

describe('AdminPage', () => {
    beforeEach(() => vi.clearAllMocks());

    it('shows an error with Retry instead of loading forever when stats fail', async () => {
        mocked(adminApi.getAdminStats).mockRejectedValueOnce(new Error('Network Error'));
        render(<AdminPage />);

        expect(await screen.findByRole('alert')).toHaveTextContent('Could not load analytics.');
        expect(screen.queryByText('Loading...')).not.toBeInTheDocument();

        mocked(adminApi.getAdminStats).mockResolvedValueOnce(stats);
        fireEvent.click(screen.getByRole('button', { name: 'Retry' }));

        expect(await screen.findByText('Total Posts')).toBeInTheDocument();
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('shows the server message when the users list fails to load', async () => {
        mocked(adminApi.getAdminStats).mockResolvedValue(stats);
        mocked(adminApi.getAdminUsers).mockRejectedValue(serverError(403, 'Access Denied: Admins only'));
        render(<AdminPage />);

        fireEvent.click(screen.getByRole('button', { name: 'Users' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Access Denied: Admins only');
    });

    it('does not show one tab\'s load error on another tab', async () => {
        mocked(adminApi.getAdminStats).mockRejectedValue(new Error('Network Error'));
        mocked(adminApi.getAdminUsers).mockResolvedValue({ content: [admin], totalPages: 1, totalElements: 1 });
        render(<AdminPage />);

        await screen.findByRole('alert');
        fireEvent.click(screen.getByRole('button', { name: 'Users' }));

        expect((await screen.findAllByText('boss')).length).toBeGreaterThan(0);
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('toasts the reason when a role change is refused, and keeps the old role', async () => {
        mocked(adminApi.getAdminStats).mockResolvedValue(stats);
        mocked(adminApi.getAdminUsers).mockResolvedValue({ content: [admin], totalPages: 1, totalElements: 1 });
        mocked(adminApi.setUserRole).mockRejectedValue(
            serverError(403, 'Access Denied: You cannot remove your own admin role'));
        render(<AdminPage />);

        fireEvent.click(screen.getByRole('button', { name: 'Users' }));
        await screen.findAllByText('boss');
        const [select] = screen.getAllByRole('combobox');
        fireEvent.change(select, { target: { value: 'STUDENT' } });

        await waitFor(() =>
            expect(toast.error).toHaveBeenCalledWith('Access Denied: You cannot remove your own admin role'));
        expect(screen.getAllByRole('combobox')[0]).toHaveValue('ADMIN');
    });

    it('toasts the reason when deleting a user is refused', async () => {
        vi.spyOn(window, 'confirm').mockReturnValue(true);
        mocked(adminApi.getAdminStats).mockResolvedValue(stats);
        mocked(adminApi.getAdminUsers).mockResolvedValue({ content: [admin], totalPages: 1, totalElements: 1 });
        mocked(adminApi.deleteAdminUser).mockRejectedValue(serverError(400, 'Cannot remove the last admin'));
        render(<AdminPage />);

        fireEvent.click(screen.getByRole('button', { name: 'Users' }));
        await screen.findAllByText('boss');
        fireEvent.click(screen.getByRole('button', { name: 'Delete' }));

        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Cannot remove the last admin'));
    });
});
