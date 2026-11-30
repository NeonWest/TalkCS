import api from '../api/api';

export interface RegisterRequest {
    username: string;
    email: string;
    password: string;
}

export interface LoginRequest {
    email: string;
    password: string;
}

export interface AuthResponse {
    id: number;
    token: string;
    username: string;
    email: string;
    role: string;
}

/** Registration creates an unverified account; no token is returned until the email is confirmed. */
export interface RegisterResponse {
    email: string;
    message: string;
}

export const register = async (data: RegisterRequest): Promise<RegisterResponse> => {
    const response = await api.post<RegisterResponse>('/api/auth/register', data);
    return response.data;
};

/** Confirms the address; the password shows that the account was created by the mailbox owner. */
export const verifyEmail = async (token: string, password: string): Promise<string> => {
    const response = await api.post<string>('/api/auth/verify-email', { token, password });
    return response.data;
};

export const resendVerification = async (email: string): Promise<string> => {
    const response = await api.post<string>('/api/auth/resend-verification', { email });
    return response.data;
};

export const login = async (data: LoginRequest): Promise<AuthResponse> => {
    const response = await api.post<AuthResponse>('/api/auth/login', data);
    return response.data;
};

export const forgotPassword = async (email: string): Promise<string> => {
    const response = await api.post<string>('/api/auth/forgot-password', { email });
    return response.data;
};

export const resetPassword = async (token: string, newPassword: string): Promise<string> => {
    const response = await api.post<string>('/api/auth/reset-password', { token, newPassword });
    return response.data;
};
