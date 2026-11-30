import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { verifyEmail } from '../api/auth';

/** Opened from the confirmation email: confirms the address with the token in the link. */
export default function VerifyEmailPage() {
    const [searchParams] = useSearchParams();
    const token = searchParams.get('token') ?? '';
    const [status, setStatus] = useState<'verifying' | 'done' | 'error'>(token ? 'verifying' : 'error');
    // The token works only once, so the request must not repeat (React StrictMode runs effects twice)
    const requested = useRef(false);

    useEffect(() => {
        if (!token || requested.current) return;
        requested.current = true;
        verifyEmail(token)
            .then(() => setStatus('done'))
            .catch(() => setStatus('error'));
    }, [token]);

    return (
        <div className="min-h-screen bg-background flex items-center justify-center p-4">
            <div className="w-full max-w-md">
                <div className="text-center mb-8">
                    <h1 className="text-5xl font-bold text-primary tracking-wider inline-flex items-center gap-3">
                        <span className="h-3 w-3 rounded-full bg-primary inline-block" />
                        TalkCS
                    </h1>
                    <p className="text-muted-foreground text-sm mt-2">Email confirmation</p>
                </div>

                <div className="bg-card rounded-xl shadow-sm p-8 border border-border text-center space-y-3">
                    {status === 'verifying' && <p className="text-muted-foreground text-sm">Confirming your email...</p>}
                    {status === 'done' && (
                        <>
                            <p className="text-foreground text-sm font-medium">Your email is confirmed.</p>
                            <Link to="/login" className="inline-block bg-primary hover:bg-primary/90 text-white text-sm font-medium rounded px-4 py-2 transition">
                                Sign in
                            </Link>
                        </>
                    )}
                    {status === 'error' && (
                        <>
                            <p className="text-destructive text-sm">This confirmation link is invalid or has expired.</p>
                            <p className="text-muted-foreground text-sm">
                                Sign in with your email and password to get a new link.
                            </p>
                            <Link to="/login" className="text-primary hover:text-primary/80 hover:underline text-sm">Go to sign in</Link>
                        </>
                    )}
                </div>
            </div>
        </div>
    );
}
