import type { ComponentProps } from 'react';
import type MDEditor from '@uiw/react-md-editor';
import rehypeSanitize from 'rehype-sanitize';
import type { Post } from '../api/posts';

/**
 * Rehype plugins for rendering user-written Markdown. The preview component
 * runs rehype-raw before these and syntax highlighting after them, so raw HTML
 * is sanitized while code blocks keep their `language-*` class for highlighting.
 */
export const safeMarkdownRehypePlugins: ComponentProps<typeof MDEditor.Markdown>['rehypePlugins'] = [
    [rehypeSanitize],
];

// One pass, code first so mentions inside code are left alone:
//  1. fenced code block (``` or ~~~, unclosed fence runs to the end)
//  2. inline code span
//  3. @mention at the start of a line or after whitespace
const MENTION_OR_CODE =
    /(^ {0,3}((`|~)\3{2,})[^\n]*(?:\n(?:[\s\S]*?\n)? {0,3}\2\3*[ \t]*(?=\n|$)|[\s\S]*))|((`+)[\s\S]*?(?<!`)\5(?!`))|(^|\s)@(\w+)/gm;

/** Turns `@username` into a profile link, skipping code, emails and URLs. */
export function linkMentions(text: string): string {
    return text.replace(
        MENTION_OR_CODE,
        (match, _fence, _fenceRun, _fenceChar, _inline, _inlineRun, before: string | undefined, name: string | undefined) =>
            name ? `${before ?? ''}[@${name}](/profile/${name})` : match,
    );
}

/**
 * Applies a live "post updated" event to a post already on screen. The event
 * carries the editor's view, so the viewer's own vote and bookmark are kept.
 */
export function mergePostUpdate(existing: Post, incoming: Post): Post {
    return {
        ...existing,
        ...incoming,
        userVote: existing.userVote,
        bookmarkedByCurrentUser: existing.bookmarkedByCurrentUser,
    };
}
