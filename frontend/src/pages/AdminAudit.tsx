import { useCallback, useEffect, useState } from "react";
import { api, describeError, type AuditEvent, type AuditPage, type VerificationResult } from "../api/client";
import { AuditChain, describeAction, eventDetail } from "../components/AuditChain";
import { ShieldAlertIcon, ShieldIcon } from "../components/icons";
import { Button, Loading, Notice, PageTitle, Spinner } from "../components/ui";
import { formatDateTime } from "../lib/format";

const PAGE_SIZE = 50;

const reasons: Record<string, string> = {
  GAP: "an event is missing",
  BROKEN_LINK: "events were reordered or one was inserted",
  MODIFIED: "an event's content was changed",
  FORGED: "an event was rewritten without the server's key",
  HEAD_MISMATCH: "the chain head does not match the last event",
  CHECKPOINT_MISMATCH: "the history no longer matches an external checkpoint",
  CHECKPOINT_INVALID: "an external checkpoint has an invalid seal",
};

const actions: AuditEvent["action"][] = ["LOGIN", "UPLOAD", "SHARE", "REVOKE", "VIEW", "DOWNLOAD", "DELETE"];

export function AdminAudit() {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<AuditPage | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [verification, setVerification] = useState<{ result: VerificationResult; at: string } | null>(null);
  const [verifying, setVerifying] = useState(false);
  const [filter, setFilter] = useState<AuditEvent["action"] | null>(null);

  const load = useCallback(async (pageNumber: number) => {
    try {
      const response = await api.get<AuditPage>("/api/admin/audit", { params: { page: pageNumber, size: PAGE_SIZE } });
      setData(response.data);
    } catch (err) {
      setError(await describeError(err));
    }
  }, []);

  useEffect(() => {
    load(page);
  }, [load, page]);

  const verify = async () => {
    setVerifying(true);
    setError(null);
    try {
      const response = await api.get<VerificationResult>("/api/admin/audit/verify");
      setVerification({ result: response.data, at: new Date().toISOString() });
    } catch (err) {
      setError(await describeError(err));
    } finally {
      setVerifying(false);
    }
  };

  const pages = data ? Math.max(1, Math.ceil(data.total / PAGE_SIZE)) : 1;
  const items = data ? data.items.filter((e) => filter === null || e.action === filter) : [];

  return (
    <>
      <PageTitle title="Audit log" subtitle="Every action in TrustVault, sealed into a chain that cannot be quietly edited.">
        <Button onClick={verify} disabled={verifying}>
          {verifying ? <Spinner /> : <ShieldIcon />} {verifying ? "Checking every event…" : "Verify the chain"}
        </Button>
      </PageTitle>

      {error && (
        <div className="mb-6">
          <Notice tone="error">{error}</Notice>
        </div>
      )}

      {verification && <VerificationCard result={verification.result} at={verification.at} />}

      {!data && !error && <Loading label="Loading events" />}
      {data && (
        <>
          <div className="mb-5 flex flex-wrap items-center gap-2" role="group" aria-label="Show only one kind of event">
            <FilterChip active={filter === null} onClick={() => setFilter(null)}>
              All
            </FilterChip>
            {actions.map((action) => (
              <FilterChip key={action} active={filter === action} onClick={() => setFilter(action)}>
                {describeAction(action)}
              </FilterChip>
            ))}
          </div>
          <p className="mb-5 text-[14px] text-ink-soft">
            {data.total} events in total, newest first. {filter && `Showing ${items.length} on this page. `}
            Events cannot be edited or deleted from the application.
          </p>
          {items.length === 0 ? (
            <p className="rounded-[6px] border border-dashed border-rule px-6 py-8 text-ink-soft">No events of this kind on this page.</p>
          ) : (
            <div className="rounded-[8px] border border-rule bg-sheet p-5">
              <AuditChain
                entries={items.map((e) => ({
                  key: e.id,
                  seq: e.seq,
                  action: e.action,
                  actor: `${e.actorName} (${e.actorEmail})`,
                  documentName: e.documentName,
                  detail:
                    [eventDetail(e.action, e.metadata), e.metadata.clientIp ? `from ${e.metadata.clientIp}` : undefined]
                      .filter(Boolean)
                      .join(", ") || undefined,
                  occurredAt: e.occurredAt,
                  eventHash: e.eventHash,
                  prevHash: e.prevHash,
                }))}
              />
            </div>
          )}
          <nav aria-label="Pages" className="mt-6 flex items-center gap-3">
            <Button variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
              Newer
            </Button>
            <span className="text-[14px] text-ink-soft">
              Page {page + 1} of {pages}
            </span>
            <Button variant="secondary" disabled={page + 1 >= pages} onClick={() => setPage((p) => p + 1)}>
              Older
            </Button>
          </nav>
        </>
      )}
    </>
  );
}

function VerificationCard({ result, at }: { result: VerificationResult; at: string }) {
  if (result.valid) {
    return (
      <div role="status" className="mb-8 flex gap-4 rounded-[8px] border border-seal/40 bg-seal-tint p-5 text-seal">
        <ShieldIcon size={28} />
        <div>
          <p className="text-[17px] font-bold">The chain is intact</p>
          <p className="mt-1 text-[14px]">
            All {result.checkedCount} events link correctly, carry valid seals, and match {result.checkpointsChecked} external checkpoint
            {result.checkpointsChecked === 1 ? "" : "s"}. Checked {formatDateTime(at)}.
          </p>
        </div>
      </div>
    );
  }
  const failure = result.firstFailure;
  return (
    <div role="alert" className="mb-8 flex gap-4 rounded-[8px] border border-revoked/40 bg-revoked-tint p-5 text-revoked">
      <ShieldAlertIcon size={28} />
      <div>
        <p className="text-[17px] font-bold">Tampering detected at event {failure?.seq}</p>
        <p className="mt-1 text-[14px]">
          {reasons[failure?.reason ?? ""] ?? failure?.reason}. {failure?.detail}
        </p>
      </div>
    </div>
  );
}

function FilterChip({ active, onClick, children }: { active: boolean; onClick: () => void; children: string }) {
  return (
    <button
      onClick={onClick}
      aria-pressed={active}
      className={`rounded-full border px-3 py-1 text-[13px] font-semibold transition-colors ${
        active ? "border-ink bg-ink text-paper" : "border-rule bg-sheet text-ink-soft hover:border-ink/40 hover:text-ink"
      }`}
    >
      {children}
    </button>
  );
}
