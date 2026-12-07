import { useEffect, useMemo, useState, type ReactNode } from "react";
import { Link, useSearchParams } from "react-router";
import { api, describeError, type OutgoingShare, type OwnedDocument, type SharedDocument } from "../api/client";
import { AccessTag } from "../components/AccessTag";
import { DocumentTypeIcon, FileIcon, InboxIcon, ShareIcon, UploadIcon, UsersIcon } from "../components/icons";
import { ButtonLink, EmptyState, Loading, Notice, PageTitle, SearchField, StatCard } from "../components/ui";
import { formatBytes, formatDate, formatRelative, kindOf } from "../lib/format";

type Tab = "mine" | "shared" | "outgoing";

const tabs: { id: Tab; label: string }[] = [
  { id: "mine", label: "My documents" },
  { id: "shared", label: "Shared with me" },
  { id: "outgoing", label: "Shared by me" },
];

function matches(query: string, ...fields: string[]): boolean {
  const q = query.trim().toLowerCase();
  return q === "" || fields.some((f) => f.toLowerCase().includes(q));
}

export function Dashboard() {
  const [params, setParams] = useSearchParams();
  const tab: Tab = tabs.some((t) => t.id === params.get("tab")) ? (params.get("tab") as Tab) : "mine";
  const [query, setQuery] = useState("");
  const [owned, setOwned] = useState<OwnedDocument[] | null>(null);
  const [shared, setShared] = useState<SharedDocument[] | null>(null);
  const [outgoing, setOutgoing] = useState<OutgoingShare[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [a, b, c] = await Promise.all([
          api.get<OwnedDocument[]>("/api/documents/owned"),
          api.get<SharedDocument[]>("/api/documents/shared"),
          api.get<OutgoingShare[]>("/api/documents/shared-by-me"),
        ]);
        if (!cancelled) {
          setOwned(a.data);
          setShared(b.data);
          setOutgoing(c.data);
        }
      } catch (err) {
        if (!cancelled) setError(await describeError(err));
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const filteredOwned = useMemo(() => owned?.filter((d) => matches(query, d.fileName)), [owned, query]);
  const filteredShared = useMemo(
    () => shared?.filter((d) => matches(query, d.fileName, d.ownerName, d.ownerEmail)),
    [shared, query],
  );
  const filteredOutgoing = useMemo(
    () => outgoing?.filter((s) => matches(query, s.fileName, s.recipientName, s.recipientEmail)),
    [outgoing, query],
  );

  const counts: Record<Tab, number | undefined> = {
    mine: owned?.length,
    shared: shared?.length,
    outgoing: outgoing?.length,
  };
  const peopleWithAccess = outgoing ? new Set(outgoing.map((s) => s.recipientId)).size : undefined;

  return (
    <>
      <PageTitle title="Documents" subtitle="Everything you own and everything shared with you.">
        <ButtonLink to="/upload">
          <UploadIcon /> Upload
        </ButtonLink>
      </PageTitle>

      <div className="mb-8 grid gap-3 sm:grid-cols-3">
        <StatCard label="Documents you own" value={owned?.length} icon={<FileIcon />} />
        <StatCard label="Shared with you" value={shared?.length} icon={<InboxIcon />} />
        <StatCard label="People you share with" value={peopleWithAccess} icon={<UsersIcon />} />
      </div>

      <div className="mb-5 flex flex-col gap-3 border-b border-rule sm:flex-row sm:items-end sm:justify-between">
        <div role="tablist" aria-label="Document lists" className="flex flex-wrap gap-1">
          {tabs.map((t) => (
            <button
              key={t.id}
              role="tab"
              aria-selected={tab === t.id}
              onClick={() => setParams({ tab: t.id })}
              className={`-mb-px border-b-2 px-3 py-2 text-[15px] ${
                tab === t.id ? "border-ink font-semibold text-ink" : "border-transparent text-ink-soft hover:text-ink"
              }`}
            >
              {t.label}
              {counts[t.id] !== undefined && (
                <span className="ml-2 rounded-full bg-sheet px-2 py-[1px] text-[12.5px] text-ink-soft">{counts[t.id]}</span>
              )}
            </button>
          ))}
        </div>
        <div className="pb-3">
          <SearchField value={query} onChange={setQuery} label="Filter the list" placeholder="Filter by name or person" />
        </div>
      </div>

      {error && <Notice tone="error">{error}</Notice>}
      {!error && owned === null && <Loading label="Loading your documents" />}

      {tab === "mine" && filteredOwned && (
        owned!.length === 0 ? (
          <EmptyState
            icon={<FileIcon size={22} />}
            title="No documents yet"
            text="Uploaded files stay private to you until you share them with someone."
            action={{ to: "/upload", label: "Upload your first document" }}
          />
        ) : filteredOwned.length === 0 ? (
          <NoMatches query={query} />
        ) : (
          <Table headers={["Name", "Size", "Uploaded", "Shared with"]}>
            {filteredOwned.map((d) => (
              <tr key={d.id} className="border-b border-rule last:border-b-0 hover:bg-paper/50">
                <td className="py-3 pl-5 pr-4">
                  <DocLink id={d.id} name={d.fileName} contentType={d.contentType} />
                </td>
                <td className="py-3 pr-4 text-ink-soft">{formatBytes(d.sizeBytes)}</td>
                <td className="py-3 pr-4 text-ink-soft" title={formatDate(d.createdAt)}>
                  {formatRelative(d.createdAt)}
                </td>
                <td className="py-3 pr-5">
                  {d.activeShares === 0 ? (
                    <span className="text-ink-soft">Only you</span>
                  ) : (
                    <span className="inline-flex items-center gap-1.5 text-seal">
                      <ShareIcon size={15} /> {d.activeShares} {d.activeShares === 1 ? "person" : "people"}
                    </span>
                  )}
                </td>
              </tr>
            ))}
          </Table>
        )
      )}

      {tab === "shared" && filteredShared && (
        shared!.length === 0 ? (
          <EmptyState
            icon={<InboxIcon size={22} />}
            title="Nothing shared with you"
            text="When someone shares a document with your email address, it appears here until they revoke it."
          />
        ) : filteredShared.length === 0 ? (
          <NoMatches query={query} />
        ) : (
          <Table headers={["Name", "From", "Your access", "Shared"]}>
            {filteredShared.map((d) => (
              <tr key={d.id} className="border-b border-rule last:border-b-0 hover:bg-paper/50">
                <td className="py-3 pl-5 pr-4">
                  <DocLink id={d.id} name={d.fileName} contentType={d.contentType} />
                </td>
                <td className="py-3 pr-4">
                  <span className="block">{d.ownerName}</span>
                  <span className="block text-[13px] text-ink-soft">{d.ownerEmail}</span>
                </td>
                <td className="py-3 pr-4">
                  <AccessTag access={d.permission} />
                </td>
                <td className="py-3 pr-5 text-ink-soft" title={formatDate(d.sharedAt)}>
                  {formatRelative(d.sharedAt)}
                </td>
              </tr>
            ))}
          </Table>
        )
      )}

      {tab === "outgoing" && filteredOutgoing && (
        outgoing!.length === 0 ? (
          <EmptyState
            icon={<ShareIcon size={22} />}
            title="You are not sharing anything"
            text="Open one of your documents and enter a colleague's email to give them view or download access."
          />
        ) : filteredOutgoing.length === 0 ? (
          <NoMatches query={query} />
        ) : (
          <Table headers={["Document", "Shared with", "Access", "Since"]}>
            {filteredOutgoing.map((s) => (
              <tr key={`${s.documentId}-${s.recipientId}`} className="border-b border-rule last:border-b-0 hover:bg-paper/50">
                <td className="py-3 pl-5 pr-4">
                  <DocLink id={s.documentId} name={s.fileName} />
                </td>
                <td className="py-3 pr-4">
                  <span className="block">{s.recipientName}</span>
                  <span className="block text-[13px] text-ink-soft">{s.recipientEmail}</span>
                </td>
                <td className="py-3 pr-4">
                  <AccessTag access={s.permission} />
                </td>
                <td className="py-3 pr-5 text-ink-soft" title={formatDate(s.sharedAt)}>
                  {formatRelative(s.sharedAt)}
                </td>
              </tr>
            ))}
          </Table>
        )
      )}
    </>
  );
}

function DocLink({ id, name, contentType }: { id: string; name: string; contentType?: string }) {
  return (
    <Link to={`/documents/${id}`} className="group inline-flex items-center gap-3">
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[6px] bg-paper text-ink">
        <DocumentTypeIcon contentType={contentType ?? "application/pdf"} />
      </span>
      <span className="min-w-0">
        <span className="block break-all font-semibold text-ink underline-offset-4 group-hover:underline">{name}</span>
        {contentType && <span className="block text-[12.5px] text-ink-soft">{kindOf(contentType)}</span>}
      </span>
    </Link>
  );
}

function Table({ headers, children }: { headers: string[]; children: ReactNode }) {
  return (
    <div className="overflow-x-auto rounded-[6px] border border-rule bg-sheet">
      <table className="w-full min-w-[620px] text-left text-[14.5px]">
        <thead>
          <tr className="border-b border-rule bg-paper/40 text-[12.5px] uppercase tracking-[0.04em] text-ink-soft">
            {headers.map((h, i) => (
              <th key={h} scope="col" className={`py-3 pr-4 font-semibold ${i === 0 ? "pl-5" : ""}`}>
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>{children}</tbody>
      </table>
    </div>
  );
}

function NoMatches({ query }: { query: string }) {
  return <p className="rounded-[6px] border border-dashed border-rule px-6 py-8 text-ink-soft">Nothing matches “{query}”.</p>;
}
