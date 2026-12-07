import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { api, ensureCsrfCookie, SESSION_EXPIRED_EVENT, statusOf, type User } from "../api/client";

interface AuthState {
  user: User | null;
  loading: boolean;
  /** True after the server ended the session on its own; the sign-in page explains why. */
  sessionExpired: boolean;
  signIn: (email: string, password: string) => Promise<User>;
  register: (name: string, email: string, password: string) => Promise<void>;
  signOut: () => Promise<void>;
  refresh: () => Promise<void>;
}

const AuthContext = createContext<AuthState | null>(null);

/**
 * Who is signed in, as the server sees it. The UI uses this only to choose what to show;
 * the server checks the session cookie on every request regardless.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const [sessionExpired, setSessionExpired] = useState(false);

  const refresh = useCallback(async () => {
    try {
      const response = await api.get<User>("/api/auth/me");
      setUser(response.data);
    } catch (error) {
      if (statusOf(error) === 401) setUser(null);
      else throw error;
    }
  }, []);

  useEffect(() => {
    (async () => {
      try {
        await ensureCsrfCookie();
        await refresh();
      } catch {
        setUser(null);
      } finally {
        setLoading(false);
      }
    })();
  }, [refresh]);

  // Remember whether someone was signed in, so an expired session is told apart from a visitor.
  const signedIn = useRef(false);
  useEffect(() => {
    signedIn.current = user !== null;
  }, [user]);

  useEffect(() => {
    const onExpired = () => {
      if (signedIn.current) setSessionExpired(true);
      setUser(null);
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired);
  }, []);

  const signIn = useCallback(async (email: string, password: string) => {
    await ensureCsrfCookie();
    const response = await api.post<User>("/api/auth/login", { email, password });
    setSessionExpired(false);
    setUser(response.data);
    return response.data;
  }, []);

  const register = useCallback(async (name: string, email: string, password: string) => {
    await ensureCsrfCookie();
    await api.post("/api/auth/register", { name, email, password });
  }, []);

  const signOut = useCallback(async () => {
    try {
      await api.post("/api/auth/logout");
    } finally {
      setSessionExpired(false);
      setUser(null);
    }
  }, []);

  const value = useMemo(
    () => ({ user, loading, sessionExpired, signIn, register, signOut, refresh }),
    [user, loading, sessionExpired, signIn, register, signOut, refresh],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used inside AuthProvider");
  return context;
}
