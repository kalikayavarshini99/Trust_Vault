import type { ReactNode } from "react";
import { Navigate, useLocation } from "react-router";
import { useAuth } from "../auth/AuthContext";
import { Loading } from "./ui";

/**
 * Sends signed-out visitors to the sign-in page, then back to where they were going.
 * This is navigation convenience only: the server refuses every protected API call
 * without a valid session regardless of what the browser shows.
 */
export function RequireAuth({ children, admin = false }: { children: ReactNode; admin?: boolean }) {
  const { user, loading } = useAuth();
  const location = useLocation();
  if (loading) return <Loading />;
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  if (admin && user.role !== "ADMIN") return <Navigate to="/forbidden" replace />;
  return <>{children}</>;
}
