import { useEffect, useRef, type ReactNode } from "react";
import { Button } from "./ui";

/**
 * A yes/no question for actions that cannot be undone (delete, revoke).
 * Built on the browser's own <dialog>: it traps focus, closes on Escape and blocks the page.
 */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel,
  busyLabel,
  busy = false,
  onConfirm,
  onCancel,
}: {
  open: boolean;
  title: string;
  children: ReactNode;
  confirmLabel: string;
  busyLabel: string;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const element = dialog.current;
    if (!element) return;
    if (open && !element.open) element.showModal();
    if (!open && element.open) element.close();
  }, [open]);

  return (
    <dialog
      ref={dialog}
      onCancel={(event) => {
        event.preventDefault();
        if (!busy) onCancel();
      }}
      aria-labelledby="confirm-title"
      className="m-auto w-[min(440px,calc(100vw-2rem))] rounded-[8px] border border-rule bg-sheet p-0 text-ink shadow-[0_20px_60px_rgba(27,42,65,0.25)] backdrop:bg-ink/40"
    >
      <div className="p-6">
        <h2 id="confirm-title" className="text-[19px] font-bold">
          {title}
        </h2>
        <div className="mt-2 text-[14.5px] text-ink-soft">{children}</div>
      </div>
      <div className="flex justify-end gap-2 border-t border-rule bg-paper/60 px-6 py-4">
        <Button variant="secondary" onClick={onCancel} disabled={busy} autoFocus>
          Cancel
        </Button>
        <Button variant="danger-solid" onClick={onConfirm} disabled={busy}>
          {busy ? busyLabel : confirmLabel}
        </Button>
      </div>
    </dialog>
  );
}
