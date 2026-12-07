import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Link, useNavigate, useParams } from "react-router";
import {
  api,
  describeError,
  filenameFrom,
  statusOf,
  type AuditPage,
  type DocumentDetail,
  type Share,
} from "../api/client";
import { AccessTag } from "../components/AccessTag";
import { AuditChain, eventDetail } from "../components/AuditChain";
import { ConfirmDialog } from "../components/ConfirmDialog";
import {
  ArrowLeftIcon,
  CheckIcon,
  CopyIcon,
  DocumentTypeIcon,
  DownloadIcon,
  EyeIcon,
  ShareIcon,
  TrashIcon,
  XIcon,
} from "../components/icons";
import { useToast } from "../components/Toast";
import { Button, Loading, Notice, TextField, usePageTitle } from "../components/ui";
import { formatBytes, formatDateTime, formatRelative, initials, kindOf } from "../lib/format";

interface Viewer {
  url: string;
  contentType: string;
  text?: string;
}

export function DocumentPage() {
  const { id = "" } = useParams();
  const navigate = useNavigate();
  const toast = useToast();

  const [detail, setDetail] = useState<DocumentDetail | null>(null);
  const [missing, setMissing] = useState(false);
  const [shares, setShares] = useState<Share[]>([]);
  const [audit, setAudit] = useState<AuditPage | null>(null);
  const [viewer, setViewer] = useState<Viewer | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<"open" | "download" | "delete" | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);

  usePageTitle(detail?.fileName ?? "Document");

  const loadOwnerData = useCallback(async () => {
    const [s, a] = await Promise.all([
      api.get<Share[]>(`/api/documents/${id}/shares`),
      api.get<AuditPage>(`/api/documents/${id}/audit`, { params: { size: 100 } }),
    ]);
    setShares(s.data);
    setAudit(a.data);
  }, [id]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const response = await api.get<DocumentDetail>(`/api/documents/${id}`);
        if (cancelled) return;
        setDetail(response.data);
        if (response.data.canManage) await loadOwnerData();
      } catch (err) {
        if (cancelled) return;
        if (statusOf(err) === 404) setMissing(true);
        else setError(await describeError(err));
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [id, loadOwnerData]);

  // Release the in-memory copy when the viewer closes or the page changes.
  useEffect(() => () => {
    if (viewer) URL.revokeObjectURL(viewer.url);
  }, [viewer]);

  // A 404 in the middle of using the page means access was revoked or the file deleted.
  const handleRefusal = async (err: unknown) => {
    if (statusOf(err) === 404) {
      setViewer(null);
      setMissing(true);
    } else {
      setError(await describeError(err));
    }
  };

  const open = async () => {
    setBusy("open");
    setError(null);
    try {
      // One request, one audit event: the file is fetched once and shown from memory.
      const response = await api.get<Blob>(`/api/documents/${id}/view`, { responseType: "blob" });
      const contentType = response.data.type || detail?.contentType || "application/octet-stream";
      const text = contentType.startsWith("text/") ? await response.data.text() : undefined;
      setViewer({ url: URL.createObjectURL(response.data), contentType, text });
      if (detail?.canManage) await loadOwnerData();
    } catch (err) {
      await handleRefusal(err);
    } finally {
      setBusy(null);
    }
  };

  const download = async () => {
    setBusy("download");
    setError(null);
    try {
      const response = await api.get<Blob>(`/api/documents/${id}/download`, { responseType: "blob" });
      const name = filenameFrom(response.headers["content-disposition"] as string | undefined, detail?.fileName ?? "document");
      const url = URL.createObjectURL(response.data);
      const link = document.createElement("a");
      link.href = url;
      link.download = name;
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
      if (detail?.canManage) await loadOwnerData();
    } catch (err) {
      await handleRefusal(err);
    } finally {
      setBusy(null);
    }
  };

  const remove = async () => {
    setBusy("delete");
    try {
      await api.delete(`/api/documents/${id}`);
      toast.success(`${detail?.fileName ?? "The document"} was deleted. Nobody can open it any more.`);
      navigate("/dashboard", { replace: true });
    } catch (err) {
      setConfirmDelete(false);
      setError(await describeError(err));
      setBusy(null);
    }
  };

  if (missing) {
    return (
      <div className="max-w-[560px] py-6">
        <h1 className="text-[28px] font-bold">This document is not available</h1>
        <p className="mt-3 text-ink-soft">
          It may have been deleted, or it is not shared with you. If you had access before, the owner has revoked it.
        </p>
        <Link to="/dashboard" className="mt-6 inline-flex items-center gap-2 font-semibold underline underline-offset-4">
          <ArrowLeftIcon size={16} /> Back to documents
        </Link>
      </div>
    );
  }
  if (!detail) return error ? <Notice tone="error">{error}</Notice> : <Loading label="Loading document" />;

  const activeShares = shares.filter((s) => s.status === "ACTIVE");
  const pastShares = shares.filter((s) => s.status === "REVOKED");

  return (
    <article>
      <Link to="/dashboard" className="mb-5 inline-flex items-center gap-2 text-[14px] text-ink-soft hover:text-ink">
        <ArrowLeftIcon size={16} /> Documents
      </Link>

      <header className="mb-8 rounded-[8px] border border-rule bg-sheet p-6">
        <div className="flex flex-col gap-5 sm:flex-row sm:items-start">
          <span className="flex h-14 w-14 shrink-0 items-center justify-center rounded-[8px] bg-paper text-ink">
            <DocumentTypeIcon contentType={detail.contentType} size={26} />
          </span>
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-3">
              <h1 className="break-all text-[24px] font-bold leading-tight tracking-[-0.01em]">{detail.fileName}</h1>
              <AccessTag access={detail.myAccess} />
            </div>
            <p className="mt-1 text-[14.5px] text-ink-soft">
              {kindOf(detail.contentType)} · {formatBytes(detail.sizeBytes)} · uploaded{" "}
              <span title={formatDateTime(detail.createdAt)}>{formatRelative(detail.createdAt)}</span>
              {detail.myAccess !== "OWNER" && <> by {detail.ownerName}</>}
            </p>
            <div className="mt-5 flex flex-wrap gap-2">
              <Button onClick={open} disabled={busy !== null}>
                <EyeIcon /> {busy === "open" ? "Opening…" : viewer ? "Open again" : "Open"}
              </Button>
              {detail.canDownload && (
                <Button variant="secondary" onClick={download} disabled={busy !== null}>
                  <DownloadIcon /> {busy === "download" ? "Downloading…" : "Download"}
                </Button>
              )}
              {detail.canManage && (
                <Button variant="danger" onClick={() => setConfirmDelete(true)} disabled={busy !== null}>
                  <TrashIcon /> Delete
                </Button>
              )}
            </div>
            {detail.myAccess === "VIEW" && (
              <p className="mt-4 text-[14px] text-ink-soft">You can view this document here. Downloading is not part of your access.</p>
            )}
          </div>
        </div>
      </header>

      {error && (
        <div className="mb-6">
          <Notice tone="error">{error}</Notice>
        </div>
      )}

      {viewer && <DocumentViewer viewer={viewer} name={detail.fileName} onClose={() => setViewer(null)} />}

      {detail.canManage && (
        <div className="mt-8 grid gap-10 lg:grid-cols-[1fr_1fr]">
          <section aria-labelledby="access-heading">
            <h2 id="access-heading" className="text-[20px] font-bold">
              People with access
            </h2>
            <ShareForm
              documentId={detail.id}
              onShared={async (email) => {
                toast.success(`Shared with ${email}.`);
                await loadOwnerData();
              }}
            />
            {activeShares.length === 0 ? (
              <p className="mt-5 text-ink-soft">Nobody else can open this document.</p>
            ) : (
              <ul className="mt-5 divide-y divide-rule rounded-[6px] border border-rule bg-sheet">
                {activeShares.map((share) => (
                  <ShareRow
                    key={share.shareId}
                    share={share}
                    onRevoked={async () => {
                      toast.success(`${share.recipientName} can no longer open this document.`);
                      await loadOwnerData();
                    }}
                  />
                ))}
              </ul>
            )}
            {pastShares.length > 0 && (
              <details className="mt-4 text-[14px]">
                <summary className="cursor-pointer text-ink-soft">Past access ({pastShares.length})</summary>
                <ul className="mt-2 space-y-2">
                  {pastShares.map((s) => (
                    <li key={s.shareId} className="flex flex-wrap items-center gap-2 text-ink-soft">
                      <AccessTag access="REVOKED" /> {s.recipientName}, {s.recipientEmail}
                      {s.revokedAt && <span>, ended {formatDateTime(s.revokedAt)}</span>}
                    </li>
                  ))}
                </ul>
              </details>
            )}
          </section>

          <section aria-labelledby="activity-heading">
            <h2 id="activity-heading" className="text-[20px] font-bold">
              Activity
            </h2>
            <p className="mb-5 mt-1 text-[14px] text-ink-soft">Every upload, share, revoke, view and download, newest first.</p>
            {audit && audit.items.length > 0 ? (
              <AuditChain
                entries={audit.items.map((e) => ({
                  key: e.id,
                  seq: e.seq,
                  action: e.action,
                  actor: e.actorName,
                  detail: eventDetail(e.action, e.metadata),
                  occurredAt: e.occurredAt,
                  eventHash: e.eventHash,
                  prevHash: e.prevHash,
                }))}
              />
            ) : (
              <p className="text-ink-soft">No activity yet.</p>
            )}
          </section>
        </div>
      )}

      <Checksum value={detail.checksumSha256} />

      <ConfirmDialog
        open={confirmDelete}
        title={`Delete ${detail.fileName}?`}
        confirmLabel="Delete for everyone"
        busyLabel="Deleting…"
        busy={busy === "delete"}
        onConfirm={remove}
        onCancel={() => setConfirmDelete(false)}
      >
        The file is removed and everyone you shared it with loses access immediately. The audit log keeps the record that
        it existed. This cannot be undone.
      </ConfirmDialog>
    </article>
  );
}

function Checksum({ value }: { value: string }) {
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard can be blocked; the value stays visible and selectable.
    }
  };
  return (
    <section className="mt-10 border-t border-rule pt-6 text-[14px] text-ink-soft">
      <p className="font-semibold text-ink">SHA-256 fingerprint of the file</p>
      <div className="mt-2 flex flex-wrap items-center gap-3">
        <code className="break-all font-mono text-[12.5px] text-ink">{value}</code>
        <button onClick={copy} className="inline-flex items-center gap-1.5 text-[13px] text-ink-soft hover:text-ink">
          {copied ? <CheckIcon size={15} /> : <CopyIcon size={15} />} {copied ? "Copied" : "Copy"}
        </button>
      </div>
      <p className="mt-2 text-[13px]">Compare it with a downloaded copy to prove the file was not changed.</p>
    </section>
  );
}

function DocumentViewer({ viewer, name, onClose }: { viewer: Viewer; name: string; onClose: () => void }) {
  return (
    <section aria-label={`Viewing ${name}`} className="mt-2 overflow-hidden rounded-[8px] border border-rule bg-sheet">
      <div className="flex items-center justify-between border-b border-rule bg-paper/50 px-4 py-2">
        <p className="flex items-center gap-2 text-[14px] text-ink-soft">
          <EyeIcon size={16} /> Viewing {name}
        </p>
        <Button variant="quiet" onClick={onClose}>
          <XIcon size={16} /> Close
        </Button>
      </div>
      {viewer.contentType.startsWith("image/") && <img src={viewer.url} alt={name} className="mx-auto max-h-[75vh] max-w-full p-4" />}
      {viewer.contentType === "application/pdf" && <iframe src={viewer.url} title={name} className="h-[75vh] w-full" />}
      {viewer.text !== undefined && (
        <pre className="max-h-[75vh] overflow-auto whitespace-pre-wrap p-4 font-mono text-[13px] text-ink">{viewer.text}</pre>
      )}
    </section>
  );
}

const permissionOptions = [
  { value: "VIEW", title: "View only", text: "Can open it here. Cannot download." },
  { value: "DOWNLOAD", title: "View and download", text: "Can also save a copy." },
] as const;

function ShareForm({ documentId, onShared }: { documentId: string; onShared: (email: string) => Promise<void> }) {
  const [email, setEmail] = useState("");
  const [permission, setPermission] = useState<"VIEW" | "DOWNLOAD">("VIEW");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.post(`/api/documents/${documentId}/shares`, { recipientEmail: email, permission });
      const sharedWith = email;
      setEmail("");
      await onShared(sharedWith);
    } catch (err) {
      setError(await describeError(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} className="mt-4 flex flex-col gap-4 rounded-[6px] border border-rule bg-sheet p-4">
      <TextField
        id="share-email"
        label="Share with"
        type="email"
        placeholder="colleague@company.com"
        required
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        hint="They need a TrustVault account with this email."
      />
      <fieldset>
        <legend className="mb-2 text-[13px] font-semibold">Access</legend>
        <div className="grid gap-2 sm:grid-cols-2">
          {permissionOptions.map((option) => (
            <label
              key={option.value}
              className={`flex cursor-pointer gap-3 rounded-[6px] border p-3 text-[14px] transition-colors ${
                permission === option.value ? "border-ink bg-paper/60" : "border-rule hover:border-ink/40"
              }`}
            >
              <input
                type="radio"
                name="permission"
                className="mt-1 accent-[#1b2a41]"
                checked={permission === option.value}
                onChange={() => setPermission(option.value)}
              />
              <span>
                <span className="block font-semibold">{option.title}</span>
                <span className="block text-[13px] text-ink-soft">{option.text}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      {error && <Notice tone="error">{error}</Notice>}
      <div>
        <Button type="submit" disabled={busy || !email}>
          <ShareIcon /> {busy ? "Sharing…" : "Share"}
        </Button>
      </div>
    </form>
  );
}

function ShareRow({ share, onRevoked }: { share: Share; onRevoked: () => Promise<void> }) {
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const revoke = async () => {
    setBusy(true);
    setError(null);
    try {
      await api.delete(`/api/documents/${share.documentId}/shares/${share.recipientId}`);
      setConfirming(false);
      await onRevoked();
    } catch (err) {
      setConfirming(false);
      setError(await describeError(err));
      setBusy(false);
    }
  };

  return (
    <li className="flex flex-wrap items-center justify-between gap-3 px-4 py-3">
      <div className="flex min-w-0 items-center gap-3">
        <span
          aria-hidden="true"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-paper text-[12.5px] font-bold text-ink"
        >
          {initials(share.recipientName)}
        </span>
        <div className="min-w-0">
          <p className="font-semibold">{share.recipientName}</p>
          <p className="truncate text-[13.5px] text-ink-soft">{share.recipientEmail}</p>
          {error && <p className="mt-1 text-[13px] text-revoked">{error}</p>}
        </div>
      </div>
      <div className="flex items-center gap-3">
        <AccessTag access={share.permission} />
        <Button variant="danger" onClick={() => setConfirming(true)} disabled={busy}>
          Revoke
        </Button>
      </div>
      <ConfirmDialog
        open={confirming}
        title={`Revoke ${share.recipientName}'s access?`}
        confirmLabel="Revoke access"
        busyLabel="Revoking…"
        busy={busy}
        onConfirm={revoke}
        onCancel={() => setConfirming(false)}
      >
        From their very next request, {share.recipientEmail} can no longer open or download this document. A download already
        in progress is stopped. You can share it with them again later.
      </ConfirmDialog>
    </li>
  );
}
