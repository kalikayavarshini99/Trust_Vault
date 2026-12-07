import { useState, type FormEvent } from "react";
import { Link, useLocation, useNavigate } from "react-router";
import { describeError } from "../api/client";
import { useAuth } from "../auth/AuthContext";
import { PublicHeader } from "../components/Layout";
import { Button, Notice, PasswordField, TextField, usePageTitle } from "../components/ui";

export function Login() {
  usePageTitle("Sign in");
  const { signIn, sessionExpired } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const state = location.state as { from?: string; registered?: boolean } | null;
  const from = state?.from ?? "/dashboard";
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await signIn(email, password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(await describeError(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="min-h-screen">
      <PublicHeader />
      <main className="mx-auto w-full max-w-[440px] px-5 pb-16 pt-6">
        <div className="rounded-[8px] border border-rule bg-sheet p-7">
          <h1 className="text-[26px] font-bold tracking-[-0.01em]">Sign in</h1>
          <p className="mt-1 text-[14.5px] text-ink-soft">Welcome back. Your documents are waiting.</p>
          <form onSubmit={submit} className="mt-6 flex flex-col gap-4" noValidate>
            {state?.registered && <Notice tone="success">Account created. Sign in to continue.</Notice>}
            {sessionExpired && !error && (
              <Notice tone="info">Your session ended, so you were signed out. Sign in again to continue.</Notice>
            )}
            {error && <Notice tone="error">{error}</Notice>}
            <TextField
              id="email"
              label="Email"
              type="email"
              autoComplete="username"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            <PasswordField
              id="password"
              label="Password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <Button type="submit" disabled={busy || !email || !password}>
              {busy ? "Signing in…" : "Sign in"}
            </Button>
          </form>
        </div>
        <p className="mt-6 text-center text-[14px] text-ink-soft">
          New to TrustVault?{" "}
          <Link to="/register" className="font-semibold text-ink underline underline-offset-4">
            Create an account
          </Link>
        </p>
      </main>
    </div>
  );
}
