import { useRef, useState, type DragEvent, type FormEvent } from "react";
import { useNavigate } from "react-router";
import { describeError, uploadDocument } from "../api/client";
import { DocumentTypeIcon, ShieldIcon, UploadIcon, XIcon } from "../components/icons";
import { useToast } from "../components/Toast";
import { Button, Notice, PageTitle } from "../components/ui";
import { formatBytes } from "../lib/format";

const MAX_BYTES = 10 * 1024 * 1024;
const ACCEPTED = [".pdf", ".png", ".jpg", ".jpeg", ".txt"];

function guessType(name: string): string {
  const lower = name.toLowerCase();
  if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/";
  if (lower.endsWith(".txt")) return "text/";
  return "application/pdf";
}

export function Upload() {
  const navigate = useNavigate();
  const toast = useToast();
  const input = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [progress, setProgress] = useState<number | null>(null);
  const [dragging, setDragging] = useState(false);

  const choose = (chosen: File | undefined) => {
    setError(null);
    if (!chosen) return;
    if (chosen.size > MAX_BYTES) {
      setError(`${chosen.name} is ${formatBytes(chosen.size)}. Files must be 10 MB or smaller.`);
      setFile(null);
      return;
    }
    if (chosen.size === 0) {
      setError(`${chosen.name} is empty.`);
      setFile(null);
      return;
    }
    // A quick hint only: the server decides the real type from the file's contents.
    if (!ACCEPTED.some((ext) => chosen.name.toLowerCase().endsWith(ext))) {
      setError(`${chosen.name} does not look like a PDF, PNG, JPEG or text file.`);
      setFile(null);
      return;
    }
    setFile(chosen);
  };

  const onDrop = (event: DragEvent) => {
    event.preventDefault();
    setDragging(false);
    choose(event.dataTransfer.files[0]);
  };

  const clear = () => {
    setFile(null);
    setError(null);
    if (input.current) input.current.value = "";
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!file) return;
    setProgress(0);
    setError(null);
    try {
      const document = await uploadDocument(file, setProgress);
      toast.success(`${document.fileName} uploaded. Only you can see it until you share it.`);
      navigate(`/documents/${document.id}`);
    } catch (err) {
      setError(await describeError(err));
      setProgress(null);
    }
  };

  const busy = progress !== null;

  return (
    <>
      <PageTitle title="Upload a document" subtitle="PDF, PNG, JPEG or plain text, up to 10 MB." />
      <form onSubmit={submit} className="grid max-w-[920px] gap-8 lg:grid-cols-[1fr_280px]">
        <div className="flex flex-col gap-5">
          <div
            onDragOver={(e) => {
              e.preventDefault();
              if (!busy) setDragging(true);
            }}
            onDragLeave={() => setDragging(false)}
            onDrop={busy ? (e) => e.preventDefault() : onDrop}
            className={`flex flex-col items-center rounded-[8px] border-2 border-dashed px-6 py-12 text-center transition-colors ${
              dragging ? "border-seal bg-seal-tint" : "border-rule bg-sheet"
            }`}
          >
            <span className="flex h-12 w-12 items-center justify-center rounded-full bg-paper text-ink">
              <UploadIcon size={22} />
            </span>
            <p className="mt-4 font-semibold">Drag a file here</p>
            <p className="mt-1 text-[14px] text-ink-soft">or</p>
            <input
              ref={input}
              type="file"
              accept=".pdf,.png,.jpg,.jpeg,.txt,application/pdf,image/png,image/jpeg,text/plain"
              className="sr-only"
              id="file"
              onChange={(e) => choose(e.target.files?.[0])}
              disabled={busy}
            />
            <Button type="button" variant="secondary" className="mt-2" onClick={() => input.current?.click()} disabled={busy}>
              Choose a file
            </Button>
          </div>

          {file && (
            <div className="rounded-[6px] border border-rule bg-sheet px-4 py-3">
              <div className="flex items-center gap-3">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[6px] bg-paper text-ink">
                  <DocumentTypeIcon contentType={guessType(file.name)} />
                </span>
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold">{file.name}</p>
                  <p className="text-[13px] text-ink-soft">{formatBytes(file.size)}</p>
                </div>
                {!busy && (
                  <button type="button" onClick={clear} className="text-ink-soft hover:text-ink" aria-label={`Remove ${file.name}`}>
                    <XIcon />
                  </button>
                )}
              </div>
              {busy && (
                <div className="mt-3">
                  <div
                    className="h-2 overflow-hidden rounded-full bg-paper"
                    role="progressbar"
                    aria-label="Upload progress"
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={progress ?? 0}
                  >
                    <div className="h-full rounded-full bg-seal transition-[width] duration-200" style={{ width: `${progress}%` }} />
                  </div>
                  <p className="mt-1 text-[12.5px] text-ink-soft">
                    {progress === 100 ? "Checking the file on the server…" : `Uploading… ${progress}%`}
                  </p>
                </div>
              )}
            </div>
          )}

          {error && <Notice tone="error">{error}</Notice>}

          <div>
            <Button type="submit" disabled={!file || busy}>
              <UploadIcon /> {busy ? "Uploading…" : "Upload"}
            </Button>
          </div>
        </div>

        <aside className="h-fit rounded-[6px] border border-rule bg-sheet p-5 text-[14px]">
          <p className="flex items-center gap-2 font-semibold">
            <ShieldIcon size={17} /> What happens to the file
          </p>
          <ul className="mt-3 list-disc space-y-2 pl-5 text-ink-soft">
            <li>It is private to you until you share it.</li>
            <li>The server checks the real type from the file's contents, not its name.</li>
            <li>It is never reachable through a public link.</li>
            <li>The upload is written to the tamper-evident audit log.</li>
          </ul>
        </aside>
      </form>
    </>
  );
}
