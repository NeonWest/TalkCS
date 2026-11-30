import { useRef, useState } from 'react';
import type { ComponentPropsWithoutRef } from 'react';
import { Check, Copy } from 'lucide-react';

/**
 * Code block of rendered Markdown with a copy button. The preview library's own
 * button is removed by HTML sanitizing, so it is provided here instead.
 */
export default function CodeBlock({ children, ...props }: ComponentPropsWithoutRef<'pre'>) {
    const ref = useRef<HTMLPreElement>(null);
    const [copied, setCopied] = useState(false);

    const copy = async () => {
        const text = ref.current?.querySelector('code')?.textContent ?? ref.current?.textContent ?? '';
        await navigator.clipboard.writeText(text);
        setCopied(true);
        setTimeout(() => setCopied(false), 1500);
    };

    return (
        <div className="relative group">
            <pre ref={ref} {...props}>{children}</pre>
            <button
                type="button"
                onClick={() => void copy()}
                aria-label={copied ? 'Copied' : 'Copy code'}
                className="absolute top-2 right-2 p-1.5 rounded-md bg-background/80 border border-border text-muted-foreground hover:text-foreground opacity-0 [@media(hover:none)]:opacity-100 group-hover:opacity-100 focus:opacity-100 transition"
            >
                {copied ? <Check size={14} /> : <Copy size={14} />}
            </button>
        </div>
    );
}
