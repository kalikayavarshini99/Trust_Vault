import { useNavigate } from "react-router";
import { useAuth } from "../auth/AuthContext";
import { LogOutIcon, ShieldIcon } from "../components/icons";
import { Button, PageTitle } from "../components/ui";
import { initials } from "../lib/format";

export function Profile() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  if (!user) return null;

  return (
    <>
      <PageTitle title="Profile" />
      <div className="max-w-[620px] rounded-[8px] border border-rule bg-sheet p-6">
        <div className="flex items-center gap-4">
          <span aria-hidden="true" className="flex h-14 w-14 items-center justify-center rounded-full bg-seal-tint text-[18px] font-bold text-seal">
            {initials(user.name)}
          </span>
          <div className="min-w-0">
            <p className="text-[19px] font-bold">{user.name}</p>
            <p className="break-all text-ink-soft">{user.email}</p>
          </div>
        </div>
        <dl className="mt-6 grid grid-cols-[120px_1fr] gap-y-3 border-t border-rule pt-5 text-[15px]">
          <dt className="text-ink-soft">Role</dt>
          <dd className="flex items-center gap-2">
            {user.role === "ADMIN" ? (
              <>
                <ShieldIcon size={16} /> Administrator
              </>
            ) : (
              "Member"
            )}
          </dd>
          <dt className="text-ink-soft">Session</dt>
          <dd>Ends after 30 minutes without activity</dd>
        </dl>
      </div>
      <p className="mt-6 max-w-[620px] text-[14px] text-ink-soft">
        Signing out ends your session on the server immediately. Anyone holding a copy of the old session cookie is refused.
      </p>
      <Button
        variant="secondary"
        className="mt-4"
        onClick={async () => {
          await signOut();
          navigate("/login");
        }}
      >
        <LogOutIcon /> Sign out
      </Button>
    </>
  );
}
