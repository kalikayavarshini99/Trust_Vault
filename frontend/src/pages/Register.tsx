import { useState, type FormEvent } from "react";
import { Link, useNavigate } from "react-router";
import { describeError } from "../api/client";
import { useAuth } from "../auth/AuthContext";
import { PublicHeader } from "../components/Layout";
import { Button, Notice, PasswordField, TextField, usePageTitle } from "../components/ui";

/** Length is what the server enforces (12 to 72 bytes); the meter just makes it visible. */
function strength(password: string): { score: 0 | 1 | 2 | 3; label: string } {
  const length = password.length;
  if (length === 0) return { score: 0, label: "" };
  if (length < 12) return { score: 1, label: `${12 - length} more character${12 - length === 1 ? "" : "s"} needed` };
  if (length < 16) return { score: 2, label: "Good" };
  return { score: 3, label: "Strong" };
}

export function Register() {
  usePageTitle("Create an account");
  const { register } = useAuth();
  const navigate = useNavigate();
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const passwordBytes = new TextEncoder().encode(password).length;
  const passwordProblem =
    password.length > 0 && password.length < 12 ? "Use at least 12 characters." : passwordBytes > 72 ? "Use at most 72 bytes." : null;
  const meter = strength(password);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (passwordProblem) return;
    setBusy(true);
    setError(null);
    try {
      await register(name, email, password);
      navigate("/login", { state: { registered: true } });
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
          <h1 className="text-[26px] font-bold tracking-[-0.01em]">Create an account</h1>
          <p className="mt-1 text-[14.5px] text-ink-soft">Free, and your files stay private until you share them.</p>
          <form onSubmit={submit} className="mt-6 flex flex-col gap-4" noValidate>
            {error && <Notice tone="error">{error}</Notice>}
            <TextField id="name" label="Name" autoComplete="name" required maxLength={100} value={name} onChange={(e) => setName(e.target.value)} />
            <TextField
              id="email"
              label="Email"
              type="email"
              autoComplete="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              hint="People share documents with you using this address."
            />
            <PasswordField
              id="password"
              label="Password"
              autoComplete="new-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              aria-invalid={passwordProblem ? true : undefined}
              hint={
                <>
                  <div className="mt-1 grid grid-cols-3 gap-1" aria-hidden="true">
                    {[1, 2, 3].map((step) => (
                      <span
                        key={step}
                        className={`h-1.5 rounded-full ${
                          meter.score >= step ? (meter.score === 1 ? "bg-revoked" : "bg-seal") : "bg-rule"
                        }`}
                      />
                    ))}
                  </div>
                  <p className="mt-1">{passwordProblem ?? (meter.label || "At least 12 characters. A short sentence works well.")}</p>
                </>
              }
            />
            <Button type="submit" disabled={busy || !name || !email || !password || passwordProblem !== null}>
              {busy ? "Creating account…" : "Create account"}
            </Button>
          </form>
        </div>
        <p className="mt-6 text-center text-[14px] text-ink-soft">
          Already registered?{" "}
          <Link to="/login" className="font-semibold text-ink underline underline-offset-4">
            Sign in
          </Link>
        </p>
      </main>
    </div>
  );
}
