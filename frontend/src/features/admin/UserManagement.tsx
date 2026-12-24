import { useEffect, useState } from "react";
import { Plus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import {
  Table,
  TableHeader,
  TableBody,
  TableRow,
  TableHead,
  TableCell,
} from "@/components/ui/table";
import { api } from "@/shared/api";
import { roleNames, type Member, type Role, type Snapshot } from "@/shared/types";

export function UserManagement({
  data,
  mutate,
  busy,
  error,
}: {
  data: Snapshot;
  mutate: (path: string, method: string, body: object) => Promise<boolean>;
  busy: boolean;
  error: string;
}) {
  const admin = data.persona?.role === "admin";
  const [members, setMembers] = useState<Member[]>([]);
  const [loadError, setLoadError] = useState("");
  const [open, setOpen] = useState(false);
  const [form, setForm] = useState({
    name: "",
    email: "",
    password: "",
    role: "store_manager" as Role,
    companyId: "",
    storeId: "",
  });
  const companies = data.companies.filter((company) => company.active);
  const companyId = companies.some((company) => company.id === form.companyId)
    ? form.companyId
    : (companies[0]?.id ?? "");
  const stores = data.stores.filter((store) => store.companyId === companyId);
  async function load() {
    try {
      setMembers(await api<Member[]>("/api/users"));
      setLoadError("");
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : "Cannot load users.");
    }
  }
  useEffect(() => {
    void load();
  }, []);
  async function save(event: React.FormEvent) {
    event.preventDefault();
    if (
      await mutate("/api/users", "POST", {
        ...form,
        companyId,
        storeId: form.role === "company_admin" ? null : form.storeId || null,
      })
    ) {
      setOpen(false);
      setForm({
        name: "",
        email: "",
        password: "",
        role: "store_manager",
        companyId: "",
        storeId: "",
      });
      await load();
    }
  }
  return (
    <>
      <section className="heading">
        <div>
          <h1>Users</h1>
          <p>Manage accounts, store assignments and access permissions.</p>
        </div>
        <Button className="primary" disabled={!companies.length} onClick={() => setOpen(true)}>
          <Plus size={18} /> Add user
        </Button>
      </section>
      {loadError && (
        <div className="error" role="alert">
          {loadError}
        </div>
      )}
      <div className="card">
        <div className="card-title">
          <div>
            <h2>
              User directory <span className="count">{members.length}</span>
            </h2>
          </div>
        </div>
        <div className="table-scroll">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>NAME / EMAIL</TableHead>
                <TableHead>ROLE</TableHead>
                <TableHead>COMPANY</TableHead>
                <TableHead>STORE</TableHead>
                <TableHead>STATUS</TableHead>
                <TableHead>ACTIONS</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {members.map((member) => {
                const company = data.companies.find((c) => c.id === member.companyId);
                const status =
                  company?.registrationStatus === "released"
                    ? "Released"
                    : member.disabled
                      ? "Disabled"
                      : company?.registrationStatus === "pending"
                        ? "Pending approval"
                        : company?.registrationStatus === "rejected"
                          ? "Rejected"
                          : company && !company.active
                            ? "Suspended"
                            : "Active";
                return (
                  <TableRow key={member.id}>
                    <TableCell>
                      <div className="filecell">
                        <div>
                          <strong>{member.name}</strong>
                          <small>{member.email}</small>
                        </div>
                      </div>
                    </TableCell>
                    <TableCell>{roleNames[member.role]}</TableCell>
                    <TableCell>{company?.name ?? "GrappleESL"}</TableCell>
                    <TableCell>
                      {data.stores.find((s) => s.id === member.storeId)?.name ??
                        "All accessible stores"}
                    </TableCell>
                    <TableCell>{status}</TableCell>
                    <TableCell>
                      {company?.registrationStatus !== "released" &&
                        member.id !== data.persona?.id &&
                        member.role !== "admin" &&
                        (admin || member.role !== "company_admin") && (
                          <Button
                            variant="outline"
                            className="secondary"
                            disabled={busy}
                            onClick={async () => {
                              if (
                                await mutate(
                                  `/api/users/${encodeURIComponent(member.id)}/status`,
                                  "PATCH",
                                  { disabled: !member.disabled },
                                )
                              )
                                await load();
                            }}
                          >
                            {member.disabled ? "Enable" : "Disable"}
                          </Button>
                        )}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        </div>
      </div>
      {open && (
        <Sheet
          open
          onOpenChange={(value) => {
            if (!value) setOpen(false);
          }}
        >
          <SheetContent className="sheet-panel">
            <SheetHeader>
              <SheetTitle>Create user</SheetTitle>
              <SheetDescription>
                Set account credentials and assign access. Share credentials securely with the
                employee.
              </SheetDescription>
            </SheetHeader>
            <form className="sheet-content-body admin-form" onSubmit={save}>
              <label>
                Full name
                <Input
                  required
                  maxLength={200}
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                />
              </label>
              <label>
                Email
                <Input
                  required
                  type="email"
                  maxLength={254}
                  value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })}
                />
              </label>
              <label>
                Password (at least 12 characters)
                <Input
                  required
                  type="password"
                  autoComplete="new-password"
                  minLength={12}
                  maxLength={128}
                  value={form.password}
                  onChange={(e) => setForm({ ...form, password: e.target.value })}
                />
              </label>
              <label>
                Company
                <select
                  required
                  value={companyId}
                  onChange={(e) => setForm({ ...form, companyId: e.target.value, storeId: "" })}
                >
                  {companies.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Role
                <select
                  value={form.role}
                  onChange={(e) => setForm({ ...form, role: e.target.value as Role, storeId: "" })}
                >
                  {admin && <option value="company_admin">Company Admin</option>}
                  <option value="store_manager">Store Manager</option>
                  <option value="viewer">Viewer</option>
                </select>
              </label>
              {form.role !== "company_admin" && (
                <label>
                  Store
                  <select
                    required={form.role === "store_manager"}
                    value={form.storeId}
                    onChange={(e) => setForm({ ...form, storeId: e.target.value })}
                  >
                    <option value="">
                      {form.role === "viewer" ? "All company stores" : "Select a store"}
                    </option>
                    {stores.map((s) => (
                      <option key={s.id} value={s.id}>
                        {s.name}
                      </option>
                    ))}
                  </select>
                </label>
              )}
              {error && (
                <div className="error" role="alert">
                  {error}
                </div>
              )}
              <div className="modal-actions">
                <Button type="button" variant="outline" onClick={() => setOpen(false)}>
                  Cancel
                </Button>
                <Button
                  className="primary"
                  disabled={busy || !companyId || (form.role === "store_manager" && !form.storeId)}
                >
                  Create user
                </Button>
              </div>
            </form>
          </SheetContent>
        </Sheet>
      )}
    </>
  );
}
