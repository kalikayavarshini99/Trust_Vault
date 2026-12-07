import { Link } from "react-router";
import { ArrowLeftIcon } from "../components/icons";
import { usePageTitle } from "../components/ui";

function StatusPage({ code, title, body }: { code: string; title: string; body: string }) {
  usePageTitle(title);
  return (
    <div className="mx-auto max-w-[560px] px-5 py-16">
      <p className="font-mono text-[13px] text-ink-soft">{code}</p>
      <h1 className="mt-2 text-[28px] font-bold">{title}</h1>
      <p className="mt-3 text-ink-soft">{body}</p>
      <Link to="/dashboard" className="mt-6 inline-flex items-center gap-2 font-semibold underline underline-offset-4">
        <ArrowLeftIcon size={16} /> Go to your documents
      </Link>
    </div>
  );
}

export function NotFound() {
  return <StatusPage code="404" title="Page not found" body="Check the address, or go back to your documents." />;
}

export function Forbidden() {
  return <StatusPage code="403" title="Not available to your account" body="This page is only for administrators." />;
}
