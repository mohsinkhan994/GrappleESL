import { useLanguage } from "@/shared/i18n/LanguageProvider";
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
  const { t } = useLanguage();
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
          <h1>{t("Users")}</h1>
          <p>{t("Manage accounts, store assignments and access permissions.")}</p>
        </div>
        <Button className="primary" disabled={!companies.length} onClick={() => setOpen(true)}>
          <Plus size={18} /> {t("Add user")}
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
              {t("User directory")} <span className="count">{members.length}</span>
            </h2>
          </div>
        </div>
        <div className="table-scroll">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t("NAME / EMAIL")}</TableHead>
                <TableHead>{t("ROLE")}</TableHead>
                <TableHead>{t("COMPANY")}</TableHead>
                <TableHead>{t("STORE")}</TableHead>
                <TableHead>{t("STATUS")}</TableHead>
                <TableHead>{t("ACTIONS")}</TableHead>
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
                    <TableCell>{t(roleNames[member.role])}</TableCell>
                    <TableCell>{company?.name ?? "GrappleESL"}</TableCell>
                    <TableCell>
                      {data.stores.find((s) => s.id === member.storeId)?.name ??
                        t("All accessible stores")}
                    </TableCell>
                    <TableCell>{t(status)}</TableCell>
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
                            {member.disabled ? t("Enable") : t("Disable")}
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
              <SheetTitle>{t("Create user")}</SheetTitle>
              <SheetDescription>
                {t(
                  "Set account credentials and assign access. Share credentials securely with the employee.",
                )}
              </SheetDescription>
            </SheetHeader>
            <form className="sheet-content-body admin-form" onSubmit={save}>
              <label>
                {t("Full name")}
                <Input
                  required
                  maxLength={200}
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                />
              </label>
              <label>
                {t("Email")}
                <Input
                  required
                  type="email"
                  maxLength={254}
                  value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })}
                />
              </label>
              <label>
                {t("Password (at least 12 characters)")}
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
                {t("Company")}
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
                {t("Role")}
                <select
                  value={form.role}
                  onChange={(e) => setForm({ ...form, role: e.target.value as Role, storeId: "" })}
                >
                  {admin && <option value="company_admin">{t("Company Admin")}</option>}
                  <option value="store_manager">{t("Store Manager")}</option>
                  <option value="viewer">{t("Viewer")}</option>
                </select>
              </label>
              {form.role !== "company_admin" && (
                <label>
                  {t("Store")}
                  <select
                    required={form.role === "store_manager"}
                    value={form.storeId}
                    onChange={(e) => setForm({ ...form, storeId: e.target.value })}
                  >
                    <option value="">
                      {form.role === "viewer" ? t("All company stores") : t("Select a store")}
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
                  {t(error)}
                </div>
              )}
              <div className="modal-actions">
                <Button type="button" variant="outline" onClick={() => setOpen(false)}>
                  {t("Cancel")}
                </Button>
                <Button
                  className="primary"
                  disabled={busy || !companyId || (form.role === "store_manager" && !form.storeId)}
                >
                  {t("Create user")}
                </Button>
              </div>
            </form>
          </SheetContent>
        </Sheet>
      )}
    </>
  );
}
