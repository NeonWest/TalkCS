import { describe, it, expect } from 'vitest';
import { render } from '@testing-library/react';
import MDEditor from '@uiw/react-md-editor';
import { linkMentions, mergePostUpdate, safeMarkdownRehypePlugins } from './markdown';
import type { Post } from '../api/posts';

describe('linkMentions', () => {
    it('links mentions at the start and after whitespace', () => {
        expect(linkMentions('@alice hi')).toBe('[@alice](/profile/alice) hi');
        expect(linkMentions('hi @a @b')).toBe('hi [@a](/profile/a) [@b](/profile/b)');
        expect(linkMentions('first line\n@bob')).toBe('first line\n[@bob](/profile/bob)');
    });

    it('leaves emails and URLs alone', () => {
        expect(linkMentions('mail prof@uni.edu')).toBe('mail prof@uni.edu');
        expect(linkMentions('see https://x.com/@bob')).toBe('see https://x.com/@bob');
    });

    it('leaves an existing mention link alone', () => {
        expect(linkMentions('[@x](/profile/x)')).toBe('[@x](/profile/x)');
    });

    it('skips inline code', () => {
        expect(linkMentions('use `@Override` here')).toBe('use `@Override` here');
        expect(linkMentions('``a ` @b`` @c')).toBe('``a ` @b`` [@c](/profile/c)');
        expect(linkMentions('`x`@foo')).toBe('`x`@foo');
    });

    it('skips fenced code blocks', () => {
        const md = '```java\n@Override\nvoid run() {}\n```\n@alice';
        expect(linkMentions(md)).toBe('```java\n@Override\nvoid run() {}\n```\n[@alice](/profile/alice)');
        expect(linkMentions('~~~\n@Test\n~~~')).toBe('~~~\n@Test\n~~~');
    });

    it('treats an unclosed fence as running to the end', () => {
        expect(linkMentions('```\n@Override\n@Test')).toBe('```\n@Override\n@Test');
    });
});

describe('mergePostUpdate', () => {
    const base: Post = {
        id: 1, categoryId: 2, categoryName: 'c', title: 'old', body: 'old', createdAt: '2026-01-01',
        authorUsername: 'a', commentCount: 0, voteScore: 1, userVote: 1, bookmarkedByCurrentUser: true,
    };

    it("keeps the viewer's vote and bookmark and takes the new content", () => {
        const merged = mergePostUpdate(base, {
            ...base, title: 'new', body: 'new', voteScore: 5, userVote: -1, bookmarkedByCurrentUser: false,
        });
        expect(merged).toMatchObject({ title: 'new', body: 'new', voteScore: 5, userVote: 1, bookmarkedByCurrentUser: true });
    });
});

describe('safeMarkdownRehypePlugins', () => {
    const renderMd = (source: string) =>
        render(<MDEditor.Markdown source={source} rehypePlugins={safeMarkdownRehypePlugins} />).container;

    it('strips dangerous HTML', () => {
        const html = renderMd(
            '<script>alert(1)</script>\n\n<img src="x" onerror="alert(1)">\n\n' +
            '<iframe srcdoc="<script>alert(1)</script>"></iframe>\n\n<a href="javascript:alert(1)">x</a>',
        ).innerHTML;
        expect(html).not.toContain('<script');
        expect(html).not.toContain('onerror');
        expect(html).not.toContain('<iframe');
        expect(html).not.toContain('javascript:');
    });

    it('keeps code highlighting and normal Markdown', () => {
        const container = renderMd('**bold** [link](https://example.com)\n\n```js\nconst a = 1;\n```');
        expect(container.querySelector('strong')?.textContent).toBe('bold');
        expect(container.querySelector('a[href="https://example.com"]')).not.toBeNull();
        const code = container.querySelector('code.language-js');
        expect(code).not.toBeNull();
        expect(code?.querySelector('span.token')).not.toBeNull();
    });
});
