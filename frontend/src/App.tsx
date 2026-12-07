import { BrowserRouter, Route, Routes } from "react-router";
import { AuthProvider } from "./auth/AuthContext";
import { Layout } from "./components/Layout";
import { RequireAuth } from "./components/RequireAuth";
import { ToastProvider } from "./components/Toast";
import { AdminAudit } from "./pages/AdminAudit";
import { Dashboard } from "./pages/Dashboard";
import { DocumentPage } from "./pages/DocumentPage";
import { Landing } from "./pages/Landing";
import { Login } from "./pages/Login";
import { Profile } from "./pages/Profile";
import { Register } from "./pages/Register";
import { Forbidden, NotFound } from "./pages/StatusPages";
import { Upload } from "./pages/Upload";

export function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/" element={<Landing />} />
            <Route path="/login" element={<Login />} />
            <Route path="/register" element={<Register />} />
            <Route
              element={
                <RequireAuth>
                  <Layout />
                </RequireAuth>
              }
            >
              <Route path="/dashboard" element={<Dashboard />} />
              <Route path="/upload" element={<Upload />} />
              <Route path="/documents/:id" element={<DocumentPage />} />
              <Route path="/profile" element={<Profile />} />
              <Route
                path="/admin/audit"
                element={
                  <RequireAuth admin>
                    <AdminAudit />
                  </RequireAuth>
                }
              />
              <Route path="/forbidden" element={<Forbidden />} />
            </Route>
            <Route path="*" element={<NotFound />} />
          </Routes>
        </BrowserRouter>
      </ToastProvider>
    </AuthProvider>
  );
}
