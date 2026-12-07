import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from "react";
import { CheckIcon, ShieldAlertIcon, XIcon } from "./icons";

type Tone = "success" | "error";

interface Toast {
  id: number;
  tone: Tone;
  text: string;
}

interface ToastApi {
  success: (text: string) => void;
  error: (text: string) => void;
}

const ToastContext = createContext<ToastApi | null>(null);

const TIMEOUT_MS = 5000;

/**
 * Short confirmations ("Shared with bala@…", "Access revoked") in the corner of the screen.
 * They are announced to screen readers through a live region and disappear after 5 seconds.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([]);
  const nextId = useRef(1);

  const dismiss = useCallback((id: number) => {
    setToasts((current) => current.filter((t) => t.id !== id));
  }, []);

  const push = useCallback(
    (tone: Tone, text: string) => {
      const id = nextId.current++;
      setToasts((current) => [...current.slice(-2), { id, tone, text }]);
      window.setTimeout(() => dismiss(id), TIMEOUT_MS);
    },
    [dismiss],
  );

  const api = useMemo<ToastApi>(
    () => ({ success: (text) => push("success", text), error: (text) => push("error", text) }),
    [push],
  );

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div aria-live="polite" className="pointer-events-none fixed bottom-4 right-4 z-50 flex w-[min(380px,calc(100vw-2rem))] flex-col gap-2">
        {toasts.map((toast) => (
          <div
            key={toast.id}
            role={toast.tone === "error" ? "alert" : "status"}
            className={`toast-enter pointer-events-auto flex items-start gap-3 rounded-[6px] border bg-sheet px-4 py-3 text-[14px] shadow-[0_6px_24px_rgba(27,42,65,0.14)] ${
              toast.tone === "error" ? "border-revoked/40 text-revoked" : "border-seal/40 text-ink"
            }`}
          >
            <span className={`mt-[1px] ${toast.tone === "error" ? "text-revoked" : "text-seal"}`}>
              {toast.tone === "error" ? <ShieldAlertIcon /> : <CheckIcon />}
            </span>
            <p className="flex-1">{toast.text}</p>
            <button onClick={() => dismiss(toast.id)} className="text-ink-soft hover:text-ink" aria-label="Dismiss">
              <XIcon size={16} />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast(): ToastApi {
  const context = useContext(ToastContext);
  if (!context) throw new Error("useToast must be used inside ToastProvider");
  return context;
}
