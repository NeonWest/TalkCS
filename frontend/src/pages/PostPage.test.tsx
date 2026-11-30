import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useNavigate } from 'react-router-dom';
import PostPage from './PostPage';
import * as postsApi from '../api/posts';
import * as commentsApi from '../api/comments';
import type { Post } from '../api/posts';
import type { CommentResponse, PaginatedComments } from '../api/comments';

vi.mock('../context/useAuth', () => ({
    useAuth: () => ({ user: { username: 'me', role: 'STUDENT' }, isAuthenticated: true, token: null }),
}));
vi.mock('../context/useTheme', () => ({ useTheme: () => ({ theme: 'light' }) }));
vi.mock('../hooks/useCommentUpdates', () => ({ useCommentUpdates: vi.fn() }));
vi.mock('../api/posts', () => ({
    getPostById: vi.fn(), updatePost: vi.fn(), deletePost: vi.fn(), acceptAnswer: vi.fn(),
    unacceptAnswer: vi.fn(), bookmarkPost: vi.fn(), unbookmarkPost: vi.fn(),
}));
vi.mock('../api/comments', () => ({
    getComments: vi.fn(), createComment: vi.fn(), updateComment: vi.fn(), deleteComment: vi.fn(),
}));
vi.mock('../api/votes', () => ({ voteOnPost: vi.fn(), voteOnComment: vi.fn(), getVoteErrorMessage: () => 'err' }));

const getPostById = vi.mocked(postsApi.getPostById);
const updatePost = vi.mocked(postsApi.updatePost);
const getComments = vi.mocked(commentsApi.getComments);
const deleteComment = vi.mocked(commentsApi.deleteComment);

const makePost = (id: number, overrides: Partial<Post> = {}): Post => ({
    id, categoryId: 7, categoryName: 'Cat', title: `Post ${id}`, body: `Body ${id}`, createdAt: '2026-01-01',
    authorUsername: 'me', commentCount: 0, voteScore: 0, userVote: 0, tags: [], ...overrides,
});

const makeComment = (id: number, body: string): CommentResponse => ({
    id, body, createdAt: '2026-01-01', authorUsername: 'me', voteScore: 0, userVote: 0, children: [],
});

const page = (comments: CommentResponse[], currentPage: number, totalPages: number): PaginatedComments => ({
    comments, currentPage, totalPages, totalItems: comments.length, hasNext: false, hasPrevious: false,
});

function GoTo({ to }: { to: string }) {
    const navigate = useNavigate();
    return <button onClick={() => navigate(to)}>go</button>;
}

const renderAt = (path: string) => render(
    <MemoryRouter initialEntries={[path]}>
        <GoTo to="/post/2" />
        <Routes><Route path="/post/:id" element={<PostPage />} /></Routes>
    </MemoryRouter>,
);

describe('PostPage', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        getComments.mockResolvedValue(page([], 0, 0));
    });

    it('edits a post in its own category, not the one in the link', async () => {
        getPostById.mockResolvedValue(makePost(1, { categoryId: 7 }));
        updatePost.mockResolvedValue(makePost(1, { title: 'Edited' }));
        renderAt('/post/1?categoryId=3');

        fireEvent.click(await screen.findByTitle('Edit post'));
        const saveButtons = screen.getAllByRole('button', { name: 'Save' });
        fireEvent.click(saveButtons[saveButtons.length - 1]);

        await waitFor(() => expect(updatePost).toHaveBeenCalledWith(1, expect.objectContaining({ categoryId: 7 })));
    });

    it('resets and ignores the old response when moving to another post', async () => {
        let resolveFirst: (p: Post) => void = () => {};
        getPostById.mockImplementation(id =>
            id === 1 ? new Promise<Post>(r => { resolveFirst = r; }) : Promise.resolve(makePost(2)),
        );
        renderAt('/post/1');

        fireEvent.click(screen.getByRole('button', { name: 'go' }));
        expect(await screen.findByText('Post 2')).toBeInTheDocument();

        resolveFirst(makePost(1));
        await new Promise(r => setTimeout(r, 0));
        expect(screen.queryByText('Post 1')).not.toBeInTheDocument();
        expect(screen.getByText('Post 2')).toBeInTheDocument();
    });

    it('moves back a page after deleting the last comment on the last page', async () => {
        getPostById.mockResolvedValue(makePost(1));
        const firstPage = page([makeComment(1, 'first page comment')], 0, 2);
        getComments.mockImplementation(async (_postId, p = 0) => {
            if (p === 1) return deleteComment.mock.calls.length > 0 ? page([], 1, 1) : page([makeComment(2, 'last one')], 1, 2);
            return deleteComment.mock.calls.length > 0 ? page([makeComment(1, 'first page comment')], 0, 1) : firstPage;
        });
        deleteComment.mockResolvedValue(undefined);
        vi.spyOn(window, 'confirm').mockReturnValue(true);
        Element.prototype.scrollIntoView = vi.fn();

        renderAt('/post/1');
        fireEvent.click(await screen.findByRole('button', { name: '2' }));
        expect(await screen.findByText('last one')).toBeInTheDocument();

        fireEvent.click(screen.getByTitle('Delete comment'));

        expect(await screen.findByText('first page comment')).toBeInTheDocument();
        expect(getComments).toHaveBeenLastCalledWith(1, 0);
    });
});
