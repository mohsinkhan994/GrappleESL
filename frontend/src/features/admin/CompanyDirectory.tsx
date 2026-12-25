import { useLanguage } from "@/shared/i18n/LanguageProvider";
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
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { useState } from "react";
import { Plus } from "lucide-react";
import type { Snapshot, Store } from "@/shared/types";

type Props = {
  data: Snapshot;
  busy: boolean;
  error: string;
  mutate: (path: string, method: string, body: object) => Promise<boolean>;
};
export function CompanyDirectory({ data, busy, mutate, error }: Props) {
  const { t } = useLanguage();
  const [companyId, setCompanyId] = useState("");
  const [storeId, setStoreId] = useState("");
  const [storeName, setStoreName] = useState("");
  const [apiUrl, setApiUrl] = useState("");
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<Store | null>(null);
  const admin = data.persona?.role === "admin";
  const activeCompanies = data.companies.filter((company) => company.active);
  const selectedCompany = activeCompanies.some((company) => company.id === companyId)
    ? companyId
    : activeCompanies[0]?.id || "";
  const startEdit = (store: Store) => {
    setEditing(store);
    setStoreName(store.name);
    setApiUrl(store.apiUrl ?? "");
    setOpen(true);
  };
  const clearStore = () => {
    setEditing(null);
    setStoreId("");
    setStoreName("");
    setApiUrl("");
    setOpen(false);
  };
  return (
    <>
      <section className="heading">
        <div>
          <h1>{t("Stores")}</h1>
          <p>{t("Manage stores and their unique Vusion API endpoints.")}</p>
        </div>
        <Button
          className="primary"
          disabled={!activeCompanies.length}
          onClick={() => {
            clearStore();
            setOpen(true);
          }}
        >
          <Plus size={18} /> {t("Add store")}
        </Button>
      </section>
      {open && (
        <Sheet
          open
          onOpenChange={(value) => {
            if (!value) clearStore();
          }}
        >
          <SheetContent className="sheet-panel">
            <SheetHeader>
              <SheetTitle>{editing ? t("Edit store") : t("Create store")}</SheetTitle>
              <SheetDescription>
                {t("The API key is configured centrally on the server.")}
              </SheetDescription>
            </SheetHeader>
            <form
              className="sheet-content-body admin-form"
              onSubmit={async (e) => {
                e.preventDefault();
                const path = editing
                  ? "/api/stores/" + encodeURIComponent(editing.id)
                  : "/api/companies/" + encodeURIComponent(selectedCompany) + "/stores";
                if (
                  await mutate(
                    path,
                    editing ? "PUT" : "POST",
                    editing
                      ? { name: storeName, ...(admin ? { apiUrl } : {}) }
                      : { id: storeId, name: storeName, ...(admin ? { apiUrl } : {}) },
                  )
                )
                  clearStore();
              }}
            >
              {!editing && (
                <>
                  <label>
                    {t("Company")}
                    <select
                      required
                      value={selectedCompany}
                      onChange={(e) => setCompanyId(e.target.value)}
                    >
                      <option value="" disabled>
                        {t("Select company")}
                      </option>
                      {activeCompanies.map((company) => (
                        <option key={company.id} value={company.id}>
                          {company.name}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    {t("Store identifier")}
                    <Input
                      required
                      pattern="[A-Za-z0-9._-]+"
                      maxLength={120}
                      value={storeId}
                      onChange={(e) => setStoreId(e.target.value)}
                      placeholder={t("e.g. demo-store-a")}
                    />
                  </label>
                </>
              )}
              <label>
                {t("Store name")}
                <Input
                  required
                  maxLength={200}
                  value={storeName}
                  onChange={(e) => setStoreName(e.target.value)}
                  placeholder={t("Store name")}
                />
              </label>
              {admin ? (
                <label>
                  {t("Vusion API URL")}
                  <Input
                    type="url"
                    maxLength={2048}
                    value={apiUrl}
                    onChange={(e) => setApiUrl(e.target.value)}
                    placeholder="https://api-eu.vusion.io/…"
                  />
                </label>
              ) : (
                <p className="settings-note">
                  {t("The Super Admin configures the Vusion API endpoint for each store.")}
                </p>
              )}
              {error && (
                <div role="alert" className="error">
                  {t(error)}
                </div>
              )}
              <div className="sample-actions">
                <Button type="button" variant="outline" className="secondary" onClick={clearStore}>
                  {t("Cancel")}
                </Button>
                <Button className="primary" disabled={busy || (!editing && !selectedCompany)}>
                  {editing ? t("Save store") : t("Create store")}
                </Button>
              </div>
            </form>
          </SheetContent>
        </Sheet>
      )}
      <div className="card">
        <div className="card-title">
          <div>
            <h2>
              {t("Company directory")} <span className="count">{data.companies.length}</span>
            </h2>
            <p>{t("Store-specific configuration and integration destination.")}</p>
          </div>
        </div>
        {data.companies.map((company) => (
          <section className="company-section" key={company.id}>
            <h3>{company.name}</h3>
            <div className="table-scroll">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>{t("STORE")}</TableHead>
                    <TableHead>{t("IDENTIFIER")}</TableHead>
                    <TableHead>{t("API URL")}</TableHead>
                    <TableHead>{t("ACTIONS")}</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.stores
                    .filter((store) => store.companyId === company.id)
                    .map((store) => (
                      <TableRow key={store.id}>
                        <TableCell>
                          <strong>{store.name}</strong>
                        </TableCell>
                        <TableCell>{store.id}</TableCell>
                        <TableCell className="preview-cell" title={store.apiUrl ?? ""}>
                          {store.apiUrl ?? t("Not configured")}
                        </TableCell>
                        <TableCell>
                          <Button
                            variant="outline"
                            className="secondary"
                            onClick={() => startEdit(store)}
                          >
                            {t("Edit")}
                          </Button>
                        </TableCell>
                      </TableRow>
                    ))}
                </TableBody>
              </Table>
              {!data.stores.some((store) => store.companyId === company.id) && (
                <p className="company-empty">{t("No stores created yet.")}</p>
              )}
            </div>
          </section>
        ))}
      </div>
    </>
  );
}
