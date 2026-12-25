import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import {
  api,
  endSession,
  restoreSession,
  setSignedOutHandler,
  startSession,
  type AuthResponse,
} from '../api/client';
import { finishGoogle } from '../api/google';

type Status = 'loading' | 'signedOut' | 'signedIn';

export type RegisterInput = {
  firstName: string;
  lastName: string;
  email: string;
  password: string;
  consent: boolean;
};

type AuthValue = {
  status: Status;
  login: (email: string, password: string) => Promise<void>;
  register: (input: RegisterInput) => Promise<void>;
  /** Tarayıcıdaki Google girişinden dönen kodla oturum açar. */
  finishGoogleSignIn: (code: string, secret: string) => Promise<void>;
  logout: () => Promise<void>;
};

const AuthContext = createContext<AuthValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<Status>('loading');

  useEffect(() => {
    setSignedOutHandler(() => setStatus('signedOut'));
    restoreSession()
      .then(ok => setStatus(ok ? 'signedIn' : 'signedOut'))
      .catch(() => setStatus('signedOut'));
    return () => setSignedOutHandler(null);
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const auth = await api<AuthResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: { email: email.trim(), password },
      auth: false,
    });
    await startSession(auth);
    setStatus('signedIn');
  }, []);

  const register = useCallback(async (input: RegisterInput) => {
    const auth = await api<AuthResponse>('/api/v1/auth/register', {
      method: 'POST',
      body: {
        ...input,
        email: input.email.trim(),
        firstName: input.firstName.trim(),
        lastName: input.lastName.trim(),
      },
      auth: false,
    });
    await startSession(auth);
    setStatus('signedIn');
  }, []);

  const finishGoogleSignIn = useCallback(
    async (code: string, secret: string) => {
      await startSession(await finishGoogle(code, secret));
      setStatus('signedIn');
    },
    [],
  );

  const logout = useCallback(async () => {
    await endSession();
    setStatus('signedOut');
  }, []);

  const value = useMemo(
    () => ({ status, login, register, finishGoogleSignIn, logout }),
    [status, login, register, finishGoogleSignIn, logout],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth AuthProvider içinde kullanılmalı');
  return ctx;
}
