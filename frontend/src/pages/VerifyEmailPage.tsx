import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import axios from 'axios';
import { verifyEmail } from '../api/auth';

/**
 * Opened from the confirmation email; completes the registration. Asks for the password chosen
 * when registering, so that only the person who registered can complete it.
 */
export default function VerifyEmailPage() {
    const [searchParams] = useSearchParams();
    const token = searchParams.get('token') ?? '';
    const [password, setPassword] = useState('');
    const [status, setStatus] = useState<'form' | 'done' | 'taken' | 'invalid'>(token ? 'form' : 'invalid');
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(false);

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        setError('');
        setLoading(true);
        try {
            await verifyEmail(token, password);
            setStatus('done');
        } catch (err: unknown) {
            const message = axios.isAxiosError(err) && typeof err.response?.data === 'string' ? err.response.data : '';
            if (message === 'Incorrect password') {
                setError('Incorrect password.');
            } else if (message.includes('already exists')) {
                // Someone completed a registration with the same email or username first
                setError(message);
                setStatus('taken');
            } else {
                setStatus('invalid');
            }
        } finally {
            setLoading(false);
        }
    };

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

                <div className="bg-card rounded-xl shadow-sm p-8 border border-border">
                    {status === 'form' && (
                        <form onSubmit={handleSubmit} className="space-y-4">
                            <p className="text-muted-foreground text-sm">
                                Enter the password you chose when registering to confirm your email address and complete your registration.
                            </p>
                            <div>
                                <label htmlFor="verify-password" className="block text-sm font-medium text-foreground mb-1">Password</label>
                                <input
                                    id="verify-password"
                                    type="password"
                                    required
                                    value={password}
                                    onChange={e => setPassword(e.target.value)}
                                    className="w-full bg-muted border border-border rounded text-foreground text-sm px-3 py-2 focus:outline-none focus:border-primary focus:ring-1 focus:ring-primary"
                                />
                            </div>
                            {error && <p className="text-destructive text-sm text-center">{error}</p>}
                            <button
                                type="submit"
                                disabled={loading || !password}
                                className="w-full bg-primary hover:bg-primary/90 disabled:opacity-60 text-white text-sm font-medium rounded py-2 transition"
                            >
                                {loading ? 'Confirming...' : 'Confirm email'}
                            </button>
                            <p className="text-muted-foreground text-xs text-center">
                                Didn't register on TalkCS? You can ignore this page: no account is created without confirmation.
                            </p>
                        </form>
                    )}
                    {status === 'done' && (
                        <div className="text-center space-y-3">
                            <p className="text-foreground text-sm font-medium">Your email is confirmed.</p>
                            <Link to="/login" className="inline-block bg-primary hover:bg-primary/90 text-white text-sm font-medium rounded px-4 py-2 transition">
                                Sign in
                            </Link>
                        </div>
                    )}
                    {status === 'taken' && (
                        <div className="text-center space-y-3">
                            <p className="text-destructive text-sm">{error}</p>
                            <Link to="/register" className="text-primary hover:text-primary/80 hover:underline text-sm">Register again</Link>
                        </div>
                    )}
                    {status === 'invalid' && (
                        <div className="text-center space-y-3">
                            <p className="text-destructive text-sm">This confirmation link is invalid or has expired.</p>
                            <p className="text-muted-foreground text-sm">Sign in with your email and password to get a new link.</p>
                            <Link to="/login" className="text-primary hover:text-primary/80 hover:underline text-sm">Go to sign in</Link>
                        </div>
                    )}
                </div>
            </div>
        </div>
    );
}
