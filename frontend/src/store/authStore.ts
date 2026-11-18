import { create } from 'zustand';
import type { User } from '../types';

interface AuthState {
  token: string | null;
  user: User | null;
  isAuthenticated: boolean;
  setToken: (token: string) => void;
  setAuth: (token: string, user: User) => void;
  setUser: (user: User) => void;
  clearAuth: () => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  token: null,
  user: null,
  isAuthenticated: false,
  setToken: (token) => set({ token }),
  setAuth: (token, user) => set({ token, user, isAuthenticated: true }),
  setUser: (user) => set({ user }),
  clearAuth: () => set({ token: null, user: null, isAuthenticated: false }),
}));
