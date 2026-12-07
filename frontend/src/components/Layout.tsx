import { useEffect, useState, type ReactNode } from "react";
import { NavLink, Outlet, useLocation, useNavigate } from "react-router";
import { useAuth } from "../auth/AuthContext";
import { initials } from "../lib/format";
import { ListIcon, LogOutIcon, MenuIcon, ShieldIcon, UploadIcon, UserIcon, XIcon, FileIcon } from "./icons";

export function Wordmark() {
  return (
    <span className="flex items-center gap-2 text-[17px] font-bold tracking-[-0.01em] text-ink">
      <svg width="24" height="24" viewBox="0 0 32 32" aria-hidden="true">
        <rect width="32" height="32" rx="6" fill="#1B2A41" />
        <circle cx="16" cy="14" r="5" fill="none" stroke="#F1F3EF" strokeWidth="2.5" />
        <path d="M16 19v7" stroke="#F1F3EF" strokeWidth="2.5" strokeLinecap="round" />
        <path d="M16 23h4" stroke="#7FB89A" strokeWidth="2.5" strokeLinecap="round" />
      </svg>
      TrustVault
    </span>
  );
}

const linkClass = ({ isActive }: { isActive: boolean }) =>
  `flex items-center gap-3 rounded-[4px] px-3 py-2 text-[15px] transition-colors ${
    isActive ? "bg-ink text-paper font-semibold" : "text-ink hover:bg-sheet"
  }`;

function NavItem({ to, icon, children }: { to: string; icon: ReactNode; children: ReactNode }) {
  return (
    <NavLink to={to} className={linkClass} end={to === "/dashboard"}>
      {icon}
      {children}
    </NavLink>
  );
}

/** The signed-in shell: a sidebar on wide screens, a top bar with a menu on phones. */
export function Layout() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);

  // Close the phone menu whenever the page changes.
  useEffect(() => setMenuOpen(false), [location.pathname, location.search]);

  const handleSignOut = async () => {
    await signOut();
    navigate("/login");
  };

  const nav = (
    <nav aria-label="Main" className="flex flex-col gap-1">
      <NavItem to="/dashboard" icon={<FileIcon />}>
        Documents
      </NavItem>
      <NavItem to="/upload" icon={<UploadIcon />}>
        Upload
      </NavItem>
      {user?.role === "ADMIN" && (
        <NavItem to="/admin/audit" icon={<ListIcon />}>
          Audit log
        </NavItem>
      )}
      <NavItem to="/profile" icon={<UserIcon />}>
        Profile
      </NavItem>
    </nav>
  );

  const account = user && (
    <div className="border-t border-rule pt-4">
      <div className="flex items-center gap-3">
        <span
          aria-hidden="true"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-seal-tint text-[13px] font-bold text-seal"
        >
          {initials(user.name)}
        </span>
        <div className="min-w-0 text-[13.5px]">
          <p className="truncate font-semibold">{user.name}</p>
          <p className="truncate text-ink-soft">{user.email}</p>
        </div>
      </div>
      {user.role === "ADMIN" && (
        <p className="mt-3 inline-flex items-center gap-1.5 rounded-[3px] bg-ink px-2 py-[2px] text-[12px] font-semibold text-paper">
          <ShieldIcon size={13} /> Administrator
        </p>
      )}
      <button
        onClick={handleSignOut}
        className="mt-3 flex items-center gap-2 text-[14px] text-ink-soft underline-offset-4 hover:text-ink hover:underline"
      >
        <LogOutIcon size={16} /> Sign out
      </button>
    </div>
  );

  return (
    <div className="min-h-screen md:grid md:grid-cols-[248px_1fr]">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:bg-sheet focus:p-2">
        Skip to content
      </a>

      {/* Phones: top bar with a menu button */}
      <header className="flex items-center justify-between border-b border-rule bg-paper px-4 py-3 md:hidden">
        <NavLink to="/dashboard" aria-label="TrustVault home">
          <Wordmark />
        </NavLink>
        <button
          onClick={() => setMenuOpen((open) => !open)}
          aria-expanded={menuOpen}
          aria-controls="mobile-menu"
          className="flex h-10 w-10 items-center justify-center rounded-[4px] text-ink hover:bg-sheet"
          aria-label={menuOpen ? "Close menu" : "Open menu"}
        >
          {menuOpen ? <XIcon size={22} /> : <MenuIcon size={22} />}
        </button>
      </header>
      {menuOpen && (
        <div id="mobile-menu" className="flex flex-col gap-4 border-b border-rule bg-paper px-4 pb-5 pt-2 md:hidden">
          {nav}
          {account}
        </div>
      )}

      {/* Wide screens: sidebar */}
      <aside className="hidden border-r border-rule bg-paper px-4 py-6 md:sticky md:top-0 md:flex md:h-screen md:flex-col">
        <NavLink to="/dashboard" aria-label="TrustVault home" className="mb-8 px-1">
          <Wordmark />
        </NavLink>
        {nav}
        <div className="mt-auto">{account}</div>
      </aside>

      <main id="main" className="mx-auto w-full max-w-[1080px] px-5 py-8 md:px-10 md:py-10">
        <Outlet />
      </main>
    </div>
  );
}

export function PublicHeader() {
  return (
    <header className="mx-auto flex w-full max-w-[1120px] items-center justify-between px-5 py-6 md:px-10">
      <NavLink to="/" aria-label="TrustVault home">
        <Wordmark />
      </NavLink>
      <nav className="flex items-center gap-5 text-[15px]">
        <NavLink to="/login" className="text-ink underline-offset-4 hover:underline">
          Sign in
        </NavLink>
        <NavLink to="/register" className="rounded-[4px] bg-ink px-4 py-2 font-semibold text-paper hover:bg-[#25395a]">
          Create account
        </NavLink>
      </nav>
    </header>
  );
}
