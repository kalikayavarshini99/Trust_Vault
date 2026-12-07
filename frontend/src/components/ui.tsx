import { useEffect, useState, type ButtonHTMLAttributes, type InputHTMLAttributes, type ReactNode } from "react";
import { Link } from "react-router";
import { EyeIcon, SearchIcon } from "./icons";

type Variant = "primary" | "secondary" | "danger" | "danger-solid" | "quiet";

const variants: Record<Variant, string> = {
  primary: "bg-ink text-paper hover:bg-[#25395a] disabled:bg-ink-soft",
  secondary: "bg-sheet text-ink border border-ink/30 hover:border-ink",
  danger: "bg-sheet text-revoked border border-revoked/40 hover:border-revoked hover:bg-revoked-tint",
  "danger-solid": "bg-revoked text-sheet hover:bg-[#8a1f24]",
  quiet: "text-ink-soft hover:text-ink underline-offset-4 hover:underline",
};

export function Button({
  variant = "primary",
  className = "",
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant }) {
  const sizing = variant === "quiet" ? "px-1 py-1" : "px-4 py-2";
  return (
    <button
      className={`inline-flex items-center justify-center gap-2 rounded-[4px] text-[15px] font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-60 ${sizing} ${variants[variant]} ${className}`}
      {...props}
    />
  );
}

/** A link styled as the primary button. */
export function ButtonLink({ to, children, className = "" }: { to: string; children: ReactNode; className?: string }) {
  return (
    <Link
      to={to}
      className={`inline-flex items-center justify-center gap-2 rounded-[4px] bg-ink px-4 py-2 text-[15px] font-semibold text-paper transition-colors hover:bg-[#25395a] ${className}`}
    >
      {children}
    </Link>
  );
}

const fieldClass =
  "w-full rounded-[4px] border border-rule bg-sheet px-3 py-2 text-[15px] text-ink placeholder:text-ink-soft/70 focus:border-ink aria-[invalid=true]:border-revoked";

export function TextField({
  label,
  hint,
  id,
  ...props
}: InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: string; id: string }) {
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-[13px] font-semibold text-ink">
        {label}
      </label>
      <input id={id} className={fieldClass} aria-describedby={hint ? `${id}-hint` : undefined} {...props} />
      {hint && (
        <p id={`${id}-hint`} className="text-[13px] text-ink-soft">
          {hint}
        </p>
      )}
    </div>
  );
}

/** A password input with a show/hide toggle. */
export function PasswordField({
  label,
  hint,
  id,
  ...props
}: InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: ReactNode; id: string }) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-[13px] font-semibold text-ink">
        {label}
      </label>
      <div className="relative">
        <input
          id={id}
          type={visible ? "text" : "password"}
          className={`${fieldClass} pr-11`}
          aria-describedby={hint ? `${id}-hint` : undefined}
          {...props}
        />
        <button
          type="button"
          onClick={() => setVisible((v) => !v)}
          className={`absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-[4px] ${visible ? "text-ink" : "text-ink-soft"} hover:text-ink`}
          aria-label={visible ? "Hide password" : "Show password"}
          aria-pressed={visible}
        >
          <EyeIcon size={17} />
        </button>
      </div>
      {hint && (
        <div id={`${id}-hint`} className="text-[13px] text-ink-soft">
          {hint}
        </div>
      )}
    </div>
  );
}

export function SearchField({
  value,
  onChange,
  label,
  placeholder,
}: {
  value: string;
  onChange: (value: string) => void;
  label: string;
  placeholder: string;
}) {
  return (
    <label className="relative block w-full sm:w-[280px]">
      <span className="sr-only">{label}</span>
      <span className="pointer-events-none absolute inset-y-0 left-3 flex items-center text-ink-soft">
        <SearchIcon size={16} />
      </span>
      <input
        type="search"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className={`${fieldClass} pl-9`}
      />
    </label>
  );
}

export function Notice({ tone, children }: { tone: "error" | "success" | "info"; children: ReactNode }) {
  const styles = {
    error: "border-revoked/40 bg-revoked-tint text-revoked",
    success: "border-seal/40 bg-seal-tint text-seal",
    info: "border-rule bg-sheet text-ink-soft",
  }[tone];
  return (
    <div role={tone === "error" ? "alert" : "status"} className={`rounded-[4px] border px-4 py-3 text-[14px] ${styles}`}>
      {children}
    </div>
  );
}

export function Spinner({ size = 16 }: { size?: number }) {
  return (
    <span
      aria-hidden="true"
      className="inline-block animate-spin rounded-full border-2 border-current border-r-transparent"
      style={{ width: size, height: size }}
    />
  );
}

export function Loading({ label = "Loading" }: { label?: string }) {
  return (
    <p className="flex items-center gap-3 py-10 text-ink-soft" role="status" aria-live="polite">
      <Spinner /> {label}…
    </p>
  );
}

export function PageTitle({ title, subtitle, children }: { title: string; subtitle?: string; children?: ReactNode }) {
  usePageTitle(title);
  return (
    <div className="mb-8 flex flex-col gap-4 border-b border-rule pb-5 sm:flex-row sm:items-end sm:justify-between">
      <div>
        <h1 className="text-[28px] font-bold leading-tight tracking-[-0.01em]">{title}</h1>
        {subtitle && <p className="mt-1 text-[14.5px] text-ink-soft">{subtitle}</p>}
      </div>
      {children && <div className="flex flex-wrap gap-2">{children}</div>}
    </div>
  );
}

/** Sets the browser tab title, e.g. "Documents · TrustVault". */
export function usePageTitle(title: string) {
  useEffect(() => {
    document.title = `${title} · TrustVault`;
  }, [title]);
}

export function StatCard({ label, value, icon }: { label: string; value: number | undefined; icon: ReactNode }) {
  return (
    <div className="flex items-center gap-4 rounded-[6px] border border-rule bg-sheet px-5 py-4">
      <span className="flex h-10 w-10 items-center justify-center rounded-full bg-paper text-ink">{icon}</span>
      <div>
        <p className="text-[24px] font-bold leading-none tabular-nums">{value ?? "–"}</p>
        <p className="mt-1 text-[13px] text-ink-soft">{label}</p>
      </div>
    </div>
  );
}

export function EmptyState({
  icon,
  title,
  text,
  action,
}: {
  icon: ReactNode;
  title: string;
  text: string;
  action?: { to: string; label: string };
}) {
  return (
    <div className="flex flex-col items-center rounded-[6px] border border-dashed border-rule bg-sheet/50 px-6 py-12 text-center">
      <span className="flex h-12 w-12 items-center justify-center rounded-full bg-paper text-ink-soft">{icon}</span>
      <p className="mt-4 font-semibold">{title}</p>
      <p className="mt-1 max-w-[34rem] text-[14.5px] text-ink-soft">{text}</p>
      {action && (
        <ButtonLink to={action.to} className="mt-5">
          {action.label}
        </ButtonLink>
      )}
    </div>
  );
}
