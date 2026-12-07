import { Link, Navigate } from "react-router";
import { useAuth } from "../auth/AuthContext";
import { AuditChain, type ChainEntry } from "../components/AuditChain";
import { PublicHeader } from "../components/Layout";
import { usePageTitle } from "../components/ui";

// An illustration of the product's own audit trail, using the same component as the real one.
const example: ChainEntry[] = [
  { key: "1", action: "UPLOAD", actor: "Asha", documentName: "Q3-board-pack.pdf", eventHash: "a41f09c2e7", prevHash: "5d20b8e1f3" },
  { key: "2", action: "SHARE", actor: "Asha", detail: "with Bala, view only", eventHash: "c7e3d1a80b", prevHash: "a41f09c2e7" },
  { key: "3", action: "VIEW", actor: "Bala", eventHash: "19b6f4e2d7", prevHash: "c7e3d1a80b" },
  { key: "4", action: "REVOKE", actor: "Asha", detail: "Bala's access ended", eventHash: "e2087cb5a1", prevHash: "19b6f4e2d7" },
  { key: "5", action: "Bala tried the old link: refused", actor: "Server answered 404", refused: true },
];

export function Landing() {
  usePageTitle("Share a file. Take it back.");
  const { user, loading } = useAuth();
  if (!loading && user) return <Navigate to="/dashboard" replace />;

  return (
    <div className="min-h-screen">
      <PublicHeader />
      <main className="mx-auto grid w-full max-w-[1120px] gap-12 px-5 pb-20 pt-6 md:grid-cols-[1.05fr_1fr] md:gap-16 md:px-10 md:pt-14">
        <section className="max-w-[34rem]">
          <h1 className="text-[40px] font-bold leading-[1.08] tracking-[-0.025em] md:text-[52px]">
            Share a file. Take it back. Prove who opened it.
          </h1>
          <p className="mt-6 text-[17px] leading-relaxed text-ink-soft">
            TrustVault keeps confidential documents private until you share them, with view-only or download
            access per person. Revoking access works on the very next request, and every upload, share, view
            and download is written to a sealed record nobody can quietly edit.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link to="/register" className="rounded-[4px] bg-ink px-5 py-3 font-semibold text-paper hover:bg-[#25395a]">
              Create an account
            </Link>
            <Link to="/login" className="rounded-[4px] border border-ink/30 bg-sheet px-5 py-3 font-semibold text-ink hover:border-ink">
              Sign in
            </Link>
          </div>
          <dl className="mt-12 grid gap-5 border-t border-rule pt-6 text-[14px] sm:grid-cols-3">
            <div>
              <dt className="font-semibold">Checked on the server, every time</dt>
              <dd className="mt-1 text-ink-soft">Changing a link or calling the API directly gets the same answer as the app.</dd>
            </div>
            <div>
              <dt className="font-semibold">No public links</dt>
              <dd className="mt-1 text-ink-soft">Files are streamed only to signed-in people with access right now.</dd>
            </div>
            <div>
              <dt className="font-semibold">View or download, per person</dt>
              <dd className="mt-1 text-ink-soft">View-only access really cannot download: the server refuses it.</dd>
            </div>
          </dl>
        </section>

        <section aria-label="Example of a document's audit trail" className="self-start rounded-[6px] border border-rule bg-sheet p-6 md:p-8">
          <h2 className="text-[15px] font-semibold">The record for one document</h2>
          <p className="mb-6 mt-1 text-[13.5px] text-ink-soft">
            Each entry carries its own fingerprint and the one before it. Change any entry and the chain no longer adds up.
          </p>
          <AuditChain entries={example} animate />
        </section>
      </main>
    </div>
  );
}
