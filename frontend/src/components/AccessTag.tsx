/**
 * How someone holds a document. Shape and words carry the meaning, colour only reinforces it:
 * owner = solid ink, download = solid seal green, view = outlined, revoked = struck through.
 */
export function AccessTag({ access }: { access: "OWNER" | "VIEW" | "DOWNLOAD" | "REVOKED" }) {
  const styles = {
    OWNER: "bg-ink text-paper border-ink",
    DOWNLOAD: "bg-seal text-sheet border-seal",
    VIEW: "bg-sheet text-ink border-ink/50",
    REVOKED: "bg-revoked-tint text-revoked border-revoked/40 line-through",
  }[access];
  const words = {
    OWNER: "Owner",
    DOWNLOAD: "Can download",
    VIEW: "View only",
    REVOKED: "Revoked",
  }[access];
  return (
    <span className={`inline-block whitespace-nowrap rounded-[3px] border px-2 py-[1px] text-[12.5px] font-semibold ${styles}`}>
      {words}
    </span>
  );
}
