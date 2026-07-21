export type Role = 'ADMIN' | 'USER';

export interface AuthResponse {
  token: string;
  username: string;
  role: Role;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
}

export interface UserProfile {
  username: string;
  email: string;
  role: Role;
  createdAt: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface UserSummary {
  id: number;
  username: string;
  email: string;
  role: Role;
  createdAt: string;
}
