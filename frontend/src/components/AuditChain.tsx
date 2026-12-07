import { fingerprint, formatDateTime } from "../lib/format";

export interface ChainEntry {
  key: string;
  seq?: number;
  action: string;
  actor: string;
  documentName?: string | null;
  detail?: string;
  occurredAt?: string;
  eventHash?: string;
  prevHash?: string;
  refused?: boolean;
}

const verbs: Record<string, string> = {
  LOGIN: "Signed in",
  UPLOAD: "Uploaded",
  SHARE: "Shared",
  REVOKE: "Revoked access",
  VIEW: "Opened",
  DOWNLOAD: "Downloaded",
  DELETE: "Deleted",
};

export function describeAction(action: string): string {
  return verbs[action] ?? action;
}

/**
 * The audit trail drawn as what it is: a chain. Every entry shows its own fingerprint and the
 * fingerprint of the entry it follows, joined by the line in the margin. A refused attempt is
 * drawn off the chain, because refusals are not part of it.
 */
export function AuditChain({ entries, animate = false }: { entries: ChainEntry[]; animate?: boolean }) {
  return (
    <ol className="relative">
      {entries.map((entry, index) => {
        // The line joins chained entries only; it stops before a refused attempt.
        const linked = index < entries.length - 1 && !entry.refused && !entries[index + 1].refused;
        return (
          <li
            key={entry.key}
            className={`relative grid grid-cols-[28px_1fr] gap-x-3 pb-5 ${animate ? "chain-entry-animated" : ""}`}
            style={animate ? { animationDelay: `${300 + index * 260}ms` } : undefined}
          >
            <div className="relative flex justify-center" aria-hidden="true">
              {linked && (
                <span className="absolute top-4 bottom-[-20px] w-[2px] bg-ink/25" />
              )}
              <span
                className={`relative mt-[6px] h-[10px] w-[10px] rounded-full border-2 ${
                  entry.refused ? "border-revoked bg-revoked-tint" : "border-ink bg-sheet"
                }`}
              />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                <p className={`font-semibold ${entry.refused ? "text-revoked" : "text-ink"}`}>
                  {entry.refused ? entry.action : describeAction(entry.action)}
                  {entry.documentName && <span className="font-normal text-ink-soft"> {entry.documentName}</span>}
                </p>
                {entry.eventHash && (
                  <p className="font-mono text-[12.5px] text-ink" title={`Event hash ${entry.eventHash}`}>
                    #{fingerprint(entry.eventHash)}
                  </p>
                )}
              </div>
              <div className="flex flex-wrap items-baseline justify-between gap-x-4 text-[13.5px] text-ink-soft">
                <p>
                  {entry.actor}
                  {entry.detail && <span>, {entry.detail}</span>}
                  {entry.occurredAt && <span>, {formatDateTime(entry.occurredAt)}</span>}
                </p>
                {entry.prevHash && (
                  <p className="font-mono text-[12px]" title={`Previous event hash ${entry.prevHash}`}>
                    follows #{fingerprint(entry.prevHash)}
                  </p>
                )}
                {entry.refused && <p className="text-[12.5px]">not in the chain</p>}
              </div>
            </div>
          </li>
        );
      })}
    </ol>
  );
}

/** Human description of an event's metadata, never showing internals like IPs to non-admins. */
export function eventDetail(action: string, metadata: Record<string, string>): string | undefined {
  switch (action) {
    case "SHARE":
      return `with ${metadata.recipientEmail ?? "a user"} (${metadata.permission === "DOWNLOAD" ? "can download" : "view only"})`;
    case "REVOKE":
      return metadata.via === "ADMIN" ? "by an administrator" : undefined;
    case "UPLOAD":
      return metadata.sizeBytes ? `${Math.max(1, Math.round(Number(metadata.sizeBytes) / 1024))} KB` : undefined;
    default:
      return undefined;
  }
}
