import { useState } from 'react';
import { resendVerification } from '../api/auth';

/** Button that emails a new confirmation link to an unverified account. */
export default function ResendVerification({ email }: { email: string }) {
    const [status, setStatus] = useState<'idle' | 'sending' | 'sent' | 'error'>('idle');

    const resend = async () => {
        setStatus('sending');
        try {
            await resendVerification(email);
            setStatus('sent');
        } catch {
            setStatus('error');
        }
    };

    if (status === 'sent') {
        return <p className="text-muted-foreground text-sm text-center">A new confirmation link was sent.</p>;
    }
    return (
        <div className="text-center">
            <button
                type="button"
                onClick={() => void resend()}
                disabled={status === 'sending'}
                className="text-primary hover:text-primary/80 hover:underline text-sm disabled:opacity-60"
            >
                {status === 'sending' ? 'Sending...' : 'Resend confirmation email'}
            </button>
            {status === 'error' && <p className="text-destructive text-xs mt-1">Could not send the email. Please try again.</p>}
        </div>
    );
}
