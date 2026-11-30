import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import CodeBlock from './CodeBlock';

describe('CodeBlock', () => {
    it('copies the code of the block to the clipboard', async () => {
        const writeText = vi.fn().mockResolvedValue(undefined);
        Object.assign(navigator, { clipboard: { writeText } });
        render(<CodeBlock><code>const x = 1;</code></CodeBlock>);

        fireEvent.click(screen.getByRole('button', { name: 'Copy code' }));

        await waitFor(() => expect(writeText).toHaveBeenCalledWith('const x = 1;'));
        expect(await screen.findByRole('button', { name: 'Copied' })).toBeInTheDocument();
    });
});
